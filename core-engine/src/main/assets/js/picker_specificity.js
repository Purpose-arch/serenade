(function () {
  /**
   * Selector specificity builder modeled on `uBlock/platform/mv3/extension/js/scripting/picker.js`.
   * Produces deduplicated candidate selectors sorted from most specific to broadest,
   * each accompanied by its live match count.
   */
  function cssEscape(value) {
    if (typeof CSS !== 'undefined' && typeof CSS.escape === 'function') {
      return CSS.escape(value);
    }
    return String(value).replace(/([^\w-])/g, '\\$1');
  }

  function isVolatileToken(token) {
    return /^[a-z0-9]{12,}$/i.test(token) || /^css-[a-z0-9]+$/i.test(token) || /_[a-f0-9]{6,}$/i.test(token);
  }

  function partsForElement(el) {
    if (!el || el.nodeType !== 1) return [];
    var parts = [];
    var tag = el.tagName.toLowerCase();
    if (el.id && !isVolatileToken(el.id)) {
      parts.push('#' + cssEscape(el.id));
    }
    var cls = el.classList;
    if (cls) {
      for (var i = 0; i < cls.length && i < 4; i++) {
        if (!isVolatileToken(cls[i])) parts.push('.' + cssEscape(cls[i]));
      }
    }
    parts.push(tag);
    return parts;
  }

  function countMatches(selector) {
    try { return document.querySelectorAll(selector).length; } catch (_) { return 0; }
  }

  window.__serenadeBuildSelectorCandidates = function (el) {
    var parts = partsForElement(el);
    if (!parts.length) return [];
    var candidates = [];
    var seen = Object.create(null);

    function addCandidate(sel) {
      if (!sel || seen[sel]) return;
      var count = countMatches(sel);
      if (count <= 0) return;
      seen[sel] = true;
      candidates.push({ selector: sel, matches: count });
    }

    // Most specific combination down to broadest single token.
    if (parts.length >= 2) addCandidate(parts.join(''));
    for (var i = 0; i < parts.length; i++) {
      addCandidate(parts[i]);
    }
    candidates.sort(function (a, b) { return a.matches - b.matches; });
    return candidates;
  };
})();
