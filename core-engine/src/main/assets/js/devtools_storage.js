(function () {
  function dumpStorage(store) {
    var out = [];
    if (!store) return out;
    try {
      for (var i = 0; i < store.length && i < 100; i++) {
        var k = store.key(i);
        if (k === null) continue;
        var v = store.getItem(k) || '';
        out.push({ key: k, value: v.slice(0, 200), size: v.length });
      }
    } catch (_) {}
    return out;
  }

  window.__serenadeInspectStorage = function () {
    return JSON.stringify({
      origin: location.origin,
      localStorage: dumpStorage(window.localStorage),
      sessionStorage: dumpStorage(window.sessionStorage),
      cookieCount: document.cookie ? document.cookie.split(';').filter(Boolean).length : 0,
    });
  };
})();
