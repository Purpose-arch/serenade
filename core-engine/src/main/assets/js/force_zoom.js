(function () {
  var GUARD = '__serenadeForceZoom';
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
  var blocked = /^(user-scalable|maximum-scale)\s*=/i;
  function fix(meta) {
    var content = meta.getAttribute('content');
    if (content === null) return;
    var parts = content.split(/[,;]/).map(function (p) { return p.trim(); }).filter(function (p) {
      return p && !blocked.test(p);
    });
    parts.push('user-scalable=yes', 'maximum-scale=10');
    var next = parts.join(', ');
    if (next !== content) meta.setAttribute('content', next);
  }
  function scan() {
    var list = document.getElementsByTagName('meta');
    for (var i = 0; i < list.length; i++) {
      if (String(list[i].getAttribute('name') || '').toLowerCase() === 'viewport') fix(list[i]);
    }
  }
  if (typeof MutationObserver === 'function') {
    new MutationObserver(scan).observe(document, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['content', 'name'],
    });
  }
  scan();
})();
