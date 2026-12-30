(function () {
  var STYLE_ID = '__serenade_text_wrap_reflow';
  window.__serenadeSetTextReflow = function (enabled, fontSizePx) {
    var old = document.getElementById(STYLE_ID);
    if (old) old.remove();
    if (!enabled) return;
    var style = document.createElement('style');
    style.id = STYLE_ID;
    var sizeRule = fontSizePx && Number(fontSizePx) >= 12
      ? 'font-size:' + Number(fontSizePx) + 'px!important;'
      : '';
    style.textContent =
      'html,body{overflow-x:hidden!important;max-width:100vw!important;}' +
      'p,li,blockquote,dd,article{' + sizeRule + 'overflow-wrap:anywhere!important;word-break:break-word!important;max-width:100%!important;}';
    (document.head || document.documentElement).appendChild(style);
  };
})();
