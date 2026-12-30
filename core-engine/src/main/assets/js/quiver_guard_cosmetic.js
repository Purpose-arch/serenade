(function (config) {
  'use strict';
  var key = (config && config.scriptKey) ? String(config.scriptKey) : ('__s' + Math.random().toString(36).slice(2, 10));
  var ranKey = key + 'r';

  function defineHidden(name, value) {
    try {
      Object.defineProperty(window, name, {
        value: value,
        configurable: true,
        enumerable: false,
        writable: false,
      });
    } catch (_) {}
  }

  if (window[ranKey] === true) return;
  defineHidden(ranKey, true);

  // Resolve topUrl safely inside nested iframes via ancestorOrigins.
  var topUrl = location.href;
  var frameUrl = location.href;
  try {
    var ancestors = location.ancestorOrigins;
    if (ancestors && ancestors.length) {
      topUrl = ancestors[ancestors.length - 1];
      if (!/^https?:/i.test(frameUrl)) frameUrl = ancestors[0];
    }
  } catch (_) {}

  var mutationListeners = [];
  var mutationObserver = null;

  function onMutations(listener) {
    mutationListeners.push(listener);
    if (mutationObserver || typeof MutationObserver === 'undefined') return;
    mutationObserver = new MutationObserver(function (records) {
      for (var i = 0; i < mutationListeners.length; i++) {
        try { mutationListeners[i](records); } catch (_) {}
      }
    });
    try {
      mutationObserver.observe(document, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['class', 'id'],
      });
    } catch (_) {}
  }

  function createSheet() {
    var constructed = null;
    var styleElement = null;
    var pendingText = '';

    try {
      if ('adoptedStyleSheets' in document && typeof CSSStyleSheet === 'function') {
        constructed = new CSSStyleSheet();
        document.adoptedStyleSheets = Array.prototype.slice.call(document.adoptedStyleSheets).concat([constructed]);
      }
    } catch (_) {
      constructed = null;
    }

    function ensure() {
      if (constructed) {
        try {
          var current = document.adoptedStyleSheets;
          if (Array.prototype.indexOf.call(current, constructed) === -1) {
            document.adoptedStyleSheets = Array.prototype.slice.call(current).concat([constructed]);
          }
        } catch (_) {}
        return;
      }
      if (!styleElement) {
        if (!pendingText) return;
        styleElement = document.createElement('style');
        styleElement.textContent = pendingText;
      }
      if (!styleElement.isConnected) {
        var parent = document.head || document.documentElement;
        if (parent) parent.appendChild(styleElement);
      }
    }

    function add(selectors, declaration) {
      if (!selectors || !selectors.length) return;
      if (constructed) {
        for (var i = 0; i < selectors.length; i++) {
          try {
            constructed.insertRule(selectors[i] + '{' + declaration + '}', constructed.cssRules.length);
          } catch (_) {}
        }
        ensure();
        return;
      }
      var text = '';
      for (var j = 0; j < selectors.length; j++) {
        text += selectors[j] + '{' + declaration + '}\n';
      }
      pendingText += text;
      if (styleElement) styleElement.appendChild(document.createTextNode(text));
      ensure();
    }

    return { add: add, ensure: ensure };
  }

  var sheet = createSheet();
  onMutations(function () { sheet.ensure(); });

  function installWebSocketGuard(checkFn) {
    var NativeWebSocket = window.WebSocket;
    if (typeof NativeWebSocket !== 'function' || typeof Proxy !== 'function' || typeof Reflect === 'undefined') return;
    if (NativeWebSocket.__sGuarded) return;
    var guarded = new Proxy(NativeWebSocket, {
      construct: function (target, args, newTarget) {
        try {
          if (args.length && typeof checkFn === 'function') {
            var absolute = new URL(String(args[0]), location.href).href;
            if (checkFn(absolute, topUrl, frameUrl) === true) {
              var replaced = Array.prototype.slice.call(args);
              replaced[0] = 'wss://websocket.blocked.invalid/';
              return Reflect.construct(target, replaced, newTarget);
            }
          }
        } catch (_) {}
        return Reflect.construct(target, args, newTarget);
      },
    });
    try {
      defineHidden('__sGuardedWs', true);
      window.WebSocket = guarded;
    } catch (_) {}
  }

  function parseRegexArg(arg) {
    if (typeof arg !== 'string' || arg.length < 2 || arg.charAt(0) !== '/') return null;
    var lastSlash = arg.lastIndexOf('/');
    if (lastSlash <= 0) return null;
    try {
      return new RegExp(arg.slice(1, lastSlash), arg.slice(lastSlash + 1));
    } catch (_) {
      return null;
    }
  }

  function unquote(value) {
    var trimmed = value.trim();
    if (trimmed.length >= 2) {
      var first = trimmed.charAt(0);
      var last = trimmed.charAt(trimmed.length - 1);
      if ((first === '"' || first === "'") && first === last) return trimmed.slice(1, -1);
    }
    return trimmed;
  }

  function containsTextOrRegex(text, arg) {
    var re = parseRegexArg(arg);
    return re ? re.test(text) : text.indexOf(arg) !== -1;
  }

  function equalsTextOrRegex(text, arg) {
    var re = parseRegexArg(arg);
    return re ? re.test(text) : text === arg;
  }

  function splitAttrArg(arg) {
    var inRegex = false;
    var quote = '';
    for (var i = 0; i < arg.length; i++) {
      var c = arg.charAt(i);
      if (quote || inRegex) {
        if (c === '\\') { i++; continue; }
        if (quote && c === quote) quote = '';
        else if (inRegex && c === '/') inRegex = false;
        continue;
      }
      if (c === '"' || c === "'") { quote = c; continue; }
      if (c === '/' && i === 0) { inRegex = true; continue; }
      if (c === '=') return [arg.slice(0, i), arg.slice(i + 1)];
    }
    return [arg, null];
  }

  function matchesAttr(node, arg) {
    var parts = splitAttrArg(arg);
    var nameArg = unquote(parts[0]);
    var valueArg = parts[1] === null ? null : unquote(parts[1]);
    var nameRe = parseRegexArg(nameArg);
    var attrs = node.attributes;
    if (!attrs) return false;
    for (var i = 0; i < attrs.length; i++) {
      var attr = attrs[i];
      var nameMatches = nameRe ? nameRe.test(attr.name) : attr.name === nameArg;
      if (!nameMatches) continue;
      if (valueArg === null || equalsTextOrRegex(attr.value, valueArg)) return true;
    }
    return false;
  }

  function matchesCss(node, pseudo, arg) {
    var colon = arg.indexOf(':');
    if (colon === -1) return false;
    var prop = arg.slice(0, colon).trim();
    var value = arg.slice(colon + 1).trim();
    try {
      var style = pseudo ? getComputedStyle(node, pseudo) : getComputedStyle(node);
      return equalsTextOrRegex(style.getPropertyValue(prop).trim(), value);
    } catch (_) {
      return false;
    }
  }

  function upward(node, arg) {
    var trimmed = arg.trim();
    var count = parseInt(trimmed, 10);
    if (!isNaN(count) && String(count) === trimmed) {
      var cur = node;
      for (var i = 0; i < count && cur; i++) cur = cur.parentElement;
      return cur;
    }
    try {
      return node.parentElement ? node.parentElement.closest(trimmed) : null;
    } catch (_) {
      return null;
    }
  }

  function queryDocument(arg) {
    var selector = arg.replace(/^\s+/, '');
    if (/^[>+~]/.test(selector)) selector = ':root ' + selector;
    try { return Array.prototype.slice.call(document.querySelectorAll(selector)); } catch (_) { return []; }
  }

  function queryRelative(nodes, arg) {
    var seen = new Set();
    var out = [];
    nodes.forEach(function (node) {
      var parent = node.parentElement;
      var scope = parent || document;
      var selector = ':root' + arg;
      if (parent) {
        var index = 1;
        var sibling = node;
        while ((sibling = sibling.previousElementSibling)) index++;
        selector = ':scope > :nth-child(' + index + ')' + arg;
      }
      try {
        var found = scope.querySelectorAll(selector);
        for (var i = 0; i < found.length; i++) {
          if (!seen.has(found[i])) {
            seen.add(found[i]);
            out.push(found[i]);
          }
        }
      } catch (_) {}
    });
    return out;
  }

  function applyOperator(op, nodes) {
    var type = op.type;
    var arg = op.arg;
    if (type === 'css-selector') {
      return nodes === null ? queryDocument(arg) : queryRelative(nodes, arg);
    }
    if (type === 'matches-path') {
      return containsTextOrRegex(location.pathname + location.search, arg) ? nodes : [];
    }
    if (nodes === null) return [];
    switch (type) {
      case 'has-text':
        return nodes.filter(function (n) { return containsTextOrRegex(n.textContent || '', arg); });
      case 'matches-attr':
        return nodes.filter(function (n) { return matchesAttr(n, arg); });
      case 'matches-css':
        return nodes.filter(function (n) { return matchesCss(n, null, arg); });
      case 'matches-css-before':
        return nodes.filter(function (n) { return matchesCss(n, '::before', arg); });
      case 'matches-css-after':
        return nodes.filter(function (n) { return matchesCss(n, '::after', arg); });
      case 'min-text-length':
        var min = parseInt(arg, 10) || 0;
        return nodes.filter(function (n) { return (n.textContent || '').length >= min; });
      case 'upward':
        var mapped = [];
        nodes.forEach(function (n) {
          var a = upward(n, arg);
          if (a && mapped.indexOf(a) === -1) mapped.push(a);
        });
        return mapped;
      default:
        return [];
    }
  }

  function runProceduralActions(rawActions) {
    if (!Array.isArray(rawActions) || !rawActions.length) return;
    var rules = [];
    for (var i = 0; i < rawActions.length; i++) {
      try {
        var entry = rawActions[i];
        var rule = typeof entry === 'string' ? JSON.parse(entry) : entry;
        if (!rule || !Array.isArray(rule.selector) || !rule.selector.length) continue;
        var only = rule.selector.length === 1 ? rule.selector[0] : null;
        if (only && only.type === 'css-selector' && !rule.action) {
          sheet.add([only.arg], 'display:none!important');
        } else if (only && only.type === 'css-selector' && rule.action && rule.action.type === 'style') {
          sheet.add([only.arg], rule.action.arg);
        } else {
          rules.push(rule);
        }
      } catch (_) {}
    }
    if (!rules.length) return;

    function runOnce() {
      rules.forEach(function (rule) {
        try {
          var nodes = null;
          for (var i = 0; i < rule.selector.length; i++) {
            nodes = applyOperator(rule.selector[i], nodes);
            if (nodes !== null && !nodes.length) return;
          }
          if (!nodes || !nodes.length) return;
          var action = rule.action;
          if (!action) {
            nodes.forEach(function (n) { if (n.style) n.style.setProperty('display', 'none', 'important'); });
          } else if (action.type === 'remove') {
            nodes.forEach(function (n) { n.remove(); });
          } else if (action.type === 'style') {
            nodes.forEach(function (n) { if (n.style) n.style.cssText += ';' + action.arg; });
          } else if (action.type === 'remove-attr') {
            nodes.forEach(function (n) { n.removeAttribute(action.arg); });
          } else if (action.type === 'remove-class') {
            nodes.forEach(function (n) { if (n.classList) n.classList.remove(action.arg); });
          }
        } catch (_) {}
      });
    }

    runOnce();
    var pending = false;
    onMutations(function () {
      if (pending) return;
      pending = true;
      setTimeout(function () { pending = false; runOnce(); }, 100);
    });
  }

  defineHidden(key + 'api', {
    addSelectors: function (selectors, decl) { sheet.add(selectors, decl || 'display:none!important'); },
    runProcedural: runProceduralActions,
    installWebSocketGuard: installWebSocketGuard,
    topUrl: topUrl,
    frameUrl: frameUrl,
  });

  if (config && config.hideSelectors) sheet.add(config.hideSelectors, 'display:none!important');
  if (config && config.proceduralActions) runProceduralActions(config.proceduralActions);
  if (typeof window.SerenadeShieldBridge !== 'undefined' && typeof window.SerenadeShieldBridge.shouldBlockWebSocket === 'function') {
    installWebSocketGuard(function (wsUrl, tUrl) {
      return !!window.SerenadeShieldBridge.shouldBlockWebSocket(wsUrl, tUrl);
    });
  }
})(typeof __serenadeCosmeticConfig !== 'undefined' ? __serenadeCosmeticConfig : null);
