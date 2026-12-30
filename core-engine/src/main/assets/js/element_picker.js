(function () {
  'use strict';

  var USER_RULES_STYLE_ID = '__serenade_user_rules';
  var PICKER_ROOT_ATTR = 'data-serenade-picker';
  var PICKER_OVERLAY_ID = '__serenade_picker_overlay';
  var PICKER_HIGHLIGHT_ID = '__serenade_picker_highlight';
  var PICKER_BAR_ID = '__serenade_picker_bar';
  var PICKER_LABEL_ID = '__serenade_picker_label';
  var PICKER_STATE_KEY = '__serenadePickerState';

  function setHiddenGlobal(key, value) {
    try {
      Object.defineProperty(window, key, {
        value: value,
        configurable: true,
        enumerable: false,
        writable: true,
      });
    } catch (e) {
      window[key] = value;
    }
  }

  function sanitizeSelector(sel) {
    if (!sel || typeof sel !== 'string') return '';
    var s = sel.trim();
    if (!s || s.length > 512) return '';
    if (/[{}\\/]|<\/style/i.test(s)) return '';
    try {
      document.querySelectorAll(s);
      return s;
    } catch (e) {
      return '';
    }
  }

  function applyUserRules(selectors) {
    if (!document || (!document.head && !document.documentElement)) return;
    var list = Array.isArray(selectors) ? selectors : [];
    var clean = [];
    for (var i = 0; i < list.length; i++) {
      var s = sanitizeSelector(list[i]);
      if (s && clean.indexOf(s) === -1) clean.push(s);
    }
    var existing = document.getElementById(USER_RULES_STYLE_ID);
    if (!clean.length) {
      if (existing) existing.remove();
      return;
    }
    var css = clean.map(function (s) {
      return s + '{display:none!important;visibility:hidden!important;}';
    }).join('\n');
    if (existing) {
      if (existing.textContent !== css) existing.textContent = css;
      return;
    }
    var style = document.createElement('style');
    style.id = USER_RULES_STYLE_ID;
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);
  }

  function deepElementFromEvent(e) {
    var el = e.target;
    if (typeof e.clientX === 'number' && typeof e.clientY === 'number') {
      var hit = document.elementFromPoint(e.clientX, e.clientY);
      while (hit && hit.shadowRoot && typeof hit.shadowRoot.elementFromPoint === 'function') {
        var inner = hit.shadowRoot.elementFromPoint(e.clientX, e.clientY);
        if (!inner || inner === hit) break;
        hit = inner;
      }
      if (hit && !isPickerNode(hit)) el = hit;
    }
    return el;
  }

  function isStableId(id) {
    if (!id || typeof id !== 'string') return false;
    if (id.length > 64) return false;
    if (/^\d/.test(id)) return false;
    if (/\d{4,}/.test(id)) return false;
    if (/^[a-f0-9-]{16,}$/i.test(id)) return false;
    if (/^(?:react|radix|headlessui|ember|ng|vue|svelte|css|sc)[-_]/i.test(id)) return false;
    return true;
  }

  function isStableClass(cls) {
    if (!cls || typeof cls !== 'string') return false;
    if (cls.length < 2 || cls.length > 48) return false;
    if (/^(?:css|sc|jsx|svelte|emotion|mui|chakra|tw)-?[a-z0-9]{5,}$/i.test(cls)) return false;
    if (/^[a-z]{1,2}\d{2,}$/i.test(cls)) return false;
    if (/^(?:active|hover|focus|selected|open|closed|visible|hidden|show|hide|is-|has-|js-)/i.test(cls)) return false;
    if (/[^a-zA-Z0-9_-]/.test(cls)) return false;
    return true;
  }

  function cssEscapeIdent(name) {
    if (window.CSS && typeof window.CSS.escape === 'function') {
      return window.CSS.escape(name);
    }
    return String(name).replace(/[^a-zA-Z0-9_-]/g, '\\$&');
  }

  function segmentForElement(el, includeNth) {
    if (!el || el.nodeType !== 1) return '';
    var tag = el.tagName.toLowerCase();
    if (el.id && isStableId(el.id)) {
      return '#' + cssEscapeIdent(el.id);
    }
    var seg = tag;
    var classes = [];
    if (el.classList && el.classList.length) {
      for (var i = 0; i < el.classList.length && classes.length < 2; i++) {
        var c = el.classList[i];
        if (isStableClass(c)) classes.push('.' + cssEscapeIdent(c));
      }
    }
    if (classes.length) {
      seg += classes.join('');
    } else if (el.getAttribute) {
      var role = el.getAttribute('role');
      var testId = el.getAttribute('data-testid');
      var aria = el.getAttribute('aria-label');
      if (testId && testId.length <= 48 && !/\d{4,}/.test(testId)) {
        seg += '[data-testid="' + testId.replace(/"/g, '\\"') + '"]';
      } else if (role && /^[a-z-]+$/.test(role)) {
        seg += '[role="' + role + '"]';
      } else if (aria && aria.length <= 36 && !/["\\]/.test(aria)) {
        seg += '[aria-label="' + aria + '"]';
      }
    }
    if (includeNth && el.parentElement) {
      var sameTag = [];
      var sib = el.parentElement.firstElementChild;
      while (sib) {
        if (sib.tagName === el.tagName) sameTag.push(sib);
        sib = sib.nextElementSibling;
      }
      if (sameTag.length > 1) {
        var idx = sameTag.indexOf(el) + 1;
        seg += ':nth-of-type(' + idx + ')';
      }
    }
    return seg;
  }

  function buildSelector(el) {
    if (!el || el.nodeType !== 1 || el === document.body || el === document.documentElement) return '';
    if (el.id && isStableId(el.id)) {
      var directId = '#' + cssEscapeIdent(el.id);
      try {
        if (document.querySelectorAll(directId).length === 1) return directId;
      } catch (e) {}
    }

    var parts = [];
    var cur = el;
    var depth = 0;
    while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && depth < 5) {
      var seg = segmentForElement(cur, false);
      parts.unshift(seg);
      var candidate = parts.join(' > ');
      try {
        if (document.querySelectorAll(candidate).length === 1) return candidate;
      } catch (e) {}
      if (seg.charAt(0) === '#') break;
      var segNth = segmentForElement(cur, true);
      parts[0] = segNth;
      candidate = parts.join(' > ');
      try {
        if (document.querySelectorAll(candidate).length === 1) return candidate;
      } catch (e) {}
      cur = cur.parentElement;
      depth++;
    }
    return sanitizeSelector(parts.join(' > '));
  }

  function unlockBodyScrollIfOverlay(el) {
    try {
      var cs = window.getComputedStyle(el);
      if (cs && (cs.position === 'fixed' || cs.position === 'sticky')) {
        if (document.documentElement && window.getComputedStyle(document.documentElement).overflow === 'hidden') {
          document.documentElement.style.setProperty('overflow', 'auto', 'important');
        }
        if (document.body && window.getComputedStyle(document.body).overflow === 'hidden') {
          document.body.style.setProperty('overflow', 'auto', 'important');
        }
      }
    } catch (e) {}
  }

  var pickerState = window[PICKER_STATE_KEY] || null;

  function isPickerNode(el) {
    var cur = el;
    while (cur && cur.nodeType === 1) {
      if (cur.hasAttribute && cur.hasAttribute(PICKER_ROOT_ATTR)) return true;
      cur = cur.parentElement;
    }
    return false;
  }

  function clearPreview() {
    if (!pickerState || !pickerState.previewHidden) return;
    for (var i = 0; i < pickerState.previewHidden.length; i++) {
      var item = pickerState.previewHidden[i];
      try {
        if (item.prev === '') item.el.style.removeProperty('display');
        else item.el.style.setProperty('display', item.prev, item.priority);
      } catch (e) {}
    }
    pickerState.previewHidden = null;
    if (pickerState.previewBtn) pickerState.previewBtn.textContent = 'preview';
  }

  function updateHighlight() {
    if (!pickerState || !pickerState.highlight || !pickerState.label) return;
    var el = pickerState.current;
    if (!el || el.nodeType !== 1 || el === document.body || el === document.documentElement) {
      pickerState.highlight.style.display = 'none';
      pickerState.label.textContent = pickerState.mode === 'zap' ? 'tap element to zap (session)' : 'tap element to hide';
      pickerState.hideBtn.disabled = true;
      pickerState.hideBtn.style.opacity = '0.45';
      if (pickerState.previewBtn) {
        pickerState.previewBtn.disabled = true;
        pickerState.previewBtn.style.opacity = '0.45';
      }
      return;
    }
    var rect = el.getBoundingClientRect();
    var h = pickerState.highlight;
    h.style.display = 'block';
    h.style.left = Math.max(0, rect.left) + 'px';
    h.style.top = Math.max(0, rect.top) + 'px';
    h.style.width = Math.max(8, rect.width) + 'px';
    h.style.height = Math.max(8, rect.height) + 'px';

    var sel = buildSelector(el);
    pickerState.selector = sel;
    var count = 0;
    try {
      if (sel) count = document.querySelectorAll(sel).length;
    } catch (e) {}
    var tag = el.tagName.toLowerCase();
    pickerState.label.textContent = sel ? (sel + (count > 1 ? ' (' + count + ')' : '')) : tag;
    var canAct = pickerState.mode === 'zap' ? true : !!sel;
    pickerState.hideBtn.disabled = !canAct;
    pickerState.hideBtn.style.opacity = canAct ? '1' : '0.45';
    if (pickerState.previewBtn) {
      pickerState.previewBtn.disabled = !sel;
      pickerState.previewBtn.style.opacity = sel ? '1' : '0.45';
    }
  }

  function selectTarget(el) {
    if (!el || el.nodeType !== 1 || isPickerNode(el)) return;
    if (el === document.body || el === document.documentElement) return;
    clearPreview();
    pickerState.current = el;
    pickerState.history = [];
    updateHighlight();
  }

  function onCaptureClick(e) {
    if (!pickerState) return;
    if (isPickerNode(e.target)) return;
    e.preventDefault();
    e.stopPropagation();
    e.stopImmediatePropagation();
    var target = deepElementFromEvent(e);
    if (pickerState.mode === 'zap') {
      if (target && target !== document.body && target !== document.documentElement && !isPickerNode(target)) {
        unlockBodyScrollIfOverlay(target);
        target.remove();
        pickerState.current = null;
        updateHighlight();
      }
      return;
    }
    selectTarget(target);
  }

  function onCaptureTouchMove() {
    if (!pickerState) return;
    updateHighlight();
  }

  function onKeyDown(e) {
    if (!pickerState) return;
    if (e.key === 'Escape') {
      e.preventDefault();
      stopElementPicker();
    }
  }

  function stopElementPicker() {
    if (!pickerState) return;
    clearPreview();
    try {
      document.removeEventListener('click', onCaptureClick, true);
      window.removeEventListener('scroll', onCaptureTouchMove, true);
      window.removeEventListener('resize', onCaptureTouchMove, true);
      window.removeEventListener('keydown', onKeyDown, true);
      var ov = document.getElementById(PICKER_OVERLAY_ID);
      if (ov) ov.remove();
      var bar = document.getElementById(PICKER_BAR_ID);
      if (bar) bar.remove();
    } catch (e) {}
    pickerState = null;
    setHiddenGlobal(PICKER_STATE_KEY, null);
  }

  function startPickerWithMode(mode) {
    stopElementPicker();
    if (!document.body) return false;

    var isZap = mode === 'zap';
    var accent = isZap ? '#FF9F0A' : '#0A84FF';
    var accentBg = isZap ? 'rgba(255,159,10,0.20)' : 'rgba(10,132,255,0.18)';

    var overlay = document.createElement('div');
    overlay.id = PICKER_OVERLAY_ID;
    overlay.setAttribute(PICKER_ROOT_ATTR, '1');
    overlay.style.cssText = 'position:fixed;inset:0;pointer-events:none;z-index:2147483645;';

    var highlight = document.createElement('div');
    highlight.id = PICKER_HIGHLIGHT_ID;
    highlight.setAttribute(PICKER_ROOT_ATTR, '1');
    highlight.style.cssText =
      'position:fixed;display:none;pointer-events:none;' +
      'border:2px solid ' + accent + ';background:' + accentBg + ';' +
      'border-radius:6px;box-sizing:border-box;z-index:2147483646;' +
      'transition:all 80ms ease-out;';
    overlay.appendChild(highlight);

    var bar = document.createElement('div');
    bar.id = PICKER_BAR_ID;
    bar.setAttribute(PICKER_ROOT_ATTR, '1');
    bar.style.cssText =
      'position:fixed;left:12px;right:12px;bottom:16px;z-index:2147483647;' +
      'display:flex;flex-direction:column;gap:8px;padding:12px;' +
      'background:rgba(20,20,24,0.94);color:#fff;border-radius:18px;' +
      'border:1px solid rgba(255,255,255,0.14);font-family:system-ui,-apple-system,sans-serif;' +
      'box-shadow:0 8px 32px rgba(0,0,0,0.45);';

    var label = document.createElement('div');
    label.id = PICKER_LABEL_ID;
    label.setAttribute(PICKER_ROOT_ATTR, '1');
    label.style.cssText =
      'font-size:12px;color:rgba(255,255,255,0.78);white-space:nowrap;' +
      'overflow:hidden;text-overflow:ellipsis;padding:0 2px;font-family:monospace;';
    label.textContent = isZap ? 'tap element to zap (session)' : 'tap element to hide';

    var row = document.createElement('div');
    row.style.cssText = 'display:flex;gap:8px;align-items:center;';

    function makeBtn(text, bg, flex) {
      var b = document.createElement('button');
      b.type = 'button';
      b.setAttribute(PICKER_ROOT_ATTR, '1');
      b.textContent = text;
      b.style.cssText =
        'border:0;border-radius:12px;padding:10px 10px;font-size:12px;font-weight:600;' +
        'color:#fff;background:' + bg + ';flex:' + flex + ';cursor:pointer;';
      return b;
    }

    var upBtn = makeBtn('↑ parent', 'rgba(255,255,255,0.12)', '1');
    var downBtn = makeBtn('↓ child', 'rgba(255,255,255,0.12)', '1');
    var previewBtn = makeBtn('preview', 'rgba(255,255,255,0.12)', '1');
    var cancelBtn = makeBtn('done', 'rgba(255,255,255,0.12)', '0.9');
    var hideBtn = makeBtn(isZap ? 'zap' : 'hide', accent, '1');
    hideBtn.disabled = true;
    hideBtn.style.opacity = '0.45';
    previewBtn.disabled = true;
    previewBtn.style.opacity = '0.45';

    upBtn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      if (!pickerState || !pickerState.current) return;
      clearPreview();
      var p = pickerState.current.parentElement;
      if (p && p !== document.body && p !== document.documentElement) {
        pickerState.history.push(pickerState.current);
        pickerState.current = p;
        updateHighlight();
      }
    });

    downBtn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      if (!pickerState || !pickerState.history.length) return;
      clearPreview();
      pickerState.current = pickerState.history.pop();
      updateHighlight();
    });

    previewBtn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      if (!pickerState || !pickerState.selector) return;
      if (pickerState.previewHidden) {
        clearPreview();
        return;
      }
      var hidden = [];
      try {
        var nodes = document.querySelectorAll(pickerState.selector);
        for (var i = 0; i < nodes.length; i++) {
          var n = nodes[i];
          if (isPickerNode(n)) continue;
          hidden.push({
            el: n,
            prev: n.style.getPropertyValue('display'),
            priority: n.style.getPropertyPriority('display'),
          });
          n.style.setProperty('display', 'none', 'important');
        }
      } catch (err) {}
      pickerState.previewHidden = hidden;
      previewBtn.textContent = 'show';
    });

    cancelBtn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      stopElementPicker();
    });

    hideBtn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      if (!pickerState) return;
      if (pickerState.mode === 'zap') {
        if (pickerState.current) {
          unlockBodyScrollIfOverlay(pickerState.current);
          pickerState.current.remove();
          pickerState.current = null;
          updateHighlight();
        }
        return;
      }
      if (!pickerState.selector) return;
      var sel = pickerState.selector;
      var host = (window.location && window.location.hostname ? window.location.hostname : '').toLowerCase();
      if (pickerState.current) unlockBodyScrollIfOverlay(pickerState.current);
      clearPreview();
      var existing = document.getElementById(USER_RULES_STYLE_ID);
      var currentCss = existing ? (existing.textContent + '\n') : '';
      var ruleCss = sel + '{display:none!important;visibility:hidden!important;}';
      if (!existing) {
        existing = document.createElement('style');
        existing.id = USER_RULES_STYLE_ID;
        (document.head || document.documentElement).appendChild(existing);
      }
      existing.textContent = currentCss + ruleCss;

      try {
        var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') ? window.SerenadeContentBridge : window.SerenadePageBridge; if (__sb && typeof __sb.postMessage === 'function') {
          __sb.postMessage(JSON.stringify({
            type: 'element_rule_add',
            host: host,
            selector: sel,
          }));
        }
      } catch (err) {}
      stopElementPicker();
    });

    if (!isZap) {
      row.appendChild(upBtn);
      row.appendChild(downBtn);
      row.appendChild(previewBtn);
    }
    row.appendChild(cancelBtn);
    row.appendChild(hideBtn);
    bar.appendChild(label);
    bar.appendChild(row);

    document.documentElement.appendChild(overlay);
    document.documentElement.appendChild(bar);

    pickerState = {
      mode: mode,
      overlay: overlay,
      highlight: highlight,
      bar: bar,
      label: label,
      hideBtn: hideBtn,
      previewBtn: isZap ? null : previewBtn,
      previewHidden: null,
      current: null,
      history: [],
      selector: '',
    };
    setHiddenGlobal(PICKER_STATE_KEY, pickerState);

    document.addEventListener('click', onCaptureClick, true);
    window.addEventListener('scroll', onCaptureTouchMove, true);
    window.addEventListener('resize', onCaptureTouchMove, true);
    window.addEventListener('keydown', onKeyDown, true);
    return true;
  }

  function startElementPicker() {
    return startPickerWithMode('hide');
  }

  function startElementZapper() {
    return startPickerWithMode('zap');
  }

  setHiddenGlobal('__serenadeApplyUserRules', applyUserRules);
  setHiddenGlobal('__serenadeStartElementPicker', startElementPicker);
  setHiddenGlobal('__serenadeStartElementZapper', startElementZapper);
  setHiddenGlobal('__serenadeStopElementPicker', stopElementPicker);
})();
