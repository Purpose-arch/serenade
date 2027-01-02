(function () {
  'use strict';

  var USER_RULES_STYLE_ID = '__serenade_user_rules';
  var PICKER_ROOT_ATTR = 'data-serenade-picker';
  var PICKER_OVERLAY_ID = '__serenade_picker_overlay';
  var PICKER_HIGHLIGHT_ID = '__serenade_picker_highlight';
  var PICKER_BAR_ID = '__serenade_picker_bar';
  var PICKER_STYLE_ID = '__serenade_picker_style';
  var PICKER_LABEL_ID = '__serenade_picker_label';
  var PICKER_STATE_KEY = '__serenadePickerState';

  var MORPH_BEZIER = 'cubic-bezier(0.22, 1.06, 0.36, 1.00)';
  var SETTLE_BEZIER = 'cubic-bezier(0.28, 1.00, 0.42, 1.00)';
  var TOUCH_BEZIER = 'cubic-bezier(0.20, 0.96, 0.30, 1.00)';
  var exitTimer = null;

  function motionMode() {
    var m = window.__serenadeMotionMode;
    if (m === 'off' || m === 'reduced' || m === 'full') return m;
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      return 'reduced';
    }
    return 'full';
  }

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
        var targets = [document.documentElement, document.body];
        for (var i = 0; i < targets.length; i++) {
          var t = targets[i];
          if (t && window.getComputedStyle(t).overflow === 'hidden') {
            if (!t.hasAttribute('data-serenade-prev-overflow')) {
              t.setAttribute('data-serenade-prev-overflow', t.style.getPropertyValue('overflow') || '');
              t.setAttribute('data-serenade-prev-overflow-prio', t.style.getPropertyPriority('overflow') || '');
            }
            t.style.setProperty('overflow', 'auto', 'important');
          }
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

  function setButtonLabel(btn, text) {
    if (!btn) return;
    var span = btn.querySelector('.srn-btn-text');
    if (span) span.textContent = text;
    else btn.textContent = text;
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
    var previewLabel = (pickerState.labels && pickerState.labels.preview) || 'preview';
    setButtonLabel(pickerState.previewBtn, previewLabel);
  }

  function setBtnEnabled(btn, enabled) {
    if (!btn) return;
    btn.disabled = !enabled;
    btn.style.opacity = enabled ? '1' : '0.38';
  }

  function updateHighlight() {
    if (!pickerState || !pickerState.highlight || !pickerState.label) return;
    var el = pickerState.current;
    var isZap = pickerState.mode === 'zap';
    var h = pickerState.highlight;
    var l = pickerState.labels || {};
    if (!el || el.nodeType !== 1 || el === document.body || el === document.documentElement) {
      h.style.opacity = '0';
      h.style.transform = 'scale(0.97)';
      pickerState.label.textContent = isZap
        ? (l.tapToZap || 'tap a block to zap for this session')
        : (l.tapToHide || 'tap a block to hide it');
      if (pickerState.badge) {
        pickerState.badge.style.display = 'none';
      }
      setBtnEnabled(pickerState.hideBtn, false);
      setBtnEnabled(pickerState.previewBtn, false);
      setBtnEnabled(pickerState.upBtn, false);
      setBtnEnabled(pickerState.downBtn, false);
      return;
    }
    var rect = el.getBoundingClientRect();
    h.style.left = Math.max(0, rect.left) + 'px';
    h.style.top = Math.max(0, rect.top) + 'px';
    h.style.width = Math.max(8, rect.width) + 'px';
    h.style.height = Math.max(8, rect.height) + 'px';
    try {
      var br = window.getComputedStyle(el).borderRadius;
      h.style.borderRadius = (br && br !== '0px') ? br : '10px';
    } catch (_) {
      h.style.borderRadius = '10px';
    }
    h.style.opacity = '1';
    h.style.transform = 'scale(1)';

    var sel = buildSelector(el);
    pickerState.selector = sel;
    var count = 0;
    try {
      if (sel) count = document.querySelectorAll(sel).length;
    } catch (e) {}
    var tag = el.tagName.toLowerCase();
    pickerState.label.textContent = sel || tag;
    if (pickerState.badge) {
      if (count > 1) {
        var countChanged = pickerState.badge.textContent !== String(count);
        pickerState.badge.textContent = String(count);
        pickerState.badge.style.display = 'inline-flex';
        if (countChanged && typeof window.__serenadeBounceBadge === 'function') {
          window.__serenadeBounceBadge(pickerState.badge);
        }
      } else {
        pickerState.badge.style.display = 'none';
      }
    }
    var canAct = isZap ? true : !!sel;
    setBtnEnabled(pickerState.hideBtn, canAct);
    setBtnEnabled(pickerState.previewBtn, !!sel);
    setBtnEnabled(pickerState.upBtn, !!(el.parentElement && el.parentElement !== document.body && el.parentElement !== document.documentElement));
    setBtnEnabled(pickerState.downBtn, !!(pickerState.history && pickerState.history.length > 0));
  }

  function animateAndRemoveElement(target) {
    if (!target || target === document.body || target === document.documentElement || isPickerNode(target)) return;
    unlockBodyScrollIfOverlay(target);
    var mode = motionMode();
    if (mode !== 'full') {
      target.remove();
      return;
    }
    try {
      var removed = false;
      var finishRemove = function () {
        if (removed) return;
        removed = true;
        target.removeEventListener('transitionend', onDone);
        if (target.parentNode) target.remove();
      };
      var onDone = function (ev) {
        if (ev && ev.target === target) finishRemove();
      };
      target.addEventListener('transitionend', onDone);
      target.style.transition = 'opacity 180ms ease, transform 180ms ' + SETTLE_BEZIER;
      target.style.transformOrigin = 'center center';
      target.style.pointerEvents = 'none';
      requestAnimationFrame(function () {
        target.style.opacity = '0';
        target.style.transform = 'scale(0.95)';
      });
      setTimeout(finishRemove, 240);
    } catch (_) {
      target.remove();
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
      animateAndRemoveElement(target);
      pickerState.current = null;
      updateHighlight();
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
      stopElementPicker(false);
    }
  }

  function cleanupDomNodes(ov, bar, st) {
    try {
      if (ov && ov.parentNode) ov.remove();
      if (bar && bar.parentNode) bar.remove();
      if (st && st.parentNode) st.remove();
    } catch (_) {}
  }

  function stopElementPicker(immediate) {
    if (exitTimer) {
      clearTimeout(exitTimer);
      exitTimer = null;
    }
    if (pickerState) {
      clearPreview();
      try {
        document.removeEventListener('click', onCaptureClick, true);
        window.removeEventListener('scroll', onCaptureTouchMove, true);
        window.removeEventListener('resize', onCaptureTouchMove, true);
        window.removeEventListener('keydown', onKeyDown, true);
      } catch (_) {}
      pickerState = null;
      setHiddenGlobal(PICKER_STATE_KEY, null);
    }

    var ov = document.getElementById(PICKER_OVERLAY_ID);
    var bar = document.getElementById(PICKER_BAR_ID);
    var st = document.getElementById(PICKER_STYLE_ID);
    var mode = motionMode();

    if (!ov && !bar) {
      if (st) st.remove();
      return;
    }

    if (immediate || mode === 'off') {
      cleanupDomNodes(ov, bar, st);
      return;
    }

    if (ov) {
      ov.style.transition = 'opacity 160ms ease';
      ov.style.opacity = '0';
    }
    if (bar) {
      if (mode === 'reduced') {
        bar.style.transition = 'opacity 140ms ease';
        bar.style.opacity = '0';
      } else {
        bar.style.transition = 'transform 220ms ' + SETTLE_BEZIER + ', opacity 160ms ease';
        bar.style.transform = 'translate3d(0,26px,0) scale(0.94)';
        bar.style.opacity = '0';
      }
    }

    exitTimer = setTimeout(function () {
      exitTimer = null;
      cleanupDomNodes(ov, bar, st);
    }, mode === 'reduced' ? 150 : 230);
  }

  function ensurePickerStyles() {
    if (document.getElementById(PICKER_STYLE_ID)) return;
    var style = document.createElement('style');
    style.id = PICKER_STYLE_ID;
    style.setAttribute(PICKER_ROOT_ATTR, '1');
    style.textContent =
      '#' + PICKER_BAR_ID + '{transition:transform 300ms ' + MORPH_BEZIER + ',opacity 220ms ' + SETTLE_BEZIER + ';transform-origin:center bottom;}' +
      '#' + PICKER_BAR_ID + ' button{transition:transform 190ms ' + TOUCH_BEZIER + ',opacity 140ms ease,background-color 140ms ease;-webkit-tap-highlight-color:transparent;outline:none;}' +
      '#' + PICKER_BAR_ID + ' button:active:not(:disabled){transform:scale(0.94);}' +
      '@media (prefers-reduced-motion: reduce){#' + PICKER_BAR_ID + ',#' + PICKER_HIGHLIGHT_ID + ',#' + PICKER_BAR_ID + ' button{transition:opacity 120ms ease !important;}}';
    (document.head || document.documentElement).appendChild(style);
  }

  function startPickerWithMode(mode, labels) {
    stopElementPicker(true);
    if (!document.body) return false;
    ensurePickerStyles();

    var l = labels && typeof labels === 'object' ? labels : {};
    var txtTapToZap = typeof l.tapToZap === 'string' && l.tapToZap ? l.tapToZap : 'tap a block to zap for this session';
    var txtTapToHide = typeof l.tapToHide === 'string' && l.tapToHide ? l.tapToHide : 'tap a block to hide it';
    var txtClose = typeof l.close === 'string' && l.close ? l.close : 'close';
    var txtUp = typeof l.up === 'string' && l.up ? l.up : 'up';
    var txtDown = typeof l.down === 'string' && l.down ? l.down : 'down';
    var txtSelectParent = typeof l.selectParent === 'string' && l.selectParent ? l.selectParent : 'select parent';
    var txtSelectChild = typeof l.selectChild === 'string' && l.selectChild ? l.selectChild : 'select child';
    var txtPreview = typeof l.preview === 'string' && l.preview ? l.preview : 'preview';
    var txtShow = typeof l.show === 'string' && l.show ? l.show : 'show';
    var txtZap = typeof l.zap === 'string' && l.zap ? l.zap : 'zap';
    var txtHide = typeof l.hide === 'string' && l.hide ? l.hide : 'hide';
    var normalizedLabels = {
      tapToZap: txtTapToZap,
      tapToHide: txtTapToHide,
      close: txtClose,
      up: txtUp,
      down: txtDown,
      selectParent: txtSelectParent,
      selectChild: txtSelectChild,
      preview: txtPreview,
      show: txtShow,
      zap: txtZap,
      hide: txtHide,
    };

    var pMode = motionMode();
    var isZap = mode === 'zap';
    var accent = isZap ? '#FF9F0A' : '#0A84FF';
    var accentBg = isZap ? 'rgba(255,159,10,0.16)' : 'rgba(10,132,255,0.16)';
    var accentGlow = isZap ? 'rgba(255,159,10,0.30)' : 'rgba(10,132,255,0.32)';

    var overlay = document.createElement('div');
    overlay.id = PICKER_OVERLAY_ID;
    overlay.setAttribute(PICKER_ROOT_ATTR, '1');
    overlay.style.cssText = 'position:fixed;inset:0;pointer-events:none;z-index:2147483645;';

    var highlight = document.createElement('div');
    highlight.id = PICKER_HIGHLIGHT_ID;
    highlight.setAttribute(PICKER_ROOT_ATTR, '1');
    highlight.style.cssText =
      'position:fixed;pointer-events:none;opacity:0;transform:scale(0.97);' +
      'border:1.8px solid ' + accent + ';background:' + accentBg + ';' +
      'border-radius:10px;box-sizing:border-box;z-index:2147483646;' +
      'box-shadow:0 0 0 3px ' + accentGlow + ';' +
      'transition:left 190ms ' + TOUCH_BEZIER + ',top 190ms ' + TOUCH_BEZIER + ',width 190ms ' + TOUCH_BEZIER + ',height 190ms ' + TOUCH_BEZIER + ',border-radius 190ms ' + TOUCH_BEZIER + ',opacity 160ms ease,transform 190ms ' + TOUCH_BEZIER + ';';
    overlay.appendChild(highlight);

    // Concentric Liquid Glass bottom sheet: R_outer = 24px, padding = 10px -> R_inner = 14px
    var bar = document.createElement('div');
    bar.id = PICKER_BAR_ID;
    bar.setAttribute(PICKER_ROOT_ATTR, '1');
    bar.style.cssText =
      'position:fixed;left:14px;right:14px;bottom:calc(16px + env(safe-area-inset-bottom,0px));z-index:2147483647;' +
      'display:flex;flex-direction:column;gap:8px;padding:10px;' +
      'background:rgba(24,25,29,0.84);' +
      '-webkit-backdrop-filter:blur(26px) saturate(185%);backdrop-filter:blur(26px) saturate(185%);' +
      'color:#F3F4F6;border-radius:24px;' +
      'border:1px solid rgba(255,255,255,0.14);' +
      'font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;' +
      'box-shadow:0 14px 40px rgba(0,0,0,0.42),inset 0 1px 0 rgba(255,255,255,0.16);' +
      (pMode === 'off' ? 'opacity:1;transform:none;' :
        pMode === 'reduced' ? 'opacity:0;transform:none;' :
          'opacity:0;transform:translate3d(0,28px,0) scale(0.94);');

    var header = document.createElement('div');
    header.setAttribute(PICKER_ROOT_ATTR, '1');
    header.style.cssText =
      'display:flex;align-items:center;gap:8px;height:40px;padding:0 6px 0 12px;' +
      'border-radius:14px;background:rgba(255,255,255,0.06);';

    var dot = document.createElement('span');
    dot.setAttribute(PICKER_ROOT_ATTR, '1');
    dot.style.cssText =
      'width:7px;height:7px;border-radius:999px;flex-shrink:0;background:' + accent + ';' +
      'box-shadow:0 0 8px ' + accentGlow + ';';

    var label = document.createElement('div');
    label.id = PICKER_LABEL_ID;
    label.setAttribute(PICKER_ROOT_ATTR, '1');
    label.style.cssText =
      'flex:1;min-width:0;font-size:12.5px;font-weight:500;letter-spacing:-0.01em;' +
      'color:rgba(243,244,246,0.90);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;';
    label.textContent = isZap ? txtTapToZap : txtTapToHide;

    var badge = document.createElement('span');
    badge.setAttribute(PICKER_ROOT_ATTR, '1');
    badge.style.cssText =
      'display:none;align-items:center;justify-content:center;min-width:20px;height:20px;' +
      'padding:0 6px;border-radius:999px;font-size:11px;font-weight:600;' +
      'background:rgba(255,255,255,0.14);color:#fff;font-variant-numeric:tabular-nums;';

    var closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.setAttribute(PICKER_ROOT_ATTR, '1');
    closeBtn.setAttribute('aria-label', txtClose);
    closeBtn.style.cssText =
      'width:28px;height:28px;border:0;border-radius:999px;padding:0;' +
      'display:inline-flex;align-items:center;justify-content:center;flex-shrink:0;' +
      'background:rgba(255,255,255,0.10);color:rgba(243,244,246,0.88);cursor:pointer;';
    closeBtn.appendChild(makeSvgIcon('M7 7l10 10M17 7L7 17'));

    header.appendChild(dot);
    header.appendChild(label);
    header.appendChild(badge);
    header.appendChild(closeBtn);

    var row = document.createElement('div');
    row.style.cssText = 'display:flex;gap:8px;align-items:center;';

    function makeActionBtn(iconPath, text, bg, color) {
      var b = document.createElement('button');
      b.type = 'button';
      b.setAttribute(PICKER_ROOT_ATTR, '1');
      b.style.cssText =
        'border:0;border-radius:14px;height:44px;padding:0 6px;min-width:0;' +
        'display:inline-flex;align-items:center;justify-content:center;gap:5px;' +
        'font-size:12px;font-weight:600;letter-spacing:-0.01em;' +
        'color:' + (color || '#F3F4F6') + ';background:' + bg + ';' +
        'flex:1 1 0;cursor:pointer;white-space:nowrap;overflow:hidden;';
      if (iconPath) b.appendChild(makeSvgIcon(iconPath));
      if (text) {
        var span = document.createElement('span');
        span.className = 'srn-btn-text';
        span.textContent = text;
        span.style.cssText = 'overflow:hidden;text-overflow:ellipsis;';
        b.appendChild(span);
      }
      return b;
    }

    var softBtnBg = 'rgba(255,255,255,0.10)';
    var upBtn = makeActionBtn('M6 14l6-6 6 6', txtUp, softBtnBg);
    upBtn.setAttribute('aria-label', txtSelectParent);
    var downBtn = makeActionBtn('M6 10l6 6 6-6', txtDown, softBtnBg);
    downBtn.setAttribute('aria-label', txtSelectChild);
    var previewBtn = makeActionBtn(
      'M2.5 12s3.5-6.5 9.5-6.5S21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z M12 14.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z',
      txtPreview,
      softBtnBg,
    );
    var hideBtn = makeActionBtn(
      isZap ? 'M13 2L4 14h7l-1 8 10-12h-7l0-8z' : 'M5 12h14',
      isZap ? txtZap : txtHide,
      accent,
      '#FFFFFF',
    );

    setBtnEnabled(upBtn, false);
    setBtnEnabled(downBtn, false);
    setBtnEnabled(previewBtn, false);
    setBtnEnabled(hideBtn, false);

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
      setButtonLabel(previewBtn, txtShow);
    });

    closeBtn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      stopElementPicker(false);
    });

    hideBtn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      if (!pickerState) return;
      if (pickerState.mode === 'zap') {
        if (pickerState.current) {
          animateAndRemoveElement(pickerState.current);
          pickerState.current = null;
          updateHighlight();
        }
        return;
      }
      if (!pickerState.selector) return;
      var sel = sanitizeSelector(pickerState.selector);
      if (!sel) return;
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
        var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function')
          ? window.SerenadeContentBridge
          : window.SerenadePageBridge;
        if (__sb && typeof __sb.postMessage === 'function') {
          __sb.postMessage(JSON.stringify({
            type: 'element_rule_add',
            host: host,
            selector: sel,
          }));
        }
      } catch (err) {}
      stopElementPicker(false);
    });

    if (!isZap) {
      row.appendChild(upBtn);
      row.appendChild(downBtn);
      row.appendChild(previewBtn);
    }
    row.appendChild(hideBtn);
    bar.appendChild(header);
    bar.appendChild(row);

    document.documentElement.appendChild(overlay);
    document.documentElement.appendChild(bar);
    if (typeof window.__serenadeAttachPickerSwipe === 'function') {
      window.__serenadeAttachPickerSwipe(bar, {
        onDismiss: function () { stopElementPicker(false); },
        onParent: function () { if (upBtn && !upBtn.disabled) upBtn.click(); },
        onChild: function () { if (downBtn && !downBtn.disabled) downBtn.click(); },
      });
    }
    if (pMode !== 'off') {
      requestAnimationFrame(function () {
        requestAnimationFrame(function () {
          bar.style.opacity = '1';
          bar.style.transform = 'translate3d(0,0,0) scale(1)';
        });
      });
    }

    pickerState = {
      mode: mode,
      labels: normalizedLabels,
      overlay: overlay,
      highlight: highlight,
      bar: bar,
      label: label,
      badge: badge,
      upBtn: isZap ? null : upBtn,
      downBtn: isZap ? null : downBtn,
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

  function startElementPicker(labels) {
    return startPickerWithMode('hide', labels);
  }

  function startElementZapper(labels) {
    return startPickerWithMode('zap', labels);
  }

  setHiddenGlobal('__serenadeApplyUserRules', applyUserRules);
  setHiddenGlobal('__serenadeStartElementPicker', startElementPicker);
  setHiddenGlobal('__serenadeStartElementZapper', startElementZapper);
  setHiddenGlobal('__serenadeStopElementPicker', function () { stopElementPicker(false); });
})();
