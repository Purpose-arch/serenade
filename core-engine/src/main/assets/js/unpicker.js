(function () {
  'use strict';
  var OVERLAY_ID = '__serenade_unpicker_bar';
  var STYLE_ID = '__serenade_unpicker_style';
  var USER_RULES_STYLE_ID = '__serenade_user_rules';
  var ROOT_ATTR = 'data-serenade-picker';

  function makeSvgIcon(pathD) {
    var ns = 'http://www.w3.org/2000/svg';
    var svg = document.createElementNS(ns, 'svg');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('width', '15');
    svg.setAttribute('height', '15');
    svg.setAttribute('fill', 'none');
    svg.setAttribute('stroke', 'currentColor');
    svg.setAttribute('stroke-width', '2.1');
    svg.setAttribute('stroke-linecap', 'round');
    svg.setAttribute('stroke-linejoin', 'round');
    svg.style.display = 'block';
    svg.style.flexShrink = '0';
    var p = document.createElementNS(ns, 'path');
    p.setAttribute('d', pathD);
    svg.appendChild(p);
    return svg;
  }

  function ensureStyles() {
    if (document.getElementById(STYLE_ID)) return;
    var style = document.createElement('style');
    style.id = STYLE_ID;
    style.setAttribute(ROOT_ATTR, '1');
    style.textContent =
      '#' + OVERLAY_ID + ' button{transition:transform 120ms cubic-bezier(0.2,0.8,0.2,1),opacity 140ms ease,background-color 140ms ease;-webkit-tap-highlight-color:transparent;outline:none;}' +
      '#' + OVERLAY_ID + ' button:active:not(:disabled){transform:scale(0.95);}';
    (document.head || document.documentElement).appendChild(style);
  }

  function stop() {
    var existing = document.getElementById(OVERLAY_ID);
    if (existing) existing.remove();
    var st = document.getElementById(STYLE_ID);
    if (st) st.remove();
  }

  function start(host, selectors) {
    stop();
    var list = Array.isArray(selectors) ? selectors.slice() : [];
    if (!document.body) return false;
    ensureStyles();

    var accent = '#FF453A';
    var accentGlow = 'rgba(255,69,58,0.30)';

    // Unified concentric Liquid Glass sheet matching element_picker.js (R_outer=24, pad=10 -> R_inner=14)
    var bar = document.createElement('div');
    bar.id = OVERLAY_ID;
    bar.setAttribute(ROOT_ATTR, '1');
    bar.style.cssText =
      'position:fixed;left:14px;right:14px;bottom:calc(16px + env(safe-area-inset-bottom,0px));z-index:2147483647;' +
      'max-height:48vh;display:flex;flex-direction:column;gap:8px;padding:10px;' +
      'background:rgba(24,25,29,0.84);' +
      '-webkit-backdrop-filter:blur(26px) saturate(185%);backdrop-filter:blur(26px) saturate(185%);' +
      'color:#F3F4F6;border-radius:24px;' +
      'border:1px solid rgba(255,255,255,0.14);' +
      'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;' +
      'box-shadow:0 14px 40px rgba(0,0,0,0.42),inset 0 1px 0 rgba(255,255,255,0.16);';

    var header = document.createElement('div');
    header.setAttribute(ROOT_ATTR, '1');
    header.style.cssText =
      'display:flex;align-items:center;gap:8px;height:40px;padding:0 6px 0 12px;flex-shrink:0;' +
      'border-radius:14px;background:rgba(255,255,255,0.06);';

    var dot = document.createElement('span');
    dot.setAttribute(ROOT_ATTR, '1');
    dot.style.cssText =
      'width:7px;height:7px;border-radius:999px;flex-shrink:0;background:' + accent + ';' +
      'box-shadow:0 0 8px ' + accentGlow + ';';

    var title = document.createElement('div');
    title.setAttribute(ROOT_ATTR, '1');
    title.style.cssText =
      'flex:1;min-width:0;font-size:12.5px;font-weight:500;letter-spacing:-0.01em;' +
      'color:rgba(243,244,246,0.92);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;';

    var badge = document.createElement('span');
    badge.setAttribute(ROOT_ATTR, '1');
    badge.style.cssText =
      'display:none;align-items:center;justify-content:center;min-width:20px;height:20px;' +
      'padding:0 6px;border-radius:999px;font-size:11px;font-weight:600;' +
      'background:rgba(255,255,255,0.14);color:#fff;font-variant-numeric:tabular-nums;';

    var closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.setAttribute(ROOT_ATTR, '1');
    closeBtn.setAttribute('aria-label', 'close');
    closeBtn.style.cssText =
      'width:28px;height:28px;border:0;border-radius:999px;padding:0;' +
      'display:inline-flex;align-items:center;justify-content:center;flex-shrink:0;' +
      'background:rgba(255,255,255,0.10);color:rgba(243,244,246,0.88);cursor:pointer;';
    closeBtn.appendChild(makeSvgIcon('M7 7l10 10M17 7L7 17'));
    closeBtn.addEventListener('click', stop);

    header.appendChild(dot);
    header.appendChild(title);
    header.appendChild(badge);
    header.appendChild(closeBtn);
    bar.appendChild(header);

    var listWrap = document.createElement('div');
    listWrap.setAttribute(ROOT_ATTR, '1');
    listWrap.style.cssText =
      'display:flex;flex-direction:column;gap:8px;overflow-y:auto;min-height:0;';
    bar.appendChild(listWrap);

    function renderRules() {
      while (listWrap.firstChild) listWrap.removeChild(listWrap.firstChild);
      if (list.length) {
        title.textContent = 'hidden blocks';
        badge.textContent = String(list.length);
        badge.style.display = 'inline-flex';
      } else {
        title.textContent = 'no hidden blocks for this site';
        badge.style.display = 'none';
      }

      list.forEach(function (sel, idx) {
        var row = document.createElement('div');
        row.setAttribute('data-unpicker-row', '1');
        row.setAttribute(ROOT_ATTR, '1');
        row.style.cssText =
          'display:flex;align-items:center;gap:8px;height:44px;padding:0 6px 0 12px;flex-shrink:0;' +
          'border-radius:14px;background:rgba(255,255,255,0.06);';

        var code = document.createElement('div');
        code.setAttribute(ROOT_ATTR, '1');
        code.style.cssText =
          'flex:1;min-width:0;font-size:12px;font-weight:500;letter-spacing:-0.01em;' +
          'white-space:nowrap;overflow:hidden;text-overflow:ellipsis;color:rgba(243,244,246,0.88);';
        code.textContent = sel;

        var del = document.createElement('button');
        del.type = 'button';
        del.setAttribute(ROOT_ATTR, '1');
        del.textContent = 'restore';
        del.style.cssText =
          'border:0;border-radius:10px;height:32px;min-width:74px;padding:0 12px;flex-shrink:0;' +
          'background:' + accent + ';color:#FFFFFF;font-size:12px;font-weight:600;cursor:pointer;';
        del.addEventListener('click', function () {
          list.splice(idx, 1);
          if (typeof window.__serenadeApplyUserRules === 'function') {
            window.__serenadeApplyUserRules(list);
          } else {
            var st = document.getElementById(USER_RULES_STYLE_ID);
            if (st) {
              st.textContent = list.map(function (s) {
                return s + '{display:none!important;visibility:hidden!important;}';
              }).join('\n');
            }
          }
          try {
            var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function')
              ? window.SerenadeContentBridge
              : window.SerenadePageBridge;
            if (__sb && typeof __sb.postMessage === 'function') {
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
        listWrap.appendChild(row);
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
