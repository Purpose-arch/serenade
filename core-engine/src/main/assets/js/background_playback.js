(function () {
  'use strict';
  var FLAG = '__serenadeBgPlayback';
  if (window[FLAG]) return;
  try {
    Object.defineProperty(window, FLAG, { value: true, configurable: true, enumerable: false, writable: false });
  } catch (_) { return; }

  try {
    var hiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden') ||
      Object.getOwnPropertyDescriptor(document, 'hidden');
    var visDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState') ||
      Object.getOwnPropertyDescriptor(document, 'visibilityState');

    var active = false;

    Object.defineProperty(Document.prototype, 'hidden', {
      configurable: true,
      get: function () {
        if (active) return false;
        return hiddenDesc && hiddenDesc.get ? hiddenDesc.get.call(this) : false;
      },
    });
    Object.defineProperty(Document.prototype, 'visibilityState', {
      configurable: true,
      get: function () {
        if (active) return 'visible';
        return visDesc && visDesc.get ? visDesc.get.call(this) : 'visible';
      },
    });

    document.addEventListener('visibilitychange', function (e) {
      if (active) {
        e.stopImmediatePropagation();
      }
    }, true);

    Object.defineProperty(window, '__serenadeSetBackgroundPlayback', {
      value: function (enabled) { active = !!enabled; },
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {}
})();
