(function () {
  window.__serenadeGetImageMeta = function (src) {
    var target = String(src || '');
    var imgs = document.querySelectorAll('img');
    for (var i = 0; i < imgs.length; i++) {
      var img = imgs[i];
      if (img.currentSrc === target || img.src === target || img.getAttribute('src') === target) {
        return JSON.stringify({
          alt: img.getAttribute('alt') || '',
          title: img.getAttribute('title') || '',
          width: img.naturalWidth || 0,
          height: img.naturalHeight || 0,
        });
      }
    }
    return JSON.stringify({ alt: '', title: '', width: 0, height: 0 });
  };
})();
