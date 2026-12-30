(function () {
  /**
   * Readability heuristics ported from `.ref/readability/Readability.js`:
   * - `_getLinkDensity` (0.3 weight for `#hash` links)
   * - `_getClassWeight` (positive/negative class & id scoring)
   * - `_isElementWithoutContent`
   * - `unlikelyCandidates` / `okMaybeItsACandidate`
   */
  var UNLIKELY = /-ad-|ai2html|banner|breadcrumbs|combx|comment|community|cover-wrap|disqus|extra|footer|gdpr|header|legends|menu|related|remark|replies|rss|shoutbox|sidebar|skyscraper|social|sponsor|supplemental|ad-break|agegate|pagination|pager|popup|yom-remote/i;
  var OK_CANDIDATE = /and|article|body|column|content|main|shadow/i;
  var POSITIVE = /article|body|content|entry|hentry|h-entry|main|page|pagination|post|text|blog|story/i;
  var NEGATIVE = /-ad-|hidden|^hid$|hid$|hid|^hid |banner|combx|comment|com-|contact|foot|footer|footnote|gdpr|masthead|media|meta|outbrain|promo|related|scroll|share|shoutbox|sidebar|skyscraper|sponsor|shopping|tags|tool|widget/i;

  function getLinkDensity(el) {
    var textLen = (el.textContent || '').trim().length;
    if (textLen === 0) return 0;
    var linkLen = 0;
    var links = el.getElementsByTagName('a');
    for (var i = 0; i < links.length; i++) {
      var href = links[i].getAttribute('href') || '';
      var coeff = href.length > 0 && href.charAt(0) === '#' ? 0.3 : 1;
      linkLen += (links[i].textContent || '').trim().length * coeff;
    }
    return linkLen / textLen;
  }

  function getClassWeight(el) {
    var weight = 0;
    var cls = typeof el.className === 'string' ? el.className : '';
    var id = el.id || '';
    if (cls) {
      if (NEGATIVE.test(cls)) weight -= 25;
      if (POSITIVE.test(cls)) weight += 25;
    }
    if (id) {
      if (NEGATIVE.test(id)) weight -= 25;
      if (POSITIVE.test(id)) weight += 25;
    }
    return weight;
  }

  function isElementWithoutContent(el) {
    if (!el || el.nodeType !== 1) return true;
    var text = (el.textContent || '').trim();
    if (text.length > 0) return false;
    var brCount = el.getElementsByTagName('br').length;
    var hrCount = el.getElementsByTagName('hr').length;
    return el.children.length === 0 || el.children.length === brCount + hrCount;
  }

  function isUnlikelyCandidate(el) {
    var matchString = (typeof el.className === 'string' ? el.className : '') + ' ' + (el.id || '');
    return UNLIKELY.test(matchString) && !OK_CANDIDATE.test(matchString);
  }

  window.__serenadeReadabilityHeuristics = {
    getLinkDensity: getLinkDensity,
    getClassWeight: getClassWeight,
    isElementWithoutContent: isElementWithoutContent,
    isUnlikelyCandidate: isUnlikelyCandidate,
  };
})();
