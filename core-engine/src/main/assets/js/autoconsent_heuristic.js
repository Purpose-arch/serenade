(function () {
  var GUARD = '__serenadeAutoconsent';
  if (window !== window.top || window[GUARD]) return;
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

  var REJECT_PATTERNS = [
    /^reject all$/i,
    /^decline all$/i,
    /^deny all$/i,
    /^only necessary$/i,
    /^essential only$/i,
    /^accept necessary$/i,
    /^continue without accepting$/i,
    /^отклонить все$/i,
    /^только необходимые$/i,
    /^отказаться$/i,
  ];

  var BANNER_HINTS = /cookie|consent|gdpr|privacy|cmp/i;

  function matchesReject(el) {
    var text = (el.textContent || el.getAttribute('aria-label') || '').trim().replace(/\s+/g, ' ');
    if (!text || text.length > 48) return false;
    for (var i = 0; i < REJECT_PATTERNS.length; i++) {
      if (REJECT_PATTERNS[i].test(text)) return true;
    }
    return false;
  }

  function looksLikeBanner(el) {
    var cur = el;
    for (var depth = 0; depth < 6 && cur && cur !== document.body; depth++) {
      var sig = (cur.id || '') + ' ' + (cur.className || '') + ' ' + (cur.getAttribute('role') || '');
      if (BANNER_HINTS.test(String(sig))) return true;
      cur = cur.parentElement;
    }
    return false;
  }

  function runHeuristic() {
    var candidates = document.querySelectorAll('button, [role="button"], a[href="#"], a[role="button"]');
    for (var i = 0; i < candidates.length; i++) {
      var el = candidates[i];
      if (!el.offsetParent) continue;
      if (matchesReject(el) && looksLikeBanner(el)) {
        try {
          el.click();
          var bridge = window.SerenadeContentBridge;
          if (bridge && typeof bridge.postMessage === 'function') {
            bridge.postMessage(JSON.stringify({
              type: 'autoconsent_result',
              host: location.hostname || '',
              action: 'rejected_heuristic',
            }));
          }
        } catch (_) {}
        return true;
      }
    }
    return false;
  }

  setTimeout(runHeuristic, 900);
})();
