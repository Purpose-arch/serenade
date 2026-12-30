(function () {
  var key = '__gpc_' + Math.random().toString(36).slice(2, 10);
  if (window[key]) return;
  try {
    Object.defineProperty(window, key, {
      value: true,
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {}

  try {
    if (!('globalPrivacyControl' in navigator) || navigator.globalPrivacyControl !== true) {
      Object.defineProperty(navigator, 'globalPrivacyControl', {
        get: function () { return true; },
        configurable: true,
        enumerable: true,
      });
    }
  } catch (_) {}
})();
