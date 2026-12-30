(function () {
  var topUrl = location.href;
  var frameUrl = location.href;
  try {
    var ancestors = location.ancestorOrigins;
    if (ancestors && ancestors.length) {
      topUrl = ancestors[ancestors.length - 1];
      if (!/^https?:/i.test(frameUrl)) frameUrl = ancestors[0];
    }
  } catch (_) {}

  var isSubframe = window !== window.top;
  window.__serenadeFrameContext = {
    isSubframe: isSubframe,
    topUrl: topUrl,
    frameUrl: frameUrl,
    generichide: false,
  };
})();
