// SPA soft-navigation observer for YouTube, Rutube, and JanitorAI.
(function () {
  if (window.__serenadeSpaInstalled) return;
  window.__serenadeSpaInstalled = true;

  let timer = null;
  function notifyRoute() {
    if (timer) clearTimeout(timer);
    timer = setTimeout(() => {
      try {
        const color = typeof window.__serenadeSampleTopColor === 'function'
          ? window.__serenadeSampleTopColor()
          : '';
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

  const origPush = history.pushState;
  const origReplace = history.replaceState;
  history.pushState = function () {
    const r = origPush.apply(this, arguments);
    notifyRoute();
    return r;
  };
  history.replaceState = function () {
    const r = origReplace.apply(this, arguments);
    notifyRoute();
    return r;
  };
  window.addEventListener('popstate', notifyRoute);

  if (typeof MutationObserver !== 'undefined') {
    const observer = new MutationObserver(() => {
      if (observer.__lastHref !== location.href) {
        observer.__lastHref = location.href;
        notifyRoute();
      }
    });
    observer.__lastHref = location.href;
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
})();
