(function () {
  /**
   * Mobile swipe helper for element picker panel:
   * - swipe down (> 56px) peeks underneath / dismisses picker
   * - horizontal swipe cycles parent/child target
   */
  window.__serenadeAttachPickerSwipe = function (panelEl, callbacks) {
    if (!panelEl || !callbacks) return function () {};
    var startX = 0;
    var startY = 0;
    var active = false;

    function onStart(e) {
      if (!e.touches || e.touches.length !== 1) return;
      active = true;
      startX = e.touches[0].clientX;
      startY = e.touches[0].clientY;
    }

    function onEnd(e) {
      if (!active || !e.changedTouches || !e.changedTouches.length) return;
      active = false;
      var dx = e.changedTouches[0].clientX - startX;
      var dy = e.changedTouches[0].clientY - startY;
      if (Math.abs(dy) > 56 && Math.abs(dy) > Math.abs(dx) * 1.4) {
        if (dy > 0 && typeof callbacks.onDismiss === 'function') callbacks.onDismiss();
      } else if (Math.abs(dx) > 56 && Math.abs(dx) > Math.abs(dy) * 1.4) {
        if (dx < 0 && typeof callbacks.onParent === 'function') callbacks.onParent();
        if (dx > 0 && typeof callbacks.onChild === 'function') callbacks.onChild();
      }
    }

    panelEl.addEventListener('touchstart', onStart, { passive: true });
    panelEl.addEventListener('touchend', onEnd, { passive: true });
    return function () {
      panelEl.removeEventListener('touchstart', onStart);
      panelEl.removeEventListener('touchend', onEnd);
    };
  };
})();
