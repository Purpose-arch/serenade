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
  var observer = null;
  var evalTimer = null;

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
    // Keep transition active until the glide finishes; only then clean up inline overrides.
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
    // Snapshot computed base padding ONCE while unshifted so CSS transitions never corrupt math.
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
      // Individual CSS `translate` avoids clobbering the site's own `transform` animations.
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
   * Finds genuine `position: fixed` top bars colliding with `0..barH`.
   * Excludes `position: sticky` because sticky elements participate in normal flow and are
   * cleared automatically by `body` paddingTop (no double-shift!).
   */
  function findFixedTopBars(barH, vw, vh) {
    var out = [];
    var seen = new Set();

    function check(el) {
      if (!el || seen.has(el)) return;
      seen.add(el);
      if (el.nodeType !== 1) return;
      var cs = getComputedStyle(el);
      if (!isVisibleElement(el, cs)) return;
      if (cs.position !== 'fixed') return;

      var rect = el.getBoundingClientRect();
      var existingShift = parsePx(el.getAttribute(SHIFT_ATTR));
      var naturalTop = rect.top - existingShift;

      if (rect.width < vw * 0.55) return;
      if (rect.height < 28 || rect.height > 120 || rect.height > vh * 0.25) return;
      if (naturalTop < -4 || naturalTop >= barH - 4) return;
      if (!hasHeaderContent(el)) return;
      if (isInsideShifted(el)) return;

      out.push({ el: el, naturalTop: naturalTop, height: rect.height });
    }

    // 0. Always re-evaluate already-tracked headers so collapse/expand animates them reliably.
    shiftedHeaders.forEach(function (el) {
      if (el && el.isConnected) check(el);
    });

    var sel = document.querySelectorAll('header, nav, [role="banner"], [style*="fixed"]');
    for (var i = 0; i < sel.length; i++) {
      check(sel[i]);
    }

    if (typeof document.elementFromPoint === 'function') {
      var probeYs = [Math.min(10, barH * 0.25), Math.min(26, barH * 0.5)];
      var probeXs = [vw * 0.18, vw * 0.5, vw * 0.82];
      for (var yi = 0; yi < probeYs.length; yi++) {
        for (var xi = 0; xi < probeXs.length; xi++) {
          var node = document.elementFromPoint(probeXs[xi], probeYs[yi]);
          var depth = 0;
          while (node && node !== document.body && node !== document.documentElement && depth < 14) {
            check(node);
            node = node.parentElement;
            depth++;
          }
        }
      }
    }

    return out;
  }

  /**
   * Probes whether normal-flow (non-fixed) text/controls/sticky headers occupy `0..barH`
   * when at the very top of the page. Ignores bare backgrounds and full-bleed hero photos.
   */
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

    var fixedBars = findFixedTopBars(barH, vw, vh);
    var activeSet = new Set();
    var maxShift = 0;

    for (var i = 0; i < fixedBars.length; i++) {
      activeSet.add(fixedBars[i].el);
      var s = Math.max(0, Math.round(barH - fixedBars[i].naturalTop));
      if (s > maxShift) maxShift = s;
    }

    var needsFlowClearance = fixedBars.length > 0 || hasNormalFlowTopCollision(barH, vw);
    var desiredFlowPad = needsFlowClearance ? (maxShift > 0 ? maxShift : Math.round(barH)) : 0;

    if (getScrollY() <= 8 && !lastIsDissolved) {
      applyBodyPad(desiredFlowPad);
    }

    shiftedHeaders.forEach(function (el) {
      if (!activeSet.has(el) || !el.isConnected) {
        finalizeRestoreHeader(el);
      }
    });

    for (var j = 0; j < fixedBars.length; j++) {
      var info = fixedBars[j];
      var perBarShift = lastIsDissolved ? 0 : Math.max(0, Math.round(barH - info.naturalTop));
      var currentShift = parsePx(info.el.getAttribute(SHIFT_ATTR));
      if (currentShift !== perBarShift) {
        applyHeaderShift(info.el, perBarShift, !!animate);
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

  function startObserver() {
    if (observer || !document.documentElement) return;
    observer = new MutationObserver(function () {
      if (getScrollY() <= 8 && !lastIsDissolved && isTopBarEnabled()) {
        scheduleEvaluate(false, 60);
      }
    });
    observer.observe(document.documentElement, { childList: true, subtree: true });
    setTimeout(function () {
      if (observer) {
        observer.disconnect();
        observer = null;
      }
    }, 5000);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', function () {
      evaluateLayout(false);
      startObserver();
    }, { once: true });
  } else {
    evaluateLayout(false);
    startObserver();
  }

  window.addEventListener('load', function () {
    evaluateLayout(false);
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
