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

  function defineGmApi(name, value) {
    if (Object.prototype.hasOwnProperty.call(window, name)) return;
    try {
      Object.defineProperty(window, name, {
        value: value,
        configurable: true,
        enumerable: false,
        writable: false,
      });
    } catch (_) {}
  }

  function isSafeHttpUrl(raw) {
    if (typeof raw !== 'string' || !raw) return false;
    try {
      var parsed = new URL(raw, window.location.href);
      return parsed.protocol === 'https:' || parsed.protocol === 'http:';
    } catch (_) {
      return false;
    }
  }

  // Keep GM storage isolated in closure memory (never site localStorage) and mirror writes to Room.
  var memStore = Object.create(null);

  function postGmBridge(payload) {
    try {
      var raw = JSON.stringify(payload);
      if (raw.length > 32768) return;
      if (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') {
        window.SerenadeContentBridge.postMessage(raw);
      } else if (window.SerenadePageBridge && typeof window.SerenadePageBridge.postMessage === 'function') {
        window.SerenadePageBridge.postMessage(raw);
      }
    } catch (_) {}
  }

  defineGmApi('__serenadeGmHydrate', function (scriptId, entries) {
    if (!entries || typeof entries !== 'object') return;
    var prefix = String(scriptId || 0) + ':';
    var keys = Object.keys(entries);
    for (var i = 0; i < keys.length; i++) {
      var k = keys[i];
      if (Object.prototype.hasOwnProperty.call(entries, k)) {
        memStore[prefix + k] = entries[k];
      }
    }
  });

  defineGmApi('GM_addStyle', function (css) {
    var style = document.createElement('style');
    style.textContent = String(css || '');
    (document.head || document.documentElement).appendChild(style);
    return style;
  });

  defineGmApi('GM_getValue', function (key, defaultValue) {
    var k = String(key);
    return Object.prototype.hasOwnProperty.call(memStore, k) ? memStore[k] : defaultValue;
  });

  defineGmApi('GM_setValue', function (key, value) {
    var k = String(key);
    if (k.length === 0 || k.length > 256) return;
    memStore[k] = value;
    try {
      var serialized = JSON.stringify(value);
      if (typeof serialized === 'string' && serialized.length <= 16384) {
        postGmBridge({ type: 'gm_set_value', scriptId: 0, key: k, value: serialized });
      }
    } catch (_) {}
  });

  defineGmApi('GM_deleteValue', function (key) {
    var k = String(key);
    if (k.length === 0 || k.length > 256) return;
    delete memStore[k];
    postGmBridge({ type: 'gm_delete_value', scriptId: 0, key: k });
  });

  defineGmApi('GM_listValues', function () {
    return Object.keys(memStore);
  });

  defineGmApi('GM_openInTab', function (url) {
    var raw = String(url || '');
    if (!isSafeHttpUrl(raw)) return null;
    try { return window.open(raw, '_blank', 'noopener,noreferrer'); } catch (_) { return null; }
  });

  defineGmApi('GM_setClipboard', function (text) {
    try {
      if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
        navigator.clipboard.writeText(String(text || ''));
      }
    } catch (_) {}
  });

  defineGmApi('GM_registerMenuCommand', function () { return 0; });

  defineGmApi('GM_xmlhttpRequest', function (details) {
    if (!details || !isSafeHttpUrl(String(details.url || ''))) {
      if (details && typeof details.onerror === 'function') {
        details.onerror(new Error('Blocked unsafe URL scheme in GM_xmlhttpRequest'));
      }
      return { abort: function () {} };
    }
    var controller = typeof AbortController === 'function' ? new AbortController() : null;
    var timeoutId = null;
    var timedOut = false;
    var timeoutMs = typeof details.timeout === 'number' && details.timeout > 0 ? details.timeout : 0;
    if (controller && timeoutMs > 0) {
      timeoutId = setTimeout(function () {
        timedOut = true;
        controller.abort();
      }, timeoutMs);
    }
    if (typeof details.onloadstart === 'function') {
      try { details.onloadstart({ readyState: 1 }); } catch (_) {}
    }
    fetch(details.url, {
      method: details.method || 'GET',
      headers: details.headers || undefined,
      body: details.data || undefined,
      signal: controller ? controller.signal : undefined,
    }).then(function (resp) {
      return resp.text().then(function (text) {
        if (timeoutId) clearTimeout(timeoutId);
        var payload = {
          readyState: 4,
          status: resp.status,
          statusText: resp.statusText,
          responseText: text,
          response: text,
          finalUrl: resp.url,
        };
        if (typeof details.onreadystatechange === 'function') {
          try { details.onreadystatechange(payload); } catch (_) {}
        }
        if (typeof details.onload === 'function') {
          details.onload(payload);
        }
      });
    }).catch(function (err) {
      if (timeoutId) clearTimeout(timeoutId);
      if (timedOut && typeof details.ontimeout === 'function') {
        details.ontimeout(err);
      } else if (typeof details.onerror === 'function') {
        details.onerror(err);
      }
    });
    return {
      abort: function () {
        if (timeoutId) clearTimeout(timeoutId);
        if (controller) controller.abort();
      },
    };
  });

  defineGmApi('GM_info', Object.freeze({
    scriptHandler: 'Serenade',
    version: '1.0',
  }));
})();
