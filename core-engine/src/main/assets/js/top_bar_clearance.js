(function () {
  if (window.__serenadeTopClearanceInstalled) return;
  window.__serenadeTopClearanceInstalled = true;

  var DEFAULT_BAR_H = 56;
  var SHIFT_ATTR = 'data-serenade-top-shift';
  var BODY_PAD_ATTR = 'data-serenade-body-pad';
  var TRANSITION_MS = 220;

  var supportsIndividualTranslate =
    typeof CSS !== 'undefined' && typeof CSS.supports === 'function' && CSS.supports('translate', '0px 1px');

  var origHeaderMeta = new WeakMap();
  var restoreTimers = new WeakMap();
  var shiftedHeaders = new Set();

  var bodyOrigPadTop = null;
  var bodyBasePadTopPx = null;
  var appliedBodyPadPx = 0;

  var lastIsDissolved = false;
  var lastUrl = location.href;
  var initialObserver = null;
  var portalObserver = null;
  var evalTimer = null;

  var POPUP_SELECTOR =
    '[role="menu"], [role="listbox"], [role="dialog"], [aria-modal="true"], ' +
    '[data-radix-popper-content-wrapper], [data-floating-ui-portal], ' +
    '.dropdown-menu, .popover';

  function getBarHeight() {
    var h = Number(window.__serenadeTopBarHeight);
    return (isFinite(h) && h >= 0 && h <= 160) ? h : DEFAULT_BAR_H;
  }

  function isTopBarEnabled() {
    return window.__serenadeBarEdge !== 'bottom';
  }

  function getScrollY() {
    return window.scrollY || window.pageYOffset || document.documentElement.scrollTop || 0;
  }

  function parsePx(val) {
    var n = parseFloat(val);
    return isFinite(n) ? n : 0;
  }

  function cancelRestoreTimer(el) {
    if (!el || !restoreTimers.has(el)) return;
    clearTimeout(restoreTimers.get(el));
    restoreTimers.delete(el);
  }

  function finalizeRestoreHeader(el) {
    cancelRestoreTimer(el);
    if (!el || !origHeaderMeta.has(el)) return;
    var meta = origHeaderMeta.get(el);
    if (supportsIndividualTranslate) {
      el.style.translate = meta.translate;
    } else {
      el.style.transform = meta.transform;
    }
    el.style.transition = meta.transition;
    el.removeAttribute(SHIFT_ATTR);
    origHeaderMeta.delete(el);
    shiftedHeaders.delete(el);
  }

  function animateRestoreHeader(el, animate) {
    if (!el || !origHeaderMeta.has(el)) return;
    cancelRestoreTimer(el);
    if (!animate) {
      finalizeRestoreHeader(el);
      return;
    }
    var meta = origHeaderMeta.get(el);
    var prop = supportsIndividualTranslate ? 'translate' : 'transform';
    var extra = prop + ' ' + TRANSITION_MS + 'ms cubic-bezier(0.22, 1, 0.36, 1)';
    el.style.transition = meta.transition ? meta.transition + ', ' + extra : extra;
    if (supportsIndividualTranslate) {
      el.style.translate = meta.translate || '0px 0px';
    } else {
      el.style.transform = meta.transform || 'none';
    }
    el.setAttribute(SHIFT_ATTR, '0');
    var tid = setTimeout(function () {
      restoreTimers.delete(el);
      finalizeRestoreHeader(el);
    }, TRANSITION_MS + 30);
    restoreTimers.set(el, tid);
  }

  function restoreAllHeaders(animate) {
    var list = Array.from(shiftedHeaders);
    for (var i = 0; i < list.length; i++) {
      animateRestoreHeader(list[i], !!animate);
    }
  }

  function restoreBodyPad() {
    if (appliedBodyPadPx === 0 || !document.body) return;
    document.body.style.paddingTop = bodyOrigPadTop !== null ? bodyOrigPadTop : '';
    document.body.removeAttribute(BODY_PAD_ATTR);
    bodyOrigPadTop = null;
    bodyBasePadTopPx = null;
    appliedBodyPadPx = 0;
  }

  function restoreAll(animate) {
    restoreAllHeaders(animate);
    restoreBodyPad();
  }

  function applyBodyPad(padPx) {
    var body = document.body;
    if (!body) return;
    if (padPx <= 0) {
      restoreBodyPad();
      return;
    }
    if (appliedBodyPadPx === padPx) return;
    if (bodyOrigPadTop === null) {
      bodyOrigPadTop = body.style.paddingTop || '';
    }
    if (bodyBasePadTopPx === null) {
      var raw = parsePx(getComputedStyle(body).paddingTop);
      bodyBasePadTopPx = raw > 0 ? raw : 0;
    }
    body.style.paddingTop = Math.round(bodyBasePadTopPx + padPx) + 'px';
    body.setAttribute(BODY_PAD_ATTR, String(padPx));
    appliedBodyPadPx = padPx;
  }

  function applyHeaderShift(el, shiftPx, animate) {
    if (shiftPx <= 0) {
      animateRestoreHeader(el, animate);
      return;
    }
    cancelRestoreTimer(el);
    if (!origHeaderMeta.has(el)) {
      origHeaderMeta.set(el, {
        translate: el.style.translate || '',
        transform: el.style.transform || '',
        transition: el.style.transition || '',
      });
    }
    var meta = origHeaderMeta.get(el);
    var prop = supportsIndividualTranslate ? 'translate' : 'transform';
    if (animate) {
      var extra = prop + ' ' + TRANSITION_MS + 'ms cubic-bezier(0.22, 1, 0.36, 1)';
      el.style.transition = meta.transition ? meta.transition + ', ' + extra : extra;
    } else {
      el.style.transition = meta.transition;
    }
    if (supportsIndividualTranslate) {
      el.style.translate = '0px ' + shiftPx + 'px';
    } else {
      var base = meta.transform && meta.transform !== 'none' ? meta.transform + ' ' : '';
      el.style.transform = base + 'translateY(' + shiftPx + 'px)';
    }
    el.setAttribute(SHIFT_ATTR, String(shiftPx));
    shiftedHeaders.add(el);
  }

  function isVisibleElement(el, cs) {
    if (!el || el.nodeType !== 1) return false;
    var tag = (el.tagName || '').toUpperCase();
    if (tag === 'HTML' || tag === 'BODY' || tag === 'HEAD' || tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT') {
      return false;
    }
    if (!cs) cs = getComputedStyle(el);
    if (cs.display === 'none' || cs.visibility === 'hidden' || cs.pointerEvents === 'none') {
      return false;
    }
    if (parseFloat(cs.opacity || '1') < 0.05) return false;
    return true;
  }

  function hasInteractiveOrTextContent(el) {
    if (!el || el.nodeType !== 1) return false;
    var tag = (el.tagName || '').toUpperCase();
    if (tag === 'A' || tag === 'BUTTON' || tag === 'INPUT' || tag === 'SELECT' || tag === 'SVG') {
      return true;
    }
    if (el.closest && el.closest('svg, a, button, input, select, [role="button"], [role="link"]')) {
      return true;
    }
    for (var i = 0; i < el.childNodes.length; i++) {
      var cn = el.childNodes[i];
      if (cn.nodeType === 3 && cn.nodeValue && cn.nodeValue.trim().length > 0) return true;
    }
    return false;
  }

  function hasHeaderContent(el) {
    if ((el.textContent || '').trim().length > 0) return true;
    return !!el.querySelector('a, button, input, svg, img, [role="button"], [role="link"]');
  }

  function isInsideShifted(el) {
    var p = el.parentElement;
    while (p && p !== document.body) {
      if (shiftedHeaders.has(p)) return true;
      p = p.parentElement;
    }
    return false;
  }

  /**
   * Finds colliding top elements in three distinct buckets:
   * - `bar`: full-width fixed headers (shift element + add matching body paddingTop).
   * - `floating`: fixed floating buttons/controls near top (shift ONLY the element, zero body padding!).
   * - `popup`: dropdowns/popovers/menus/dialogs touching the top bar (shift ONLY the popup, zero body padding!).
   */
  function findCollidingTopElements(barH, vw, vh) {
    var out = [];
    var seen = new Set();

    function check(el, isPopupHint) {
      if (!el || seen.has(el)) return;
      seen.add(el);
      if (el.nodeType !== 1) return;
      var cs = getComputedStyle(el);
      if (!isVisibleElement(el, cs)) return;

      var pos = cs.position;
      var isFixed = pos === 'fixed';
      var isAbsolutePopup = isPopupHint && (pos === 'absolute' || pos === 'fixed');
      if (!isFixed && !isAbsolutePopup) return;
      if (isInsideShifted(el)) return;

      var rect = el.getBoundingClientRect();
      var existingShift = parsePx(el.getAttribute(SHIFT_ATTR));
      var naturalTop = rect.top - existingShift;

      if (naturalTop < -4 || naturalTop >= barH - 4) return;
      if (rect.width < 24 || rect.height < 24) return;

      // Full-screen backdrops should not be shifted as a whole (any inner dialog/sheet is checked itself).
      var isFullBackdrop = rect.width >= vw * 0.96 && rect.height >= vh * 0.92;
      if (isFullBackdrop) return;

      var matchesPopup = !!isPopupHint || (el.matches && el.matches(POPUP_SELECTOR));

      if (matchesPopup) {
        if (rect.height < 40 || !hasHeaderContent(el)) return;
        out.push({ el: el, naturalTop: naturalTop, height: rect.height, kind: 'popup' });
        return;
      }

      if (!isFixed) return;

      // Full-width fixed top bar (needs body paddingTop so shifted bar doesn't cover <main>).
      if (rect.width >= vw * 0.55 && rect.height >= 28 && rect.height <= 120 && rect.height <= vh * 0.25) {
        if (!hasHeaderContent(el)) return;
        out.push({ el: el, naturalTop: naturalTop, height: rect.height, kind: 'bar' });
        return;
      }

      // Floating fixed button/control anchored near top (e.g. menu, close, back, search pill).
      if (rect.width < vw * 0.55 && rect.height >= 24 && rect.height <= 88) {
        if (!hasInteractiveOrTextContent(el) && !hasHeaderContent(el)) return;
        out.push({ el: el, naturalTop: naturalTop, height: rect.height, kind: 'floating' });
      }
    }

    // 0. Always re-evaluate already-tracked elements so collapse/expand restores them reliably.
    shiftedHeaders.forEach(function (el) {
      if (el && el.isConnected) {
        var popupHint = el.matches && el.matches(POPUP_SELECTOR);
        check(el, popupHint);
      }
    });

    // 1. Semantic headers, inline-fixed elements, and buttons.
    var sel = document.querySelectorAll('header, nav, [role="banner"], [style*="fixed"], button, a[role="button"]');
    for (var i = 0; i < sel.length; i++) {
      check(sel[i], false);
    }

    // 2. Popovers, dropdowns, dialogs, sheets, and portals.
    var popups = document.querySelectorAll(POPUP_SELECTOR);
    for (var p = 0; p < popups.length; p++) {
      check(popups[p], true);
    }

    // 3. O(1) elementFromPoint probes across top band catch CSS-class fixed buttons/bars/dropdowns.
    if (typeof document.elementFromPoint === 'function') {
      var probeYs = [Math.min(10, barH * 0.25), Math.min(28, barH * 0.52)];
      var probeXs = [vw * 0.08, vw * 0.22, vw * 0.5, vw * 0.78, vw * 0.92];
      for (var yi = 0; yi < probeYs.length; yi++) {
        for (var xi = 0; xi < probeXs.length; xi++) {
          var node = document.elementFromPoint(probeXs[xi], probeYs[yi]);
          var depth = 0;
          while (node && node !== document.body && node !== document.documentElement && depth < 14) {
            var isPop = node.matches && node.matches(POPUP_SELECTOR);
            check(node, isPop);
            node = node.parentElement;
            depth++;
          }
        }
      }
    }

    return out;
  }

  function hasNormalFlowTopCollision(barH, vw) {
    if (getScrollY() > 8) return false;
    if (typeof document.elementFromPoint !== 'function') return false;

    var effectiveBarBottom = Math.min(barH, 56);
    var probeYs = [
      Math.round(effectiveBarBottom * 0.28) + appliedBodyPadPx,
      Math.round(effectiveBarBottom * 0.65) + appliedBodyPadPx,
    ];
    var probeXs = [vw * 0.15, vw * 0.5, vw * 0.85];

    for (var yi = 0; yi < probeYs.length; yi++) {
      for (var xi = 0; xi < probeXs.length; xi++) {
        var el = document.elementFromPoint(probeXs[xi], probeYs[yi]);
        if (!el || el === document.body || el === document.documentElement) continue;
        var cs = getComputedStyle(el);
        if (!isVisibleElement(el, cs)) continue;
        if (cs.position === 'fixed') continue;
        if (el.closest && el.closest(POPUP_SELECTOR)) continue;
        if (hasInteractiveOrTextContent(el)) {
          return true;
        }
        var cur = el;
        var d = 0;
        while (cur && cur !== document.body && d < 6) {
          var ccs = getComputedStyle(cur);
          var tag = (cur.tagName || '').toUpperCase();
          if ((ccs.position === 'sticky' || tag === 'HEADER' || tag === 'NAV') && hasHeaderContent(cur)) {
            var r = cur.getBoundingClientRect();
            var natTop = r.top - appliedBodyPadPx;
            if (natTop >= -4 && natTop < barH - 4 && r.height >= 24 && r.height <= 120) {
              return true;
            }
          }
          cur = cur.parentElement;
          d++;
        }
      }
    }
    return false;
  }

  function isFullViewportAppShell(vw, vh) {
    try {
      var docEl = document.documentElement;
      var body = document.body;
      var docOverflow = docEl ? getComputedStyle(docEl).overflowY : '';
      var bodyOverflow = body ? getComputedStyle(body).overflowY : '';
      if (
        docOverflow === 'hidden' || docOverflow === 'clip' ||
        bodyOverflow === 'hidden' || bodyOverflow === 'clip'
      ) {
        return true;
      }

      // If a full-width fixed bottom bar/composer is pinned to the bottom edge,
      // adding body.paddingTop pushes flow children down into/behind it.
      if (typeof document.elementFromPoint === 'function') {
        var bY = Math.max(0, vh - 12);
        var bXs = [vw * 0.25, vw * 0.5, vw * 0.75];
        for (var i = 0; i < bXs.length; i++) {
          var node = document.elementFromPoint(bXs[i], bY);
          var depth = 0;
          while (node && node !== body && node !== docEl && depth < 10) {
            var ncs = getComputedStyle(node);
            if (ncs.position === 'fixed') {
              var nr = node.getBoundingClientRect();
              if (nr.width >= vw * 0.5 && nr.height >= 36 && nr.height <= vh * 0.35 && nr.bottom >= vh - 8) {
                return true;
              }
            }
            node = node.parentElement;
            depth++;
          }
        }
      }
    } catch (_) {}
    return false;
  }

  function evaluateLayout(animate) {
    if (!document.body || !document.documentElement) return;
    if (!isTopBarEnabled()) {
      restoreAll(false);
      return;
    }

    var barH = getBarHeight();
    if (barH <= 0) {
      restoreAll(false);
      return;
    }

    var vw = window.innerWidth || document.documentElement.clientWidth || 0;
    var vh = window.innerHeight || document.documentElement.clientHeight || 0;
    if (vw <= 0 || vh <= 0) return;

    var items = findCollidingTopElements(barH, vw, vh);
    var activeSet = new Set();
    var hasFixedBar = false;
    var maxBarShift = 0;

    for (var i = 0; i < items.length; i++) {
      var item = items[i];
      activeSet.add(item.el);
      if (item.kind === 'bar') {
        hasFixedBar = true;
        var s = Math.max(0, Math.round(barH - item.naturalTop));
        if (s > maxBarShift) maxBarShift = s;
      }
    }

    // Never push document.body down on full-viewport app shells (overflow-locked SPAs or
    // fixed bottom composers): doing so shifts bottom-anchored controls/arrows behind the
    // composer and leaves an unclipped gap above fixed/sticky headers.
    var isAppShell = isFullViewportAppShell(vw, vh);
    var needsFlowClearance = !isAppShell && (hasFixedBar || hasNormalFlowTopCollision(barH, vw));
    var desiredFlowPad = needsFlowClearance ? (maxBarShift > 0 ? maxBarShift : Math.round(barH)) : 0;

    if (isAppShell) {
      restoreBodyPad();
    } else if (getScrollY() <= 8 && !lastIsDissolved) {
      applyBodyPad(desiredFlowPad);
    }

    shiftedHeaders.forEach(function (el) {
      if (!activeSet.has(el) || !el.isConnected) {
        finalizeRestoreHeader(el);
      }
    });

    // Re-measure each element's live position *after* any body.paddingTop change so
    // `position: fixed; top: auto` / `sticky` elements are never double-shifted (56 + 56 = 112px).
    for (var j = 0; j < items.length; j++) {
      var info = items[j];
      var liveRect = info.el.getBoundingClientRect();
      var currentShift = parsePx(info.el.getAttribute(SHIFT_ATTR));
      var liveNaturalTop = liveRect.top - currentShift;
      var perShift = lastIsDissolved ? 0 : Math.max(0, Math.round(barH - liveNaturalTop));
      if (currentShift !== perShift) {
        applyHeaderShift(info.el, perShift, !!animate);
      }
    }
  }

  function scheduleEvaluate(animate, delayMs) {
    if (evalTimer) clearTimeout(evalTimer);
    evalTimer = setTimeout(function () {
      evalTimer = null;
      requestAnimationFrame(function () {
        evaluateLayout(animate);
      });
    }, delayMs || 0);
  }

  function onPossibleRouteChange() {
    if (location.href === lastUrl) return;
    lastUrl = location.href;
    restoreAll(false);
    scheduleEvaluate(false, 80);
  }

  window.__serenadeApplyTopBarClearance = function (barHeightPx, isDissolved) {
    if (typeof barHeightPx === 'number' && isFinite(barHeightPx)) {
      window.__serenadeTopBarHeight = barHeightPx;
    }
    if (typeof isDissolved === 'boolean') {
      lastIsDissolved = isDissolved;
    }
    evaluateLayout(true);
  };

  function startObservers() {
    if (!document.documentElement) return;
    if (!initialObserver) {
      initialObserver = new MutationObserver(function () {
        if (getScrollY() <= 8 && !lastIsDissolved && isTopBarEnabled()) {
          scheduleEvaluate(false, 60);
        }
      });
      initialObserver.observe(document.documentElement, { childList: true, subtree: true });
      setTimeout(function () {
        if (initialObserver) {
          initialObserver.disconnect();
          initialObserver = null;
        }
      }, 5000);
    }

    // Lightweight persistent observer watching direct body portals (dropdowns/sheets/dialogs)
    // so newly opened overlays near the top are saved immediately even after initial load.
    if (!portalObserver && document.body) {
      portalObserver = new MutationObserver(function () {
        if (!lastIsDissolved && isTopBarEnabled()) {
          scheduleEvaluate(false, 24);
        }
      });
      portalObserver.observe(document.body, { childList: true });
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', function () {
      evaluateLayout(false);
      startObservers();
    }, { once: true });
  } else {
    evaluateLayout(false);
    startObservers();
  }

  window.addEventListener('load', function () {
    evaluateLayout(false);
    startObservers();
  }, { once: true });

  window.addEventListener('resize', function () {
    scheduleEvaluate(false, 60);
  }, { passive: true });

  window.addEventListener('popstate', onPossibleRouteChange);
  var origPush = history.pushState;
  if (typeof origPush === 'function') {
    history.pushState = function () {
      var res = origPush.apply(this, arguments);
      onPossibleRouteChange();
      return res;
    };
  }
  var origReplace = history.replaceState;
  if (typeof origReplace === 'function') {
    history.replaceState = function () {
      var res = origReplace.apply(this, arguments);
      onPossibleRouteChange();
      return res;
    };
  }
})();
