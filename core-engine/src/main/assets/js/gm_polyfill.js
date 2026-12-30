(function () {
  if (window.__serenadeGmInstalled) return;
  try {
    Object.defineProperty(window, '__serenadeGmInstalled', {
      value: true,
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {
    return;
  }

  var memStore = Object.create(null);
  function loadStore() {
    try {
      var raw = localStorage.getItem('__serenade_gm_store');
      if (raw) {
        var parsed = JSON.parse(raw);
        if (parsed && typeof parsed === 'object') {
          Object.keys(parsed).forEach(function (k) { memStore[k] = parsed[k]; });
        }
      }
    } catch (_) {}
  }
  function persistStore() {
    try { localStorage.setItem('__serenade_gm_store', JSON.stringify(memStore)); } catch (_) {}
  }
  loadStore();

  if (typeof window.GM_addStyle !== 'function') {
    window.GM_addStyle = function (css) {
      var style = document.createElement('style');
      style.textContent = String(css || '');
      (document.head || document.documentElement).appendChild(style);
      return style;
    };
  }
  if (typeof window.GM_getValue !== 'function') {
    window.GM_getValue = function (key, defaultValue) {
      return Object.prototype.hasOwnProperty.call(memStore, key) ? memStore[key] : defaultValue;
    };
  }
  if (typeof window.GM_setValue !== 'function') {
    window.GM_setValue = function (key, value) {
      memStore[String(key)] = value;
      persistStore();
    };
  }
  if (typeof window.GM_deleteValue !== 'function') {
    window.GM_deleteValue = function (key) {
      delete memStore[String(key)];
      persistStore();
    };
  }
  if (typeof window.GM_listValues !== 'function') {
    window.GM_listValues = function () {
      return Object.keys(memStore);
    };
  }
  if (typeof window.GM_openInTab !== 'function') {
    window.GM_openInTab = function (url) {
      try { return window.open(String(url), '_blank', 'noopener,noreferrer'); } catch (_) { return null; }
    };
  }
  if (typeof window.GM_setClipboard !== 'function') {
    window.GM_setClipboard = function (text) {
      try {
        if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
          navigator.clipboard.writeText(String(text || ''));
        }
      } catch (_) {}
    };
  }
  if (typeof window.GM_registerMenuCommand !== 'function') {
    window.GM_registerMenuCommand = function () { return 0; };
  }
  if (typeof window.GM_xmlhttpRequest !== 'function') {
    window.GM_xmlhttpRequest = function (details) {
      if (!details || !details.url) return { abort: function () {} };
      var controller = typeof AbortController === 'function' ? new AbortController() : null;
      fetch(details.url, {
        method: details.method || 'GET',
        headers: details.headers || undefined,
        body: details.data || undefined,
        signal: controller ? controller.signal : undefined,
      }).then(function (resp) {
        return resp.text().then(function (text) {
          if (typeof details.onload === 'function') {
            details.onload({
              status: resp.status,
              statusText: resp.statusText,
              responseText: text,
              response: text,
              finalUrl: resp.url,
            });
          }
        });
      }).catch(function (err) {
        if (typeof details.onerror === 'function') details.onerror(err);
      });
      return { abort: function () { if (controller) controller.abort(); } };
    };
  }
  if (!window.GM_info) {
    window.GM_info = {
      scriptHandler: 'Serenade',
      version: '1.0',
    };
  }
  if (!window.unsafeWindow) {
    window.unsafeWindow = window;
  }
})();
