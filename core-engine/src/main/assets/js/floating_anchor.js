(function () {
  'use strict';
  /**
   * Smart floating-ui style tooltip/anchor positioning helper for JS overlays:
   * - automatic vertical flip when near top/bottom viewport edge
   * - horizontal clamping within safe-area insets
   * - respects AnimationPreset ('full' | 'reduced' | 'off')
   */
  var MORPH_BEZIER = 'cubic-bezier(0.22, 1.06, 0.36, 1.00)';

  function getSafeMargin() {
    return 12;
  }

  function positionNearAnchor(floatingEl, anchorRect, opts) {
    if (!floatingEl || !anchorRect) return;
    var options = opts || {};
    var gap = typeof options.gap === 'number' ? options.gap : 8;
    var margin = getSafeMargin();
    var vw = window.innerWidth || document.documentElement.clientWidth || 360;
    var vh = window.innerHeight || document.documentElement.clientHeight || 640;

    var fw = floatingEl.offsetWidth || 180;
    var fh = floatingEl.offsetHeight || 44;

    // Prefer below anchor; flip above if overflowing bottom viewport
    var topBelow = anchorRect.bottom + gap;
    var topAbove = anchorRect.top - fh - gap;
    var flipped = topBelow + fh > vh - margin && topAbove >= margin;
    var top = flipped ? topAbove : Math.min(topBelow, vh - fh - margin);
    top = Math.max(margin, top);

    // Center horizontally over anchor and clamp inside viewport
    var idealLeft = anchorRect.left + (anchorRect.width - fw) / 2;
    var left = Math.max(margin, Math.min(idealLeft, vw - fw - margin));

    var mode = window.__serenadeMotionMode ||
      (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'reduced' : 'full');

    if (mode === 'full') {
      floatingEl.style.transition = 'top 190ms ' + MORPH_BEZIER + ', left 190ms ' + MORPH_BEZIER + ', opacity 140ms ease';
    } else if (mode === 'reduced') {
      floatingEl.style.transition = 'opacity 120ms ease';
    } else {
      floatingEl.style.transition = 'none';
    }
    floatingEl.style.position = 'fixed';
    floatingEl.style.top = top.toFixed(1) + 'px';
    floatingEl.style.left = left.toFixed(1) + 'px';
    floatingEl.dataset.flipped = flipped ? '1' : '0';
  }

  try {
    Object.defineProperty(window, '__serenadePositionFloating', {
      value: positionNearAnchor,
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {
    window.__serenadePositionFloating = positionNearAnchor;
  }
})();
