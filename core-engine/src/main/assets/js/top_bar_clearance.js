// Top-bar clearance is handled natively by Compose WebView layout insets in BrowserScreen.kt.
// This stub remains solely so legacy callers invoking window.__serenadeApplyTopBarClearance
// are safe no-ops without mutating page DOM, CSS transforms, or document.body padding.
(function () {
  if (window.__serenadeTopClearanceInstalled) return;
  window.__serenadeTopClearanceInstalled = true;

  window.__serenadeApplyTopBarClearance = function (barHeightPx, isDissolved) {
    window.__serenadeTopBarHeight = 0;
    try {
      var body = document.body;
      if (body && body.hasAttribute('data-serenade-body-pad')) {
        body.style.paddingTop = '';
        body.removeAttribute('data-serenade-body-pad');
      }
      var shifted = document.querySelectorAll('[data-serenade-top-shift]');
      for (var i = 0; i < shifted.length; i++) {
        shifted[i].style.translate = '';
        shifted[i].style.transform = '';
        shifted[i].removeAttribute('data-serenade-top-shift');
      }
    } catch (_) {}
  };
})();
