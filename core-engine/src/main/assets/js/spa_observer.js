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
