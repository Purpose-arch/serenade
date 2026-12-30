(function () {
  var GUARD = '__sClipGuard';
  if (window[GUARD]) return;
  try {
    Object.defineProperty(window, GUARD, {
      value: true,
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {}

  var bridge = window.SerenadeContentBridge;
  if (!bridge || typeof bridge.postMessage !== 'function') return;

  function post(payload) {
    try {
      bridge.postMessage(JSON.stringify(payload));
    } catch (_) {}
  }

  var origClipboard = navigator.clipboard;
  if (!origClipboard) return;

  var origReadText = typeof origClipboard.readText === 'function'
    ? origClipboard.readText.bind(origClipboard)
    : null;
  var origWriteText = typeof origClipboard.writeText === 'function'
    ? origClipboard.writeText.bind(origClipboard)
    : null;

  if (origWriteText) {
    try {
      origClipboard.writeText = function (text) {
        post({ type: 'clipboard_write', length: String(text || '').length });
        return origWriteText(String(text || ''));
      };
    } catch (_) {}
  }

  if (origReadText) {
    try {
      origClipboard.readText = function () {
        post({ type: 'clipboard_read_attempt', host: location.hostname || '' });
        return origReadText();
      };
    } catch (_) {}
  }
})();
