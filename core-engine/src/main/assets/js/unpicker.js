(function () {
  'use strict';
  var OVERLAY_ID = '__serenade_unpicker_bar';
  var STYLE_ID = '__serenade_user_rules';

  function stop() {
    var existing = document.getElementById(OVERLAY_ID);
    if (existing) existing.remove();
  }

  function start(host, selectors) {
    stop();
    var list = Array.isArray(selectors) ? selectors.slice() : [];
    if (!document.body) return false;

    var bar = document.createElement('div');
    bar.id = OVERLAY_ID;
    bar.style.cssText =
      'position:fixed;left:12px;right:12px;bottom:16px;z-index:2147483647;' +
      'max-height:46vh;overflow:auto;display:flex;flex-direction:column;gap:8px;padding:12px;' +
      'background:rgba(20,20,24,0.95);color:#fff;border-radius:18px;' +
      'border:1px solid rgba(255,255,255,0.14);font-family:system-ui,-apple-system,sans-serif;' +
      'box-shadow:0 8px 32px rgba(0,0,0,0.45);';

    var header = document.createElement('div');
    header.style.cssText = 'display:flex;justify-content:space-between;align-items:center;';
    var title = document.createElement('span');
    title.style.cssText = 'font-size:13px;font-weight:600;';
    title.textContent = list.length ? ('hidden rules (' + list.length + ')') : 'no hidden rules for this site';
    var closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.textContent = 'done';
    closeBtn.style.cssText = 'border:0;border-radius:10px;padding:6px 12px;background:rgba(255,255,255,0.14);color:#fff;font-size:12px;font-weight:600;';
    closeBtn.addEventListener('click', stop);
    header.appendChild(title);
    header.appendChild(closeBtn);
    bar.appendChild(header);

    function renderRules() {
      var rows = bar.querySelectorAll('[data-unpicker-row]');
      for (var r = 0; r < rows.length; r++) rows[r].remove();
      title.textContent = list.length ? ('hidden rules (' + list.length + ')') : 'no hidden rules for this site';

      list.forEach(function (sel, idx) {
        var row = document.createElement('div');
        row.setAttribute('data-unpicker-row', '1');
        row.style.cssText = 'display:flex;gap:8px;align-items:center;background:rgba(255,255,255,0.06);padding:8px 10px;border-radius:12px;';
        var code = document.createElement('div');
        code.style.cssText = 'flex:1;font-family:monospace;font-size:11px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;color:rgba(255,255,255,0.85);';
        code.textContent = sel;
        var del = document.createElement('button');
        del.type = 'button';
        del.textContent = 'restore';
        del.style.cssText = 'border:0;border-radius:8px;padding:5px 10px;background:#FF453A;color:#fff;font-size:11px;font-weight:600;';
        del.addEventListener('click', function () {
          list.splice(idx, 1);
          if (typeof window.__serenadeApplyUserRules === 'function') {
            window.__serenadeApplyUserRules(list);
          } else {
            var st = document.getElementById(STYLE_ID);
            if (st) st.textContent = list.map(function (s) { return s + '{display:none!important;visibility:hidden!important;}'; }).join('\n');
          }
          try {
            var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') ? window.SerenadeContentBridge : window.SerenadePageBridge; if (__sb && typeof __sb.postMessage === 'function') {
              __sb.postMessage(JSON.stringify({
                type: 'element_rule_remove',
                host: String(host || location.hostname || '').toLowerCase(),
                selector: sel,
              }));
            }
          } catch (_) {}
          renderRules();
        });
        row.appendChild(code);
        row.appendChild(del);
        bar.appendChild(row);
      });
    }

    renderRules();
    document.documentElement.appendChild(bar);
    return true;
  }

  try {
    Object.defineProperty(window, '__serenadeStartElementUnpicker', {
      value: start,
      configurable: true,
      enumerable: false,
      writable: false,
    });
    Object.defineProperty(window, '__serenadeStopElementUnpicker', {
      value: stop,
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {
    window.__serenadeStartElementUnpicker = start;
    window.__serenadeStopElementUnpicker = stop;
  }
})();
