(function () {
  try {
    if (navigator.doNotTrack !== '1') {
      Object.defineProperty(navigator, 'doNotTrack', {
        get: function () { return '1'; },
        configurable: true,
        enumerable: true,
      });
    }
  } catch (_) {}
})();
