(function () {
  window.__serenadeInspectDomSummary = function (maxNodes) {
    var limit = Math.min(Number(maxNodes) || 120, 400);
    var out = [];
    function walk(el, depth) {
      if (!el || el.nodeType !== 1 || out.length >= limit || depth > 6) return;
      var id = el.id ? '#' + el.id : '';
      var cls = (typeof el.className === 'string' && el.className.trim())
        ? '.' + el.className.trim().split(/\s+/).slice(0, 3).join('.')
        : '';
      out.push({
        depth: depth,
        tag: el.tagName.toLowerCase(),
        sel: el.tagName.toLowerCase() + id + cls,
        children: el.children ? el.children.length : 0,
      });
      var ch = el.children || [];
      for (var i = 0; i < ch.length && out.length < limit; i++) {
        walk(ch[i], depth + 1);
      }
    }
    walk(document.documentElement, 0);
    return JSON.stringify(out);
  };
})();
