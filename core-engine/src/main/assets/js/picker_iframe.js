(function () {
  /**
   * Resolves element coordinates across same-origin iframes for accurate picker highlighting.
   */
  window.__serenadePickerResolveInFrames = function (x, y) {
    var el = document.elementFromPoint(x, y);
    var offsetX = 0;
    var offsetY = 0;
    var host = location.hostname || '';
    var depth = 0;
    while (el && el.tagName === 'IFRAME' && depth < 4) {
      depth++;
      try {
        var rect = el.getBoundingClientRect();
        var innerDoc = el.contentDocument;
        if (!innerDoc) break;
        var next = innerDoc.elementFromPoint(x - rect.left - offsetX, y - rect.top - offsetY);
        if (!next) break;
        offsetX += rect.left;
        offsetY += rect.top;
        host = (el.contentWindow && el.contentWindow.location && el.contentWindow.location.hostname) || host;
        el = next;
      } catch (_) {
        break;
      }
    }
    return { element: el, offsetX: offsetX, offsetY: offsetY, host: host };
  };
})();
