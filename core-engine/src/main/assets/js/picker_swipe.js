(function () {
  /**
   * Mobile 1:1 rubber-band swipe helper for element picker & unpicker panels:
   * - live 1:1 drag translation with 0.55 rubber-band resistance upward
   * - swipe down (> 56px or fast flick) dismisses with Settle bezier
   * - horizontal swipe cycles parent/child target with smooth snapback
   * - respects window.__serenadeMotionMode ('full' | 'reduced' | 'off')
   */
  var SETTLE_BEZIER = 'cubic-bezier(0.28, 1.00, 0.42, 1.00)';
  var TOUCH_BEZIER = 'cubic-bezier(0.20, 0.96, 0.30, 1.00)';

  function motionMode() {
    var m = window.__serenadeMotionMode;
    if (m === 'off' || m === 'reduced' || m === 'full') return m;
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      return 'reduced';
    }
    return 'full';
  }

  function rubberBand(overshoot, limit) {
    if (!limit || !overshoot) return 0;
    var pull = 1 - 1 / (Math.abs(overshoot) * 0.55 / limit + 1);
    return limit * pull * (overshoot < 0 ? -1 : 1);
  }

  window.__serenadeBounceBadge = function (el) {
    if (!el || motionMode() !== 'full') return;
    try {
      if (typeof el.animate === 'function') {
        el.animate(
          [
            { transform: 'scale(1)' },
            { transform: 'scale(1.16)' },
            { transform: 'scale(1)' },
          ],
          { duration: 220, easing: TOUCH_BEZIER }
        );
      }
    } catch (_) {}
  };

  window.__serenadeAttachPickerSwipe = function (panelEl, callbacks) {
    if (!panelEl || !callbacks) return function () {};
    var startX = 0;
    var startY = 0;
    var startT = 0;
    var lastY = 0;
    var active = false;
    var axis = null;

    function resetTransform() {
      var mode = motionMode();
      if (mode === 'off') {
        panelEl.style.transition = 'none';
        panelEl.style.transform = '';
        panelEl.style.opacity = '';
        return;
      }
      panelEl.style.transition = 'transform 210ms ' + SETTLE_BEZIER + ', opacity 160ms ease';
      panelEl.style.transform = 'translate3d(0,0,0)';
      panelEl.style.opacity = '1';
    }

    function onStart(e) {
      if (!e.touches || e.touches.length !== 1) return;
      active = true;
      axis = null;
      startX = e.touches[0].clientX;
      startY = e.touches[0].clientY;
      lastY = startY;
      startT = Date.now();
      panelEl.style.transition = 'none';
    }

    function onMove(e) {
      if (!active || !e.touches || !e.touches.length) return;
      var dx = e.touches[0].clientX - startX;
      var dy = e.touches[0].clientY - startY;
      lastY = e.touches[0].clientY;
      if (!axis && (Math.abs(dx) > 8 || Math.abs(dy) > 8)) {
        axis = Math.abs(dx) > Math.abs(dy) * 1.25 ? 'x' : 'y';
      }
      if (motionMode() !== 'full') return;
      if (axis === 'y') {
        var ty = dy < 0 ? rubberBand(dy, 36) : dy;
        panelEl.style.transform = 'translate3d(0,' + ty.toFixed(1) + 'px,0)';
        if (dy > 0) {
          panelEl.style.opacity = String(Math.max(0.45, 1 - dy / 220));
        }
      } else if (axis === 'x') {
        var tx = rubberBand(dx, 28);
        panelEl.style.transform = 'translate3d(' + tx.toFixed(1) + 'px,0,0)';
      }
    }

    function onEnd(e) {
      if (!active || !e.changedTouches || !e.changedTouches.length) return;
      active = false;
      var dx = e.changedTouches[0].clientX - startX;
      var dy = e.changedTouches[0].clientY - startY;
      var dt = Math.max(1, Date.now() - startT);
      var vy = (lastY - startY) / dt;

      if (axis === 'y' && (dy > 56 || vy > 0.55) && Math.abs(dy) > Math.abs(dx) * 1.25) {
        if (typeof callbacks.onDismiss === 'function') {
          var mode = motionMode();
          if (mode === 'full') {
            panelEl.style.transition = 'transform 210ms ' + SETTLE_BEZIER + ', opacity 140ms ease';
            panelEl.style.transform = 'translate3d(0,120%,0)';
            panelEl.style.opacity = '0';
            setTimeout(callbacks.onDismiss, 160);
          } else {
            callbacks.onDismiss();
          }
          return;
        }
      } else if (axis === 'x' && Math.abs(dx) > 56 && Math.abs(dx) > Math.abs(dy) * 1.25) {
        if (dx < 0 && typeof callbacks.onParent === 'function') callbacks.onParent();
        if (dx > 0 && typeof callbacks.onChild === 'function') callbacks.onChild();
      }
      resetTransform();
    }

    panelEl.addEventListener('touchstart', onStart, { passive: true });
    panelEl.addEventListener('touchmove', onMove, { passive: true });
    panelEl.addEventListener('touchend', onEnd, { passive: true });
    panelEl.addEventListener('touchcancel', resetTransform, { passive: true });
    return function () {
      panelEl.removeEventListener('touchstart', onStart);
      panelEl.removeEventListener('touchmove', onMove);
      panelEl.removeEventListener('touchend', onEnd);
      panelEl.removeEventListener('touchcancel', resetTransform);
    };
  };
})();
