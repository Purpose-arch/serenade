(function () {
  'use strict';
  var FLAG = '__serenadeTextNodeMonitor';
  if (window[FLAG]) return;

  var cache = new Map();
  var observer = null;

  function shouldSkip(node) {
    var p = node.parentElement;
    if (!p) return true;
    var tag = p.tagName;
    if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT' || tag === 'TEXTAREA' || tag === 'INPUT' || tag === 'CODE' || tag === 'PRE') {
      return true;
    }
    return false;
  }

  function collectTextNodes(root) {
    var out = [];
    if (!root) return out;
    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
      acceptNode: function (node) {
        if (!node.nodeValue || !/\S/.test(node.nodeValue)) {
          return NodeFilter.FILTER_REJECT; // skip whitespace-only to protect flex layouts
        }
        return shouldSkip(node) ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT;
      },
    });
    var n;
    while ((n = walker.nextNode())) {
      out.push(n);
    }
    return out;
  }

  function normalize(text) {
    return String(text || '').replace(/\s+/g, ' ').trim();
  }

  function applyTranslationMap(mapObj) {
    if (!mapObj || typeof mapObj !== 'object') return 0;
    Object.keys(mapObj).forEach(function (k) {
      cache.set(normalize(k), String(mapObj[k]));
    });
    var count = 0;
    var nodes = collectTextNodes(document.body);
    for (var i = 0; i < nodes.length; i++) {
      var node = nodes[i];
      var key = normalize(node.nodeValue);
      var translated = cache.get(key);
      if (translated !== undefined && translated !== node.nodeValue) {
        var parent = node.parentElement;
        if (parent && !parent.hasAttribute('data-serenade-orig-text')) {
          parent.setAttribute('data-serenade-orig-text', node.nodeValue);
        }
        node.nodeValue = translated;
        count++;
      }
    }
    return count;
  }

  function restoreOriginal() {
    if (observer) {
      observer.disconnect();
      observer = null;
    }
    var elems = document.querySelectorAll('[data-serenade-orig-text]');
    for (var i = 0; i < elems.length; i++) {
      var el = elems[i];
      var orig = el.getAttribute('data-serenade-orig-text');
      if (orig !== null && el.firstChild && el.firstChild.nodeType === 3) {
        el.firstChild.nodeValue = orig;
      }
      el.removeAttribute('data-serenade-orig-text');
    }
    cache.clear();
  }

  function startObserving() {
    if (observer || !document.body || typeof MutationObserver !== 'function') return;
    observer = new MutationObserver(function () {
      if (cache.size === 0) return;
      applyTranslationMap({});
    });
    observer.observe(document.body, { childList: true, subtree: true });
  }

  var api = {
    collectTextNodes: collectTextNodes,
    applyTranslationMap: applyTranslationMap,
    restoreOriginal: restoreOriginal,
    startObserving: startObserving,
  };
  try {
    Object.defineProperty(window, FLAG, { value: api, configurable: true, enumerable: false, writable: false });
  } catch (_) {
    window[FLAG] = api;
  }
})();
