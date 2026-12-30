// Lightweight SPA soft-navigation, focused-input reveal, and debounced edge-color observer.
// No CSS/DOM layout rewriting or viewport hacks.
(function () {
  if (window.__serenadeSpaInstalled) return;
  window.__serenadeSpaInstalled = true;

  var routeTimer = null;
  var scrollTimer = null;
  var resizeTimer = null;
  var focusTimers = [];
  var lastHref = location.href;
  var lastEdgeColor = '';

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
        var color = sampleEdge();
        if (color) lastEdgeColor = color;
        var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') ? window.SerenadeContentBridge : window.SerenadePageBridge; if (__sb && typeof __sb.postMessage === 'function') {
          __sb.postMessage(JSON.stringify({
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
          var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') ? window.SerenadeContentBridge : window.SerenadePageBridge; if (__sb && typeof __sb.postMessage === 'function') {
            __sb.postMessage(JSON.stringify({
              type: 'edge_color',
              color: color,
            }));
          }
        }
      } catch (_) {}
    }, 320);
  }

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
  function isPtrBlocked(startTarget, touches) {
    try {
      if (touches && touches.length > 1) return true;
      var vv = window.visualViewport;
      if (vv && vv.scale && vv.scale > 1.03) return true;
      var sel = window.getSelection ? String(window.getSelection()).trim() : '';
      if (sel.length > 0) return true;

      var docEl = document.documentElement;
      var root = document.scrollingElement || docEl || document.body;
      if (root && root.scrollTop > 0.5) return true;
      if ((window.scrollY || window.pageYOffset || 0) > 0.5) return true;

      if (docEl) {
        var docStyle = getComputedStyle(docEl);
        if (docStyle.overscrollBehaviorY === 'contain' || docStyle.overscrollBehaviorY === 'none') return true;
      }
      if (document.body) {
        var bodyStyle = getComputedStyle(document.body);
        if (bodyStyle.overscrollBehaviorY === 'contain' || bodyStyle.overscrollBehaviorY === 'none') return true;
      }

      var node = startTarget;
      var depth = 0;
      while (node && depth < 32) {
        if (node.nodeType === 1) {
          var tag = node.tagName;
          if (tag === 'SELECT' || tag === 'INPUT' || tag === 'TEXTAREA') return true;
          if (node.isContentEditable) return true;
          var role = node.getAttribute && node.getAttribute('role');
          if (role === 'dialog' || role === 'listbox' || role === 'menu' || role === 'textbox' || role === 'combobox') return true;
          if (node.getAttribute && node.getAttribute('aria-modal') === 'true') return true;

          var cs = getComputedStyle(node);
          // Standard W3C signal: elements that claim vertical gestures (draggable overlays,
          // lightboxes, sliders, canvases, maps, horizontal carousels) must never trigger PTR.
          var ta = cs.touchAction || '';
          if (ta === 'none' || ta === 'pinch-zoom' || (ta.indexOf('pan-x') !== -1 && ta.indexOf('pan-y') === -1)) {
            return true;
          }
          var oy = cs.overflowY;
          if (oy === 'auto' || oy === 'scroll' || oy === 'overlay') {
            var scrollable = node.scrollHeight > node.clientHeight + 2;
            if (scrollable) {
              var isColReverse = cs.flexDirection === 'column-reverse';
              var distFromTop = isColReverse
                ? (node.scrollHeight - node.clientHeight + node.scrollTop)
                : node.scrollTop;
              if (distFromTop > 0.5) return true;
              if (cs.overscrollBehaviorY === 'contain' || cs.overscrollBehaviorY === 'none') return true;
              // Fixed/absolute scrollable overlays (dropdowns, drawers, popovers, modals) should
              // own vertical touch gestures even when still at scrollTop === 0.
              if (cs.position === 'fixed' || cs.position === 'absolute') return true;
            }
          }
        }
        node = node.assignedSlot || node.parentNode || node.host || null;
        depth++;
      }
    } catch (_) {}
    return false;
  }

  var lastPtrAllowed = null;

  function postPtrState(allowed) {
    var next = !!allowed;
    lastPtrAllowed = next;
    try {
      var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') ? window.SerenadeContentBridge : window.SerenadePageBridge; if (__sb && typeof __sb.postMessage === 'function') {
        __sb.postMessage(JSON.stringify({
          type: 'ptr_state',
          allowed: next,
        }));
      }
    } catch (_) {}
  }

  document.addEventListener('touchstart', function (e) {
    postPtrState(!isPtrBlocked(e.target, e.touches));
  }, { capture: true, passive: true });

  document.addEventListener('scroll', function () {
    // Deduplicate to avoid saturating ContentBridge's per-second rate limit during continuous scrolling.
    if (lastPtrAllowed !== false) {
      postPtrState(false);
    }
  }, { capture: true, passive: true });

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
})();
