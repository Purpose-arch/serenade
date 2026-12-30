(function () {
  var GUARD = '__sNotifGuard';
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
  var NativeNotification = window.Notification;
  var permState = 'default';

  function SerenadeNotification(title, options) {
    if (!(this instanceof SerenadeNotification)) {
      return new SerenadeNotification(title, options);
    }
    var opts = options || {};
    this.title = String(title || '');
    this.body = String(opts.body || '');
    this.tag = String(opts.tag || '');
    if (permState === 'granted' && bridge && typeof bridge.postMessage === 'function') {
      try {
        bridge.postMessage(JSON.stringify({
          type: 'web_notification',
          title: this.title,
          body: this.body,
          tag: this.tag,
          host: location.hostname || '',
        }));
      } catch (_) {}
    } else if (typeof NativeNotification === 'function' && permState === 'granted') {
      try { return new NativeNotification(title, options); } catch (_) {}
    }
  }

  SerenadeNotification.prototype.close = function () {};
  Object.defineProperty(SerenadeNotification, 'permission', {
    get: function () { return permState; },
    configurable: true,
  });

  SerenadeNotification.requestPermission = function (callback) {
    return new Promise(function (resolve) {
      var res = permState === 'granted' ? 'granted' : 'denied';
      if (bridge && typeof bridge.postMessage === 'function') {
        try {
          bridge.postMessage(JSON.stringify({
            type: 'notification_permission_request',
            host: location.hostname || '',
          }));
        } catch (_) {}
      }
      if (typeof callback === 'function') callback(res);
      resolve(res);
    });
  };

  try {
    Object.defineProperty(window, 'Notification', {
      value: SerenadeNotification,
      configurable: true,
      writable: true,
    });
  } catch (_) {}
})();
