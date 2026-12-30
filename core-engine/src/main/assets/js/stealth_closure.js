(function () {
  var prefix = '__sc_' + Math.random().toString(36).slice(2, 10) + '_';
  var ran = prefix + 'ran';
  if (window[ran]) return;

  function defineHidden(target, name, value) {
    try {
      Object.defineProperty(target, name, {
        value: value,
        configurable: true,
        enumerable: false,
        writable: false,
      });
    } catch (_) {}
  }

  function resolveTopUrl() {
    var topUrl = location.href;
    try {
      var ancestors = location.ancestorOrigins;
      if (ancestors && ancestors.length) {
        topUrl = ancestors[ancestors.length - 1];
      }
    } catch (_) {}
    return topUrl;
  }

  function captureAndDeleteBridge(name) {
    var ref = null;
    try {
      ref = window[name];
      if (ref !== undefined) delete window[name];
    } catch (_) {}
    return ref;
  }

  defineHidden(window, ran, true);
  defineHidden(window, prefix + 'helpers', {
    defineHidden: defineHidden,
    resolveTopUrl: resolveTopUrl,
    captureAndDeleteBridge: captureAndDeleteBridge,
  });
})();
