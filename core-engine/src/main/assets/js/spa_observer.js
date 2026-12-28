// SPA soft-navigation and debounced edge-color observer.
(function () {
  if (window.__serenadeSpaInstalled) return;
  window.__serenadeSpaInstalled = true;

  var routeTimer = null;
  var scrollTimer = null;
  var lastEdgeColor = '';

  function sampleEdge() {
    if (typeof window.__serenadeSampleEdgeColor === 'function') {
      return window.__serenadeSampleEdgeColor(window.__serenadeBarEdge || 'top');
    }
    if (typeof window.__serenadeSampleTopColor === 'function') {
      return window.__serenadeSampleTopColor();
    }
    return '';
  }

  function notifyRoute() {
    if (routeTimer) clearTimeout(routeTimer);
    routeTimer = setTimeout(function () {
      try {
        var color = sampleEdge();
        if (color) lastEdgeColor = color;
        if (window.SerenadePageBridge && typeof window.SerenadePageBridge.postMessage === 'function') {
          window.SerenadePageBridge.postMessage(JSON.stringify({
            type: 'spa_route',
            url: location.href,
            color: color,
          }));
        }
      } catch (_) {}
    }, 150);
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
    }, 180);
  }

  var origPush = history.pushState;
  var origReplace = history.replaceState;
  history.pushState = function () {
    var r = origPush.apply(this, arguments);
    notifyRoute();
    return r;
  };
  history.replaceState = function () {
    var r = origReplace.apply(this, arguments);
    notifyRoute();
    return r;
  };
  window.addEventListener('popstate', notifyRoute);
  window.addEventListener('scroll', notifyScrollColor, { passive: true });
  window.addEventListener('resize', notifyScrollColor, { passive: true });

  if (typeof MutationObserver !== 'undefined') {
    var observer = new MutationObserver(function () {
      if (observer.__lastHref !== location.href) {
        observer.__lastHref = location.href;
        notifyRoute();
      }
    });
    observer.__lastHref = location.href;
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
})();
