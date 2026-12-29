// Lightweight SPA soft-navigation, viewport-height guard, and debounced edge-color observer.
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

  function restoreCollapsedWrappers(vh) {
    var root = document.getElementById('root') || document.getElementById('__next') || document.getElementById('app');
    if (!root) return false;
    var px = vh + 'px';
    var minWidth = Math.max(200, window.innerWidth * 0.6);
    var touched = false;
    var queue = Array.prototype.slice.call(root.children);
    var visited = 0;

    while (queue.length > 0 && visited < 40) {
      visited++;
      var el = queue.shift();
      if (!el || el.nodeType !== 1) continue;
      var tag = el.tagName;
      if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'TEXTAREA' || tag === 'INPUT' || tag === 'BUTTON' || tag === 'SVG') continue;

      var rect = el.getBoundingClientRect();
      var cs = getComputedStyle(el);
      if (cs.display === 'none' || cs.visibility === 'hidden' || cs.position === 'fixed' || cs.position === 'absolute') continue;

      if (rect.height < 1 && rect.width >= minWidth) {
        el.style.setProperty('height', px, 'important');
        el.style.setProperty('min-height', px, 'important');
        touched = true;
        if (cs.overflowY === 'auto' || cs.overflowY === 'scroll') {
          try {
            el.scrollTop = Math.max(el.scrollTop, 1);
            el.dispatchEvent(new Event('scroll'));
          } catch (_) {}
        }
        for (var i = 0; i < el.children.length; i++) queue.push(el.children[i]);
      }
    }
    return touched;
  }

  // Chromium WebView 159+ can collapse `min-height: stretch` (-webkit-fill-available) to 0px,
  // starving virtualized scrollers (e.g. react-virtuoso). No-op on healthy pages.
  function syncViewportHeight() {
    var vh = viewportHeightPx();
    if (vh <= 0) return;

    var existing = document.getElementById(VH_STYLE_ID);
    if (!existing && !hasCollapsedStretchRoot()) return;

    document.documentElement.style.setProperty('--serenade-vh', vh + 'px');
    if (!existing) {
      var style = document.createElement('style');
      style.id = VH_STYLE_ID;
      style.textContent =
        'html,body,#root,#__next,#app{height:var(--serenade-vh)!important;min-height:var(--serenade-vh)!important;}';
      (document.head || document.documentElement).appendChild(style);
    }
    if (restoreCollapsedWrappers(vh) || !existing) {
      try {
        window.dispatchEvent(new Event('resize'));
      } catch (_) {}
    }
  }

  function scheduleViewportSync() {
    for (var i = 0; i < vhTimers.length; i++) clearTimeout(vhTimers[i]);
    vhTimers = [];
    syncViewportHeight();
    var delays = [250, 900, 2000];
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

  // Universal smooth input lift: ensure focused inputs stay visible above the Android keyboard
  // on any website (including SPAs, custom scroll containers, and bottom composers).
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
      if (document.getElementById(VH_STYLE_ID)) syncViewportHeight();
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
