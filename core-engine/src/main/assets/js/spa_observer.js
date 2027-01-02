// Lightweight SPA soft-navigation observer.
// Zero DOM/CSS rewriting, zero scroll listeners, zero focus hijacking, zero touchstart IPC.
(function () {
  if (window.__serenadeSpaInstalled) return;
  window.__serenadeSpaInstalled = true;

  var routeTimer = null;
  var lastHref = location.href;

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

  function postBridge(payload) {
    try {
      var bridge = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function')
        ? window.SerenadeContentBridge
        : window.SerenadePageBridge;
      if (bridge && typeof bridge.postMessage === 'function') {
        bridge.postMessage(JSON.stringify(payload));
      }
    } catch (_) {}
  }

  function notifyRoute() {
    if (routeTimer) clearTimeout(routeTimer);
    routeTimer = setTimeout(function () {
      lastHref = location.href;
      postBridge({
        type: 'spa_route',
        url: lastHref,
        color: sampleEdge(),
      });
    }, 220);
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
})();
