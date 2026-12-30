(function () {
  var GUARD = '__serenadeWsShield';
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

  var NativeWebSocket = window.WebSocket;
  if (typeof NativeWebSocket !== 'function' || typeof Proxy !== 'function') return;

  function isAuthOrChallenge(url) {
    return /captcha|turnstile|challenge-platform|oauth2|signin/i.test(String(url || ''));
  }

  function shouldBlock(wsUrl) {
    try {
      if (isAuthOrChallenge(location.href) || isAuthOrChallenge(wsUrl)) return false;
      var shield = window.SerenadeShieldBridge;
      if (shield && typeof shield.shouldBlockWebSocket === 'function') {
        return !!shield.shouldBlockWebSocket(wsUrl, location.href);
      }
    } catch (_) {}
    return false;
  }

  var guarded = new Proxy(NativeWebSocket, {
    construct: function (target, args, newTarget) {
      try {
        if (args.length) {
          var abs = new URL(String(args[0]), location.href).href;
          if (shouldBlock(abs)) {
            var replaced = Array.prototype.slice.call(args);
            replaced[0] = 'wss://websocket.blocked.invalid/';
            return Reflect.construct(target, replaced, newTarget);
          }
        }
      } catch (_) {}
      return Reflect.construct(target, args, newTarget);
    },
  });

  try {
    Object.defineProperty(window, 'WebSocket', {
      value: guarded,
      configurable: true,
      writable: true,
    });
  } catch (_) {}
})();
