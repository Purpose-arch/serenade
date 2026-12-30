(function () {
  try {
    var head = document.head || document.documentElement;
    if (!head) return;
    var seen = Object.create(null);
    var count = 0;
    var links = document.querySelectorAll('a[href^="http"]');
    for (var i = 0; i < links.length && count < 20; i++) {
      try {
        var origin = new URL(links[i].href).origin;
        if (!seen[origin] && origin !== location.origin) {
          seen[origin] = true;
          count++;
          var link = document.createElement('link');
          link.rel = 'dns-prefetch';
          link.href = origin;
          head.appendChild(link);
        }
      } catch (_) {}
    }
  } catch (_) {}
})();
