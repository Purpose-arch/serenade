(function () {
  var GUARD = '__serenadePrivacyShieldInstalled';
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

  // 1. Global Privacy Control (GPC) signal matching Brave/Firefox.
  try {
    if (!('globalPrivacyControl' in navigator)) {
      Object.defineProperty(navigator, 'globalPrivacyControl', {
        get: function () { return true; },
        configurable: false,
      });
    }
  } catch (_) {}

  // 2. WebSocket tracker blocking via native Rust adblock-rust engine ($websocket rules).
  // Android WebView's shouldInterceptRequest never receives WebSocket handshakes, so we
  // intercept `new WebSocket(url, protocols)` at document-start and simulate a clean
  // async error/close if the Rust engine marks the socket URL as blocked.
  try {
    var NativeWebSocket = window.WebSocket;
    if (typeof NativeWebSocket === 'function') {
      var resolveWsUrl = function (raw) {
        try {
          return new URL(String(raw), window.location.href).href;
        } catch (_) {
          return String(raw);
        }
      };

      var shouldBlockWs = function (resolvedUrl) {
        try {
          if (!window.SerenadeShieldBridge || typeof window.SerenadeShieldBridge.shouldBlockWebSocket !== 'function') {
            return false;
          }
          if (!/^wss?:\/\//i.test(resolvedUrl)) return false;
          return !!window.SerenadeShieldBridge.shouldBlockWebSocket(resolvedUrl, window.location.href);
        } catch (_) {
          return false;
        }
      };

      var createBlockedSocket = function (resolvedUrl) {
        var listeners = Object.create(null);
        var sock = Object.create(NativeWebSocket.prototype);
        Object.defineProperties(sock, {
          url: { value: resolvedUrl, enumerable: true },
          readyState: { value: NativeWebSocket.CLOSED, enumerable: true },
          bufferedAmount: { value: 0, enumerable: true },
          extensions: { value: '', enumerable: true },
          protocol: { value: '', enumerable: true },
          binaryType: { value: 'blob', writable: true, enumerable: true },
          onopen: { value: null, writable: true, enumerable: true },
          onmessage: { value: null, writable: true, enumerable: true },
          onerror: { value: null, writable: true, enumerable: true },
          onclose: { value: null, writable: true, enumerable: true },
          send: { value: function () {}, enumerable: true },
          close: { value: function () {}, enumerable: true },
          addEventListener: {
            value: function (type, fn) {
              if (typeof fn !== 'function') return;
              if (!listeners[type]) listeners[type] = [];
              listeners[type].push(fn);
            },
            enumerable: true,
          },
          removeEventListener: {
            value: function (type, fn) {
              var arr = listeners[type];
              if (!arr) return;
              var i = arr.indexOf(fn);
              if (i >= 0) arr.splice(i, 1);
            },
            enumerable: true,
          },
          dispatchEvent: {
            value: function (evt) {
              var arr = listeners[evt.type] || [];
              for (var i = 0; i < arr.length; i++) {
                try { arr[i].call(sock, evt); } catch (_) {}
              }
              var handler = sock['on' + evt.type];
              if (typeof handler === 'function') {
                try { handler.call(sock, evt); } catch (_) {}
              }
              return true;
            },
            enumerable: true,
          },
        });
        setTimeout(function () {
          try {
            sock.dispatchEvent(new Event('error'));
            var closeEvt = typeof CloseEvent === 'function'
              ? new CloseEvent('close', { code: 1006, reason: 'Blocked', wasClean: false })
              : new Event('close');
            sock.dispatchEvent(closeEvt);
          } catch (_) {}
        }, 0);
        return sock;
      };

      var WrappedWebSocket = function (url, protocols) {
        var resolved = resolveWsUrl(url);
        if (shouldBlockWs(resolved)) {
          return createBlockedSocket(resolved);
        }
        if (protocols !== undefined) {
          return new NativeWebSocket(url, protocols);
        }
        return new NativeWebSocket(url);
      };
      WrappedWebSocket.prototype = NativeWebSocket.prototype;
      WrappedWebSocket.CONNECTING = NativeWebSocket.CONNECTING;
      WrappedWebSocket.OPEN = NativeWebSocket.OPEN;
      WrappedWebSocket.CLOSING = NativeWebSocket.CLOSING;
      WrappedWebSocket.CLOSED = NativeWebSocket.CLOSED;

      Object.defineProperty(window, 'WebSocket', {
        value: WrappedWebSocket,
        writable: true,
        configurable: true,
      });
    }
  } catch (_) {}

  // 3. WebRTC local/private IP leak hardening.
  // Filters host candidates exposing LAN IPv4/IPv6 addresses (10.x, 172.16-31.x,
  // 192.168.x, 169.254.x, fc00:/fd00:/fe80:) before they reach page scripts.
  try {
    var privateIpRe = /\b(?:10\.\d{1,3}\.\d{1,3}\.\d{1,3}|192\.168\.\d{1,3}\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.\d{1,3}|169\.254\.\d{1,3}\.\d{1,3}|f[cd][0-9a-f]{2}:|fe80:)/i;
    var isLeakingCandidate = function (cand) {
      if (!cand || !cand.candidate) return false;
      var line = String(cand.candidate);
      if (line.indexOf(' typ host') === -1 && line.indexOf(' typ srflx') === -1) return false;
      return privateIpRe.test(line);
    };

    var patchPeerConnection = function (name) {
      var NativePC = window[name];
      if (typeof NativePC !== 'function') return;
      var proto = NativePC.prototype;
      if (!proto || proto.__serenadePatched) return;
      proto.__serenadePatched = true;

      var origAddEventListener = proto.addEventListener;
      if (typeof origAddEventListener === 'function') {
        proto.addEventListener = function (type, listener, options) {
          if (type === 'icecandidate' && typeof listener === 'function') {
            var wrapped = function (event) {
              if (event && event.candidate && isLeakingCandidate(event.candidate)) return;
              return listener.call(this, event);
            };
            return origAddEventListener.call(this, type, wrapped, options);
          }
          return origAddEventListener.call(this, type, listener, options);
        };
      }

      var desc = Object.getOwnPropertyDescriptor(proto, 'onicecandidate');
      if (desc && typeof desc.set === 'function') {
        Object.defineProperty(proto, 'onicecandidate', {
          get: function () { return this.__serenadeOnIce || null; },
          set: function (fn) {
            this.__serenadeOnIce = fn;
            var wrapped = typeof fn === 'function'
              ? function (event) {
                if (event && event.candidate && isLeakingCandidate(event.candidate)) return;
                return fn.call(this, event);
              }
              : fn;
            return desc.set.call(this, wrapped);
          },
          configurable: true,
        });
      }
    };

    patchPeerConnection('RTCPeerConnection');
    patchPeerConnection('webkitRTCPeerConnection');
  } catch (_) {}
})();
