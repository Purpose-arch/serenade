// Lightweight SPA soft-navigation, WebView 159 viewport-height guard, and debounced edge-color observer.
// Avoids subtree MutationObserver and caches stylesheet scans so SPAs stay fast.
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
  var lastSheetFingerprint = '';
  var lastSyncedVh = 0;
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
    if (htmlH >= 1 && bodyH >= 1) {
      var quickRoot = document.getElementById('root') || document.getElementById('__next') || document.getElementById('app');
      if (!quickRoot || quickRoot.getBoundingClientRect().height >= 1) {
        return false;
      }
    }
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

  function computeSheetFingerprint() {
    try {
      var sheets = document.styleSheets;
      var parts = [sheets.length];
      for (var i = 0; i < sheets.length; i++) {
        try {
          var rules = sheets[i].cssRules;
          parts.push(rules ? rules.length : 0);
        } catch (_) {
          parts.push(-1);
        }
      }
      return parts.join(':');
    } catch (_) {
      return '';
    }
  }

  function isRootSelector(sel) {
    var parts = sel.split(',');
    for (var i = 0; i < parts.length; i++) {
      var p = parts[i].trim().toLowerCase();
      if (p === 'html' || p === 'body' || p === ':root' || p === '#root' || p === '#__next' || p === '#app') {
        return true;
      }
    }
    return false;
  }

  // Collect root-level selectors from same-origin stylesheets that use `stretch` or `-webkit-fill-available`
  // so Chromium WebView 159+ collapse is patched at the document root without inflating inner cards/sections
  // to the full viewport height (`var(--serenade-vh)`).
  function patchStretchStylesheets(vh) {
    var fp = computeSheetFingerprint();
    var existing = document.getElementById(VH_STYLE_ID);
    if (fp && fp === lastSheetFingerprint) {
      if (existing && lastSyncedVh !== vh) {
        document.documentElement.style.setProperty('--serenade-vh', vh + 'px');
      }
      return false;
    }
    lastSheetFingerprint = fp;

    var selectors = [];
    var seen = {};
    function scanRules(rules) {
      if (!rules) return;
      for (var i = 0; i < rules.length; i++) {
        var r = rules[i];
        if (!r) continue;
        if (r.type === 1 && r.style && r.selectorText) {
          var mh = (r.style.minHeight || '').toLowerCase();
          var h = (r.style.height || '').toLowerCase();
          if (isStretchValue(mh) || isStretchValue(h)) {
            var sel = r.selectorText.trim();
            if (sel && !seen[sel] && isRootSelector(sel)) {
              seen[sel] = true;
              var decl = '';
              if (isStretchValue(h)) decl += 'height:var(--serenade-vh)!important;';
              if (isStretchValue(mh)) decl += 'min-height:var(--serenade-vh)!important;';
              selectors.push(sel + '{' + decl + '}');
            }
          }
        } else if (r.cssRules) {
          // @media / @supports / @layer nested rules
          scanRules(r.cssRules);
        }
      }
    }

    try {
      var sheets = document.styleSheets;
      for (var s = 0; s < sheets.length; s++) {
        try {
          scanRules(sheets[s].cssRules);
        } catch (_) {
          // Cross-origin stylesheet without CORS — handled by universal structural rescue below.
        }
      }
    } catch (_) {}

    if (selectors.length === 0) return false;
    document.documentElement.style.setProperty('--serenade-vh', vh + 'px');
    var cssText = selectors.join('\n');
    if (!existing) {
      var style = document.createElement('style');
      style.id = VH_STYLE_ID;
      style.textContent = cssText;
      (document.head || document.documentElement).appendChild(style);
      attachResizeObserver();
      return true;
    } else if (existing.textContent !== cssText) {
      existing.textContent = cssText;
      return true;
    }
    return false;
  }

  // Universal rescue for ANY website whose virtualized/scrollable container or full-screen SPA
  // shell collapsed to 0px (e.g. WebView 159 `stretch` collapse via cross-origin CSS).
  // Never inflates empty placeholders or normal healthy webpages.
  function rescueCollapsedScrollersAndShell(vh) {
    var touched = false;
    var minWidth = Math.max(200, window.innerWidth * 0.55);

    // 1. Direct universal scroller rescue (catches virtuoso & any collapsed overflow scroller
    //    with real content or flex-grow, even inside `position: fixed`/`absolute` chat shells).
    var scrollerCandidates = [];
    try {
      var explicit = document.querySelectorAll(
        '[data-virtuoso-scroller], [data-testid="virtuoso-scroller"], [data-testid="virtuoso-item-list"], [role="log"]'
      );
      for (var e = 0; e < explicit.length; e++) scrollerCandidates.push(explicit[e]);
    } catch (_) {}

    for (var i = 0; i < scrollerCandidates.length; i++) {
      var target = scrollerCandidates[i];
      if (!target || target.nodeType !== 1) continue;
      var scroller = target.hasAttribute('data-virtuoso-scroller') ||
        target.getAttribute('data-testid') === 'virtuoso-scroller'
        ? target
        : (target.closest && target.closest('[data-virtuoso-scroller], [data-testid="virtuoso-scroller"]')) || target;

      var rect = scroller.getBoundingClientRect();
      var alreadyFixed = scroller.getAttribute('data-serenade-vh-fixed') === '1';
      if ((alreadyFixed && lastSyncedVh !== vh) || rect.height < 60) {
        var topPos = Math.max(0, Math.round(rect.top));
        var avail = Math.max(280, vh - (topPos > 0 && topPos < vh - 120 ? topPos : 0));
        var px = avail + 'px';

        var cur = scroller;
        var steps = 0;
        while (cur && cur.nodeType === 1 && cur !== document.documentElement && steps < 10) {
          var cRect = cur.getBoundingClientRect();
          if (cur.getAttribute('data-serenade-vh-fixed') === '1' || cRect.height < 60) {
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

    // 2. Universal structural collapse rescue (no hostnames):
    //    Runs ONLY when the root/app document itself is genuinely collapsed (scrollHeight < 80% of viewport).
    //    Never runs on healthy pages just because VH_STYLE_ID exists, so inner cards/wrappers are never inflated.
    var docScrollH = Math.max(
      document.documentElement ? document.documentElement.scrollHeight : 0,
      document.body ? document.body.scrollHeight : 0
    );
    var pageLooksCollapsed = docScrollH < vh * 0.8;
    if (!pageLooksCollapsed) return touched;

    var root = getAppRoot();
    if (!root) return touched;
    var queue = Array.prototype.slice.call(root.children);
    var visited = 0;
    while (queue.length > 0 && visited < 160) {
      visited++;
      var el = queue.shift();
      if (!el || el.nodeType !== 1) continue;
      var tag = el.tagName;
      if (
        tag === 'SCRIPT' || tag === 'STYLE' || tag === 'LINK' || tag === 'META' ||
        tag === 'HEADER' || tag === 'NAV' || tag === 'FOOTER' || tag === 'ASIDE' ||
        tag === 'TEXTAREA' || tag === 'INPUT' || tag === 'BUTTON' || tag === 'SVG' ||
        tag === 'PATH' || tag === 'IMG' || tag === 'NOSCRIPT'
      ) continue;

      var cs = getComputedStyle(el);
      var bf = (cs.backdropFilter || cs.webkitBackdropFilter || '').toLowerCase();
      var hasBlurFilter = bf && bf !== 'none';
      if (
        cs.display === 'none' || cs.visibility === 'hidden' ||
        cs.position === 'fixed' || cs.position === 'absolute' ||
        cs.pointerEvents === 'none' || hasBlurFilter ||
        cs.maxHeight === '0px' || el.getAttribute('aria-hidden') === 'true' ||
        parseFloat(cs.opacity) === 0
      ) continue;

      var er = el.getBoundingClientRect();
      var isScrollable = cs.overflowY === 'auto' || cs.overflowY === 'scroll';
      var hasFlexGrow = cs.flexGrow && cs.flexGrow !== '0';
      var alreadyFixedEl = el.getAttribute('data-serenade-vh-fixed') === '1';
      var hasSemanticContent = el.hasAttribute('data-testid') ||
        (el.textContent && el.textContent.trim().length > 0) ||
        !!el.querySelector('[data-virtuoso-scroller],[data-testid="virtuoso-scroller"],[role="log"],img,video,canvas,iframe,textarea,input');
      var inInitialViewport = er.top >= -vh * 0.5 && er.top <= vh * 0.9;
      var isCollapsedWrapper = er.height < 1 && er.width >= minWidth &&
        el.children.length > 0 &&
        inInitialViewport &&
        hasSemanticContent &&
        (isScrollable || hasFlexGrow || el.hasAttribute('data-testid'));

      if ((alreadyFixedEl && lastSyncedVh !== vh) || isCollapsedWrapper) {
        var topOff = Math.max(0, Math.round(er.top));
        var hPx = Math.max(280, vh - (topOff > 0 && topOff < vh - 120 ? topOff : 0)) + 'px';
        el.style.setProperty('height', hPx, 'important');
        el.style.setProperty('min-height', hPx, 'important');
        el.setAttribute('data-serenade-vh-fixed', '1');
        touched = true;
        if (isScrollable && !alreadyFixedEl) {
          try {
            el.scrollTop = Math.max(el.scrollTop, 1);
            el.dispatchEvent(new Event('scroll'));
          } catch (_) {}
        }
      }
      if (el.children.length > 0) {
        for (var c = 0; c < el.children.length; c++) queue.push(el.children[c]);
      }
    }
    return touched;
  }

  // Chromium WebView 159+ can collapse `min-height: stretch` (-webkit-fill-available) to 0px,
  // starving virtualized scrollers across SPAs. Universal no-op on healthy pages.
  function syncViewportHeight() {
    if (document.hidden) return;
    var vh = viewportHeightPx();
    if (vh <= 0) return;

    var cssPatched = patchStretchStylesheets(vh);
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
    } else if (existing && lastSyncedVh !== vh) {
      document.documentElement.style.setProperty('--serenade-vh', vh + 'px');
    }

    var shellFixed = rescueCollapsedScrollersAndShell(vh);
    lastSyncedVh = vh;
    if (cssPatched || shellFixed || (rootCollapsed && !existing)) {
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
        resizeTimer = setTimeout(syncViewportHeight, 140);
      });
      resizeObserver.observe(document.body);
    } catch (_) {}
  }

  function clearScheduledTimers() {
    for (var i = 0; i < vhTimers.length; i++) clearTimeout(vhTimers[i]);
    vhTimers = [];
  }

  function scheduleViewportSync() {
    clearScheduledTimers();
    syncViewportHeight();
    // Extended delays cover slow Cloudflare Turnstile handoffs + late React SPA mounts.
    var delays = [300, 1000, 2200, 4200, 6800];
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

  function clearStaleVhOverrides() {
    try {
      var fixed = document.querySelectorAll('[data-serenade-vh-fixed="1"]');
      for (var i = 0; i < fixed.length; i++) {
        var el = fixed[i];
        el.style.removeProperty('height');
        el.style.removeProperty('min-height');
        el.removeAttribute('data-serenade-vh-fixed');
      }
    } catch (_) {}
  }

  function notifyRoute() {
    if (routeTimer) clearTimeout(routeTimer);
    routeTimer = setTimeout(function () {
      try {
        lastHref = location.href;
        clearStaleVhOverrides();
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
    if (document.hidden) return;
    if (scrollTimer) clearTimeout(scrollTimer);
    scrollTimer = setTimeout(function () {
      if (document.hidden) return;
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
    }, 320);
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
    if (document.hidden) return;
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
    if (document.hidden) return;
    if (resizeTimer) clearTimeout(resizeTimer);
    resizeTimer = setTimeout(function () {
      syncViewportHeight();
      ensureFocusedInputVisible();
      notifyScrollColor();
    }, 100);
  }

  var origPush = history.pushState;
  var origReplace = history.replaceState;
  if (typeof origPush === 'function') {
    history.pushState = function () {
      var r = origPush.apply(this, arguments);
      if (location.href !== lastHref) notifyRoute();
      return r;
    };
  }
  if (typeof origReplace === 'function') {
    history.replaceState = function () {
      var r = origReplace.apply(this, arguments);
      if (location.href !== lastHref) notifyRoute();
      return r;
    };
  }
  window.addEventListener('popstate', notifyRoute);
  window.addEventListener('hashchange', notifyRoute);
  window.addEventListener('load', scheduleViewportSync);
  window.addEventListener('pageshow', scheduleViewportSync);
  window.addEventListener('pagehide', clearScheduledTimers);
  document.addEventListener('visibilitychange', function () {
    if (document.hidden) {
      clearScheduledTimers();
    } else {
      scheduleViewportSync();
    }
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
