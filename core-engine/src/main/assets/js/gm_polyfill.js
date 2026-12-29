// Mandatory GM_* polyfill executed in WORLD_ISOLATED for GreasyFork userscripts.
(function () {
  if (window.__serenadeGmInstalled) return;
  window.__serenadeGmInstalled = true;

  window.GM_addStyle = window.GM_addStyle || function (css) {
    const style = document.createElement('style');
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);
    return style;
  };

  const memoryStore = new Map();
  window.GM_getValue = window.GM_getValue || function (key, defaultValue) {
    if (memoryStore.has(key)) return memoryStore.get(key);
    try {
      const raw = localStorage.getItem('__serenade_gm_' + key);
      if (raw !== null) return JSON.parse(raw);
    } catch (_) {}
    return defaultValue;
  };

  window.GM_setValue = window.GM_setValue || function (key, value) {
    memoryStore.set(key, value);
    try {
      localStorage.setItem('__serenade_gm_' + key, JSON.stringify(value));
    } catch (_) {}
    if (window.SerenadeUserscriptBridge && typeof window.SerenadeUserscriptBridge.postMessage === 'function') {
      try {
        window.SerenadeUserscriptBridge.postMessage(JSON.stringify({
          type: 'gm_set',
          key: String(key),
          value: JSON.stringify(value),
        }));
      } catch (_) {}
    }
  };
})();
