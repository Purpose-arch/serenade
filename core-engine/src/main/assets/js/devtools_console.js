(function () {
  var GUARD = '__serenadeDevConsole';
  if (window[GUARD]) return;
  try {
    Object.defineProperty(window, GUARD, {
      value: true,
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {
    return;
  }

  var MAX_ENTRIES = 200;
  var buffer = [];
  function push(level, args) {
    try {
      var text = Array.prototype.slice.call(args).map(function (a) {
        if (typeof a === 'string') return a;
        try { return JSON.stringify(a); } catch (_) { return String(a); }
      }).join(' ');
      if (buffer.length >= MAX_ENTRIES) buffer.shift();
      buffer.push({ level: level, text: text.slice(0, 1000), ts: Date.now() });
    } catch (_) {}
  }

  ['log', 'info', 'warn', 'error'].forEach(function (level) {
    var orig = console[level];
    if (typeof orig !== 'function') return;
    console[level] = function () {
      push(level, arguments);
      return orig.apply(console, arguments);
    };
  });

  window.addEventListener('error', function (e) {
    push('error', [e.message || 'script error', (e.filename || '') + ':' + (e.lineno || 0)]);
  });
  window.addEventListener('unhandledrejection', function (e) {
    push('error', ['unhandledrejection:', e.reason]);
  });

  window.__serenadeGetConsoleLogs = function () {
    return JSON.stringify(buffer);
  };
  window.__serenadeClearConsoleLogs = function () {
    buffer.length = 0;
  };
})();
