(function () {
  var STYLE_ID = '__serenade_vt_style';
  var ATTR_SOLO = 'data-vt-solo';
  var ATTR_TARGET = 'data-vt-target';
  var ATTR_ANCESTOR = 'data-vt-ancestor';

  var savedAncestors = [];
  var activeVideo = null;

  function collectVideos(root, out, depth) {
    if (!root || depth > 5) return;
    var nodes = [];
    try { nodes = root.querySelectorAll('video'); } catch (e) {}
    for (var i = 0; i < nodes.length; i++) out.push(nodes[i]);
    var all = [];
    try { all = root.querySelectorAll('*'); } catch (e) {}
    for (var j = 0; j < all.length; j++) {
      if (all[j] && all[j].shadowRoot) collectVideos(all[j].shadowRoot, out, depth + 1);
    }
  }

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
    var videos = [];
    collectVideos(document, videos, 0);
    var best = null;
    var bestArea = -1;
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      var r = v.getBoundingClientRect();
      var area = Math.max(0, r.width) * Math.max(0, r.height);
      if (!v.paused && !v.ended) area += 1000000;
      if (v.srcObject) area += 200000;
      if (area > bestArea) { bestArea = area; best = v; }
    }
    if (!best) return false;

    activeVideo = best;
    best.setAttribute(ATTR_TARGET, '1');
    document.documentElement.setAttribute(ATTR_SOLO, '1');

    var cur = best.parentElement || (best.getRootNode && best.getRootNode().host);
    while (cur && cur.nodeType === 1) {
      savedAncestors.push({ el: cur, hadAttr: cur.hasAttribute(ATTR_ANCESTOR) });
      cur.setAttribute(ATTR_ANCESTOR, '1');
      if (cur === document.documentElement) break;
      cur = cur.parentElement || (cur.getRootNode && cur.getRootNode().host);
    }

    var objectFit = (mode === 'fill' || mode === 'cover') ? 'cover' : 'contain';
    var ratioCss = '';
    if (mode === 'r169') ratioCss = 'aspect-ratio:16/9!important;';
    else if (mode === 'r43') ratioCss = 'aspect-ratio:4/3!important;';

    var style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent =
      'html[' + ATTR_SOLO + '],html[' + ATTR_SOLO + '] body{overflow:hidden!important;background:#000!important;margin:0!important;padding:0!important;border:0!important;width:100%!important;height:100%!important;}' +
      '[' + ATTR_ANCESTOR + ']{transform:none!important;translate:none!important;scale:none!important;rotate:none!important;filter:none!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important;contain:none!important;container-type:normal!important;overflow:visible!important;clip-path:none!important;clip:auto!important;z-index:2147483646!important;}' +
      'video[' + ATTR_TARGET + ']{position:fixed!important;inset:0!important;top:0!important;left:0!important;right:0!important;bottom:0!important;width:100%!important;height:100%!important;max-width:none!important;max-height:none!important;margin:auto!important;padding:0!important;border:0!important;border-radius:0!important;box-sizing:border-box!important;background:#000!important;object-fit:' + objectFit + '!important;object-position:center center!important;transform:none!important;translate:none!important;scale:none!important;rotate:none!important;clip-path:none!important;clip:auto!important;' + ratioCss + 'z-index:2147483647!important;}';
    (document.head || document.documentElement).appendChild(style);
    return true;
  }

  window.__serenadeVideoTakeover = applyTakeover;
  window.__serenadeClearVideoTakeover = clearTakeover;
})();
