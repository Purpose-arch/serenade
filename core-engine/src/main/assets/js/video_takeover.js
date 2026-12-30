(function () {
  var STYLE_ID = '__serenade_vt_style';
  var ATTR_SOLO = 'data-vt-solo';
  var ATTR_TARGET = 'data-vt-target';
  var ATTR_ANCESTOR = 'data-vt-ancestor';

  var savedAncestors = [];
  var activeVideo = null;

  function clearTakeover() {
    var existing = document.getElementById(STYLE_ID);
    if (existing) existing.remove();
    document.documentElement.removeAttribute(ATTR_SOLO);
    if (activeVideo) {
      activeVideo.removeAttribute(ATTR_TARGET);
      activeVideo = null;
    }
    for (var i = 0; i < savedAncestors.length; i++) {
      var a = savedAncestors[i];
      if (!a || !a.el) continue;
      if (!a.hadAttr) a.el.removeAttribute(ATTR_ANCESTOR);
    }
    savedAncestors = [];
  }

  function applyTakeover(mode) {
    clearTakeover();
    var videos = document.querySelectorAll('video');
    var best = null;
    var bestArea = -1;
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      var r = v.getBoundingClientRect();
      var area = Math.max(0, r.width) * Math.max(0, r.height);
      if (!v.paused && !v.ended) area += 1000000;
      if (area > bestArea) { bestArea = area; best = v; }
    }
    if (!best) return false;

    activeVideo = best;
    best.setAttribute(ATTR_TARGET, '1');
    document.documentElement.setAttribute(ATTR_SOLO, '1');

    var cur = best.parentElement;
    while (cur && cur.nodeType === 1) {
      savedAncestors.push({ el: cur, hadAttr: cur.hasAttribute(ATTR_ANCESTOR) });
      cur.setAttribute(ATTR_ANCESTOR, '1');
      if (cur === document.documentElement) break;
      cur = cur.parentElement;
    }

    var objectFit = (mode === 'fill' || mode === 'cover') ? 'cover' : 'contain';
    var ratioCss = '';
    if (mode === 'r169') ratioCss = 'aspect-ratio:16/9!important;';
    else if (mode === 'r43') ratioCss = 'aspect-ratio:4/3!important;';

    var style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent =
      'html[' + ATTR_SOLO + '],html[' + ATTR_SOLO + '] body{overflow:hidden!important;background:#000!important;}' +
      '[' + ATTR_ANCESTOR + ']{transform:none!important;translate:none!important;scale:none!important;rotate:none!important;filter:none!important;contain:none!important;overflow:visible!important;z-index:2147483646!important;}' +
      'video[' + ATTR_TARGET + ']{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;margin:auto!important;background:#000!important;object-fit:' + objectFit + '!important;' + ratioCss + 'z-index:2147483647!important;}';
    (document.head || document.documentElement).appendChild(style);
    return true;
  }

  window.__serenadeVideoTakeover = applyTakeover;
  window.__serenadeClearVideoTakeover = clearTakeover;
})();
