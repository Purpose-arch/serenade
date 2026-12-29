// Lightweight SPA soft-navigation, WebView 159 viewport-height guard, and debounced edge-color observer.
// Avoids subtree MutationObserver so streaming React/chat SPAs (e.g. Janitor AI) stay fast.
(function () {
  if (window.__serenadeSpaInstalled) {
    if (typeof window.__serenadeScheduleViewportSync === 'function') {
      window.__serenadeScheduleViewportSync();
    }
    return;
  }
  window.__serenadeSpaInstalled = true;

  var VH_STYLE_ID = '__serenade_vh_guard';
  var routeTimer = null;
  var scrollTimer = null;
  var resizeTimer = null;
  var vhTimers = [];
  var lastHref = location.href;
  var lastEdgeColor = '';
  var resizeObserver = null;

  function isStretchValue(v) {
    return v === 'stretch' || v === '-webkit-fill-available';
  }

  function viewportHeightPx() {
    return Math.round(
      (window.visualViewport && window.visualViewport.height) ||
      window.innerHeight ||
      (document.documentElement && document.documentElement.clientHeight) ||
      0
    );
  }

  function getAppRoot() {
    return document.getElementById('root') ||
      document.getElementById('__next') ||
      document.getElementById('app') ||
      document.body;
  }

  function hasCollapsedStretchRoot() {
    var html = document.documentElement;
    var body = document.body;
    if (!html || !body) return false;
    var htmlH = html.getBoundingClientRect().height;
    var bodyH = body.getBoundingClientRect().height;
    var htmlCs = getComputedStyle(html);
    var bodyCs = getComputedStyle(body);

    if (htmlH < 1 && (isStretchValue(htmlCs.minHeight) || isStretchValue(htmlCs.height))) {
      return true;
    }
    var root = document.getElementById('root') || document.getElementById('__next') || document.getElementById('app');
    if (root) {
      var rootCs = getComputedStyle(root);
      var rootH = root.getBoundingClientRect().height;
      if (rootH < 1 && (isStretchValue(rootCs.minHeight) || isStretchValue(rootCs.height) || bodyH < 1)) {
        return true;
      }
    }
    return htmlH < 1 && bodyH < 1 && (isStretchValue(bodyCs.minHeight) || isStretchValue(bodyCs.height));
  }

  // Direct rescue for virtualized chat scrollers (e.g. react-virtuoso on Janitor AI).
  // Bypasses BFS depth/node limits and `position: fixed`/`absolute` skips because
  // `getComputedStyle(el).height` always resolves `stretch` to `'0px'` in Blink/WebView 159.
  function rescueVirtuosoScrollers(vh) {
    var touched = false;
    var nodes;
    try {
      nodes = document.querySelectorAll(
        '[data-virtuoso-scroller], [data-testid="virtuoso-scroller"], [data-testid="virtuoso-item-list"]'
      );
    } catch (_) {
      return false;
    }
    if (!nodes || nodes.length === 0) return false;

    for (var i = 0; i < nodes.length; i++) {
      var target = nodes[i];
      if (!target || target.nodeType !== 1) continue;
      var scroller = target.hasAttribute('data-virtuoso-scroller') ||
        target.getAttribute('data-testid') === 'virtuoso-scroller'
        ? target
        : (target.closest && target.closest('[data-virtuoso-scroller], [data-testid="virtuoso-scroller"]')) || target;

      var rect = scroller.getBoundingClientRect();
      var alreadyFixed = scroller.getAttribute('data-serenade-vh-fixed') === '1';
      if (alreadyFixed || rect.height < 40) {
        var topPos = Math.max(0, Math.round(rect.top));
        var avail = Math.max(260, vh - (topPos > 0 && topPos < vh - 120 ? topPos : 0));
        var px = avail + 'px';

        // Walk up collapsed ancestors so flex containers also expand cleanly
        var cur = scroller;
        var steps = 0;
        while (cur && cur.nodeType === 1 && cur !== document.documentElement && steps < 8) {
          var cRect = cur.getBoundingClientRect();
          if (cur.getAttribute('data-serenade-vh-fixed') === '1' || cRect.height < 40) {
            cur.style.setProperty('min-height', px, 'important');
            if (cur === scroller || cRect.height < 4) {
              cur.style.setProperty('height', px, 'important');
            }
            cur.setAttribute('data-serenade-vh-fixed', '1');
            touched = true;
          }
          cur = cur.parentElement;
          steps++;
        }

        try {
          if (scroller.scrollTop === 0) scroller.scrollTop = 1;
          scroller.dispatchEvent(new Event('scroll'));
        } catch (_) {}
      }
    }
    return touched;
  }

  // Deep BFS (depth <= 8, max 140 nodes) so nested inline `stretch`/`-webkit-fill-available`
  // wrappers are caught without ever inflating normal 0px elements on healthy websites.
  function restoreCollapsedWrappers(vh) {
    var root = getAppRoot();
    if (!root) return false;
    var px = vh + 'px';
    var minWidth = Math.max(200, window.innerWidth * 0.55);
    var touched = false;
    var queue = [];
    for (var k = 0; k < root.children.length; k++) {
      queue.push({ el: root.children[k], depth: 1 });
    }
    var visited = 0;

    while (queue.length > 0 && visited < 140) {
      visited++;
      var item = queue.shift();
      var el = item.el;
      if (!el || el.nodeType !== 1) continue;
      var tag = el.tagName;
      if (
        tag === 'SCRIPT' || tag === 'STYLE' || tag === 'LINK' || tag === 'META' ||
        tag === 'TEXTAREA' || tag === 'INPUT' || tag === 'BUTTON' || tag === 'SVG' ||
        tag === 'PATH' || tag === 'IMG' || tag === 'NOSCRIPT'
      ) continue;

      var cs = getComputedStyle(el);
      if (
        cs.display === 'none' ||
        cs.visibility === 'hidden' ||
        cs.maxHeight === '0px' ||
        el.getAttribute('aria-hidden') === 'true' ||
        parseFloat(cs.opacity) === 0
      ) {
        continue;
      }

      var rect = el.getBoundingClientRect();
      var usesStretch = isStretchValue(cs.minHeight) || isStretchValue(cs.height) ||
        isStretchValue(el.style && el.style.minHeight) || isStretchValue(el.style && el.style.height);
      var hasChildren = el.children && el.children.length > 0;
      var isScrollable = cs.overflowY === 'auto' || cs.overflowY === 'scroll';
      var isVirtuosoScroller = el.hasAttribute('data-virtuoso-scroller') ||
        (el.getAttribute('data-testid') || '').indexOf('virtuoso') !== -1;
      var hasFlexGrow = cs.flexGrow && cs.flexGrow !== '0';
      var isCollapsedScroller = isScrollable && (el.scrollHeight > 120 || hasFlexGrow);
      var alreadyFixed = el.getAttribute('data-serenade-vh-fixed') === '1';

      if (alreadyFixed || (rect.height < 1 && rect.width >= minWidth && (usesStretch || isVirtuosoScroller || isCollapsedScroller))) {
        el.style.setProperty('height', px, 'important');
        el.style.setProperty('min-height', px, 'important');
        el.setAttribute('data-serenade-vh-fixed', '1');
        touched = true;
        if (isScrollable && !alreadyFixed) {
          try {
            el.scrollTop = Math.max(el.scrollTop, 1);
            el.dispatchEvent(new Event('scroll'));
          } catch (_) {}
        }
      }

      if (item.depth < 8 && hasChildren) {
        for (var i = 0; i < el.children.length; i++) {
          queue.push({ el: el.children[i], depth: item.depth + 1 });
        }
      }
    }
    return touched;
  }

  // Chromium WebView 159+ can collapse `min-height: stretch` (-webkit-fill-available) to 0px,
  // starving virtualized scrollers (e.g. react-virtuoso on Janitor AI). No-op on healthy pages.
  function syncViewportHeight() {
    var vh = viewportHeightPx();
    if (vh <= 0) return;

    var existing = document.getElementById(VH_STYLE_ID);
    var rootCollapsed = hasCollapsedStretchRoot();
    if (rootCollapsed) {
      document.documentElement.style.setProperty('--serenade-vh', vh + 'px');
      if (!existing) {
        var style = document.createElement('style');
        style.id = VH_STYLE_ID;
        style.textContent =
          'html,body,#root,#__next,#app{height:var(--serenade-vh)!important;min-height:var(--serenade-vh)!important;}';
        (document.head || document.documentElement).appendChild(style);
        attachResizeObserver();
      }
    } else if (existing) {
      document.documentElement.style.setProperty('--serenade-vh', vh + 'px');
    }

    var virtuosoFixed = rescueVirtuosoScrollers(vh);
    var nestedFixed = restoreCollapsedWrappers(vh);
    if (virtuosoFixed || nestedFixed || (rootCollapsed && !existing)) {
      try {
        window.dispatchEvent(new Event('resize'));
      } catch (_) {}
    }
  }

  function attachResizeObserver() {
    if (resizeObserver || typeof ResizeObserver !== 'function' || !document.body) return;
    try {
      resizeObserver = new ResizeObserver(function () {
        if (resizeTimer) clearTimeout(resizeTimer);
        resizeTimer = setTimeout(syncViewportHeight, 120);
      });
      resizeObserver.observe(document.body);
    } catch (_) {}
  }

  function scheduleViewportSync() {
    for (var i = 0; i < vhTimers.length; i++) clearTimeout(vhTimers[i]);
    vhTimers = [];
    syncViewportHeight();
    // Extended delays cover slow Cloudflare Turnstile handoffs + late React SPA mounts.
    var delays = [250, 900, 2000, 3800, 6500];
    for (var j = 0; j < delays.length; j++) {
      vhTimers.push(setTimeout(syncViewportHeight, delays[j]));
    }
  }
  window.__serenadeSyncViewport = syncViewportHeight;
  window.__serenadeScheduleViewportSync = scheduleViewportSync;

  function sampleEdge() {
    try {
      if (typeof window.__serenadeSampleEdgeColor === 'function') {
        return window.__serenadeSampleEdgeColor(window.__serenadeBarEdge || 'top');
      }
      if (typeof window.__serenadeSampleTopColor === 'function') {
        return window.__serenadeSampleTopColor();
      }
    } catch (_) {}
    return '';
  }

  function notifyRoute() {
    if (routeTimer) clearTimeout(routeTimer);
    routeTimer = setTimeout(function () {
      try {
        lastHref = location.href;
        scheduleViewportSync();
        var color = sampleEdge();
        if (color) lastEdgeColor = color;
        if (window.SerenadePageBridge && typeof window.SerenadePageBridge.postMessage === 'function') {
          window.SerenadePageBridge.postMessage(JSON.stringify({
            type: 'spa_route',
            url: lastHref,
            color: color,
          }));
        }
      } catch (_) {}
    }, 220);
  }

  function notifyScrollColor() {
    if (scrollTimer) clearTimeout(scrollTimer);
    scrollTimer = setTimeout(function () {
      try {
        var color = sampleEdge();
        if (color && color !== lastEdgeColor) {
          lastEdgeColor = color;
          if (window.SerenadePageBridge && typeof window.SerenadePageBridge.postMessage === 'function') {
            window.SerenadePageBridge.postMessage(JSON.stringify({
              type: 'edge_color',
              color: color,
            }));
          }
        }
      } catch (_) {}
    }, 260);
  }

  var focusTimers = [];
  function isEditableElement(el) {
    if (!el || el.nodeType !== 1) return false;
    var tag = el.tagName;
    if (tag === 'TEXTAREA') return true;
    if (tag === 'INPUT') {
      var t = (el.getAttribute('type') || 'text').toLowerCase();
      return t !== 'checkbox' && t !== 'radio' && t !== 'button' && t !== 'submit' && t !== 'reset' && t !== 'file' && t !== 'range' && t !== 'color' && t !== 'hidden';
    }
    return el.isContentEditable || el.getAttribute('role') === 'textbox';
  }

  function ensureFocusedInputVisible() {
    var el = document.activeElement;
    if (!isEditableElement(el)) return;
    try {
      var vv = window.visualViewport;
      var vh = vv ? vv.height : window.innerHeight;
      var topOffset = vv ? vv.offsetTop : 0;
      var rect = el.getBoundingClientRect();
      var safeBottom = topOffset + vh - 24;
      var safeTop = topOffset + 16;
      if (rect.bottom > safeBottom || rect.top < safeTop) {
        el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'nearest' });
      }
    } catch (_) {
      try { el.scrollIntoView(false); } catch (__) {}
    }
  }

  function scheduleInputReveal() {
    for (var i = 0; i < focusTimers.length; i++) clearTimeout(focusTimers[i]);
    focusTimers = [
      setTimeout(ensureFocusedInputVisible, 120),
      setTimeout(ensureFocusedInputVisible, 340),
    ];
  }

  function handleResize() {
    if (resizeTimer) clearTimeout(resizeTimer);
    resizeTimer = setTimeout(function () {
      syncViewportHeight();
      ensureFocusedInputVisible();
      notifyScrollColor();
    }, 80);
  }

  var origPush = history.pushState;
  var origReplace = history.replaceState;
  history.pushState = function () {
    var r = origPush.apply(this, arguments);
    if (location.href !== lastHref) notifyRoute();
    return r;
  };
  history.replaceState = function () {
    var r = origReplace.apply(this, arguments);
    if (location.href !== lastHref) notifyRoute();
    return r;
  };
  window.addEventListener('popstate', notifyRoute);
  window.addEventListener('hashchange', notifyRoute);
  window.addEventListener('load', scheduleViewportSync);
  window.addEventListener('pageshow', scheduleViewportSync);
  document.addEventListener('visibilitychange', function () {
    if (!document.hidden) scheduleViewportSync();
  });
  window.addEventListener('scroll', notifyScrollColor, { passive: true });
  window.addEventListener('resize', handleResize, { passive: true });
  document.addEventListener('focusin', function (e) {
    if (isEditableElement(e.target)) scheduleInputReveal();
  }, true);
  if (window.visualViewport) {
    window.visualViewport.addEventListener('resize', handleResize, { passive: true });
  }

  scheduleViewportSync();
})();
