(function () {
  var metaCapable = false;
  var metas = document.querySelectorAll(
    'meta[name="mobile-web-app-capable"], meta[name="apple-mobile-web-app-capable"]'
  );
  for (var i = 0; i < metas.length; i++) {
    var content = (metas[i].getAttribute('content') || '').trim().toLowerCase();
    if (content === 'yes') {
      metaCapable = true;
      break;
    }
  }

  var manifestUrl = null;
  var link = document.querySelector('link[rel~="manifest"][href]');
  if (link) {
    try {
      manifestUrl = new URL(link.getAttribute('href'), document.baseURI).href;
    } catch (_) {}
  }

  var themeMeta = document.querySelector('meta[name="theme-color"]');
  var themeColor = themeMeta ? (themeMeta.getAttribute('content') || '').trim() : null;

  return JSON.stringify({
    metaCapable: metaCapable,
    manifestUrl: manifestUrl,
    themeColor: themeColor,
  });
})();
