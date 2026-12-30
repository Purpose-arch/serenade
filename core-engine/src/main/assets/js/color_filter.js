(function (mode) {
  var STYLE_ID = '__serenade_color_filter';
  var existing = document.getElementById(STYLE_ID);
  if (existing) existing.remove();
  var filters = {
    sepia: 'sepia(0.85) contrast(0.95)',
    warm_night: 'sepia(0.45) brightness(0.88) contrast(0.96)',
    grayscale: 'grayscale(1)',
    high_contrast: 'contrast(1.35)',
  };
  var cssFilter = filters[mode];
  if (!cssFilter) return;
  var style = document.createElement('style');
  style.id = STYLE_ID;
  style.textContent = 'html { filter: ' + cssFilter + ' !important; }';
  (document.head || document.documentElement).appendChild(style);
})(typeof __serenadeColorFilterMode === 'string' ? __serenadeColorFilterMode : '');
