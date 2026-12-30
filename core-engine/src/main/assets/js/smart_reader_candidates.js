(function () {
  /**
   * Smart candidate selector rule modeled on `.ref/einkbro/app/src/main/assets/smart_reader_candidates.js`:
   * preserves semantic `<article>` and `[role="article"]` roots intact rather than splitting them.
   */
  window.__serenadeCollectArticleRoots = function () {
    var articles = Array.prototype.slice.call(document.querySelectorAll('article, [role="article"]'));
    var roots = [];
    for (var i = 0; i < articles.length; i++) {
      var candidate = articles[i];
      var nested = false;
      for (var j = 0; j < articles.length; j++) {
        if (i !== j && articles[j].contains(candidate)) {
          nested = true;
          break;
        }
      }
      if (!nested && (candidate.textContent || '').trim().length >= 80) {
        roots.push(candidate);
      }
    }
    if (roots.length) return roots;
    var main = document.querySelector('main, [role="main"]');
    return main ? [main] : [document.body].filter(Boolean);
  };
})();
