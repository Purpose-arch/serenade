(function () {
  'use strict';

  var MAX_NODES = 22000;
  var MAX_BLOCKS = 700;
  var MAX_TOTAL_CHARS = 500000;
  var MAX_JSON_LD_CHARS = 512000;

  var SKIP_TAGS = {
    SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEMPLATE: 1, SVG: 1, MATH: 1,
    CANVAS: 1, HEAD: 1, META: 1, LINK: 1, TITLE: 1, OPTION: 1,
    SELECT: 1, DATALIST: 1, MAP: 1, AREA: 1, PARAM: 1, SOURCE: 1,
    TRACK: 1, EMBED: 1, OBJECT: 1, AUDIO: 1, VIDEO: 1, PICTURE: 1,
    BASE: 1, COLGROUP: 1, COL: 1
  };

  var BLOCK_TAGS = {
    P: 1, H1: 1, H2: 1, H3: 1, H4: 1, H5: 1, H6: 1,
    LI: 1, BLOCKQUOTE: 1, PRE: 1, DD: 1, DT: 1,
    FIGCAPTION: 1, SUMMARY: 1, TD: 1, TH: 1, CAPTION: 1,
    LEGEND: 1, ADDRESS: 1, ARTICLE: 1, SECTION: 1,
    MAIN: 1, ASIDE: 1, HEADER: 1, FOOTER: 1, NAV: 1,
    DIV: 1, FORM: 1, FIELDSET: 1, DETAILS: 1, DIALOG: 1,
    LABEL: 1, BUTTON: 1
  };

  var HEADING_TAGS = {
    H1: 1, H2: 1, H3: 1, H4: 1, H5: 1, H6: 1
  };

  var SEMANTIC_ROLES = {
    heading: 'heading',
    alert: 'text',
    status: 'text',
    note: 'text',
    definition: 'text',
    caption: 'text',
    term: 'text',
    listitem: 'list',
    cell: 'table',
    columnheader: 'table',
    rowheader: 'table',
    article: 'text'
  };

  var SUBTLE_INLINE_SEMANTIC_TAGS = {
    TIME: 1, CODE: 1, KBD: 1, SAMP: 1, VAR: 1, DATA: 1,
    OUTPUT: 1, MARK: 1, CITE: 1, Q: 1, ABBR: 1, SMALL: 1
  };

  var PRE_TAGS = { PRE: 1, CODE: 1 };

  // At least one real word (2+ Unicode letters in any script) OR a CJK/Hangul ideograph/syllable.
  var HAS_WORD_RE;
  try {
    HAS_WORD_RE = new RegExp('\\p{L}{2,}|[\\u4E00-\\u9FFF\\u3040-\\u30FF\\uAC00-\\uD7AF]', 'u');
  } catch (e) {
    HAS_WORD_RE = /[A-Za-z\u0400-\u04FF\u00C0-\u024F\u0370-\u03FF\u0600-\u06FF\u4E00-\u9FFF\u3040-\u30FF\uAC00-\uD7AF]{2,}|[\u4E00-\u9FFF\u3040-\u30FF\uAC00-\uD7AF]/;
  }

  var LETTER_RE;
  try {
    LETTER_RE = new RegExp('\\p{L}', 'gu');
  } catch (e) {
    LETTER_RE = /[A-Za-z\u0400-\u04FF\u00C0-\u024F\u0370-\u03FF\u0600-\u06FF\u4E00-\u9FFF\u3040-\u30FF\uAC00-\uD7AF]/g;
  }

  // Universal structured/compact tokens commonly placed in subtle/inline UI blocks:
  // versions (v0.1.0-beta.44, 1.2.3), dates (2026-12-29), hashes/IDs (#1234, a1b2c3d),
  // prices/currencies ($19.99, 490 ₽), sizes/units/percentages (14.2 MB, 99.9%).
  var VERSION_RE = /\bv?\d+(?:\.\d+)+(?:[-+._][A-Za-z0-9]+)*\b/i;
  var DATE_RE = /\b\d{4}[-/.]\d{1,2}[-/.]\d{1,2}\b|\b\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}\b/;
  var METRIC_RE = /(?:^|\s)[$€£¥₽₩₹]\s?\d+(?:[.,\s]\d+)*|\b\d+(?:[.,]\d+)?\s?(?:%(?!\w)|°[CF]?(?!\w)|(?:KB|MB|GB|TB|B|ms|fps|Hz|kHz|MHz|GHz|px|dp|km|kg|g|m|cm|mm|hr|min|sec)\b)/i;
  var IDENTIFIER_RE = /^(?:#\d{1,10}|[0-9a-f]{7,64}|[A-Z]{2,}-\d+)$/i;

  var CODE_JUNK_RE = /(?:^|\s)(?:function\s*\(|const\s+\w+\s*=|let\s+\w+\s*=|var\s+\w+\s*=|window\.__|document\.querySelector|rgba?\(\s*\d|hsla?\(\s*\d|data:image\/|var\(--|@media\s|@keyframes\s)/i;
  var PURE_URL_RE = /^(?:https?:\/\/|www\.|mailto:|tel:)\S+$/i;
  var SR_ONLY_RE = /(?:^|\s)(?:sr-only|visually-hidden|screen-reader-text|screenreader-only|d-none|hidden)(?:\s|$)/i;
  var LEADING_BULLET_RE = /^[•‣◦⁃∙\-\*·]+\s*/;

  function normalizeText(raw, keepNewlines) {
    if (!raw) return '';
    var s = String(raw).replace(/\u00A0/g, ' ').replace(/[\u200B-\u200D\uFEFF]/g, '');
    if (keepNewlines) {
      s = s.replace(/\r\n?/g, '\n')
        .replace(/[ \t\f\v]+/g, ' ')
        .replace(/ *\n */g, '\n')
        .replace(/\n{3,}/g, '\n\n')
        .trim();
    } else {
      s = s.replace(/\s+/g, ' ').trim();
    }
    return s;
  }

  function isStructuredToken(text) {
    if (!text || text.length > 96) return false;
    return VERSION_RE.test(text) || DATE_RE.test(text) || METRIC_RE.test(text) || IDENTIFIER_RE.test(text);
  }

  function isGarbage(text, isPreformatted, isSemanticPriority) {
    if (!text) return true;
    if (text.length < 2) return true;
    if (PURE_URL_RE.test(text)) return true;

    if (isPreformatted) return false;

    if (CODE_JUNK_RE.test(text) && text.length < 400) return true;

    var structured = isStructuredToken(text);
    // Semantic headings, roles, <time>, <data>, <code>/<kbd>, or structured version/date/metric tokens
    // bypass strict letter-ratio checks so values like "v0.1.0-beta.44", "v1.2.3", "2026-12-29", "#412" survive.
    if (structured && text.length <= 96) {
      var badNoise = (text.match(/[{};=<>\\|`^~]/g) || []).length;
      return badNoise > 0;
    }

    if (!HAS_WORD_RE.test(text)) return true;

    var nonSpace = text.replace(/\s/g, '');
    if (!nonSpace.length) return true;
    var letters = nonSpace.match(LETTER_RE);
    var letterCount = letters ? letters.length : 0;
    if (letterCount < 2) return true;
    var symbolCount = (nonSpace.match(/[{};=<>\\|`^~@#$%*_]/g) || []).length;
    if (!isSemanticPriority && symbolCount / nonSpace.length > 0.25) return true;
    if (!isSemanticPriority && letterCount / nonSpace.length < 0.32 && text.length < 80) return true;
    if (text.length >= 6 && /^(.)\1+$/.test(nonSpace.toLowerCase())) return true;
    return false;
  }

  function getRole(el) {
    if (!el || !el.getAttribute) return '';
    return (el.getAttribute('role') || '').trim().toLowerCase();
  }

  function isSemanticHeadingOrBlock(el) {
    if (!el || el.nodeType !== 1) return false;
    if (HEADING_TAGS[el.tagName] || SUBTLE_INLINE_SEMANTIC_TAGS[el.tagName]) return true;
    var role = getRole(el);
    return !!(role && SEMANTIC_ROLES[role]);
  }

  function isElementVisible(el, win) {
    if (!el || el.nodeType !== 1 || el.isConnected === false) return false;
    if (el.hasAttribute && (el.hasAttribute('hidden') || el.hasAttribute('inert') || el.getAttribute('aria-hidden') === 'true')) {
      return false;
    }
    var cls = typeof el.className === 'string' ? el.className : '';
    if (cls && SR_ONLY_RE.test(cls)) return false;
    var style;
    try {
      style = win.getComputedStyle(el);
    } catch (e) {
      return true;
    }
    if (!style) return true;
    if (style.display === 'none' || style.visibility === 'hidden' || style.visibility === 'collapse') {
      return false;
    }
    if (parseFloat(style.opacity) === 0) return false;
    if (style.display === 'contents') return true;
    try {
      var rect = el.getBoundingClientRect();
      var hasClientRects = el.getClientRects ? el.getClientRects().length > 0 : false;
      if (rect && rect.width === 0 && rect.height === 0 && !hasClientRects) {
        if (el.childElementCount === 0) return false;
        if (style.overflow === 'hidden' || style.overflow === 'clip') return false;
      }
    } catch (e) {
      // ignore layout errors
    }
    return true;
  }

  function isVisualBlock(el, win) {
    if (!el || el.nodeType !== 1) return false;
    if (BLOCK_TAGS[el.tagName]) return true;
    var role = getRole(el);
    if (role && SEMANTIC_ROLES[role]) return true;
    try {
      var d = win.getComputedStyle(el).display;
      if (
        d === 'block' || d === 'flex' || d === 'grid' ||
        d === 'list-item' || d === 'table-cell' || d === 'table-row'
      ) {
        return true;
      }
    } catch (e) {
      // ignore
    }
    return false;
  }

  // Returns true if an element contains (within bounded depth) a visual block,
  // semantic heading, iframe, or open shadow root — prevents dropping e.g. <a><h1 class="d-inline">v1.0</h1></a>.
  function hasBlockDescendant(el, win, depth) {
    if (!el || depth > 5) return false;
    var child = el.firstElementChild;
    while (child) {
      if (!SKIP_TAGS[child.tagName]) {
        if (isVisualBlock(child, win) || child.tagName === 'IFRAME' || child.shadowRoot) {
          return true;
        }
        if (child.firstElementChild && hasBlockDescendant(child, win, depth + 1)) {
          return true;
        }
      }
      child = child.nextElementSibling;
    }
    return false;
  }

  function collectInlineText(el, win, depth) {
    if (depth > 8 || !el) return '';
    if (SKIP_TAGS[el.tagName] || el.tagName === 'IFRAME') return '';
    if (!isElementVisible(el, win)) return '';
    var parts = [];
    var child = el.firstChild;
    while (child) {
      if (child.nodeType === 3) {
        parts.push(child.nodeValue || '');
      } else if (child.nodeType === 1) {
        if (child.tagName === 'BR') {
          parts.push('\n');
        } else if (child.tagName !== 'IMG' && !isVisualBlock(child, win) && !hasBlockDescendant(child, win, 0)) {
          parts.push(collectInlineText(child, win, depth + 1));
        }
      }
      child = child.nextSibling;
    }
    return parts.join('');
  }

  function kindForElement(el) {
    var tag = el.tagName;
    if (HEADING_TAGS[tag]) return 'heading';
    var role = getRole(el);
    if (role && SEMANTIC_ROLES[role]) return SEMANTIC_ROLES[role];
    if (tag === 'BLOCKQUOTE') return 'quote';
    if (tag === 'LI' || tag === 'DD' || tag === 'DT') return 'list';
    if (tag === 'TD' || tag === 'TH' || tag === 'CAPTION') return 'table';
    if (tag === 'CODE' || tag === 'KBD' || tag === 'SAMP') return 'code';
    return 'text';
  }

  function isSubtleBadgeOrStandaloneInline(el, win) {
    if (!el || el.nodeType !== 1) return false;
    if (SUBTLE_INLINE_SEMANTIC_TAGS[el.tagName]) return true;
    try {
      var d = win.getComputedStyle(el).display;
      if (d === 'inline-flex' || d === 'inline-grid' || d === 'inline-block') {
        return true;
      }
    } catch (e) {}
    return false;
  }

  function extractFromRoot(root, win, state) {
    if (!root || state.nodes >= MAX_NODES || state.blocks.length >= MAX_BLOCKS || state.totalChars >= MAX_TOTAL_CHARS) {
      return;
    }

    var stack = [root];
    while (stack.length > 0) {
      if (state.nodes >= MAX_NODES || state.blocks.length >= MAX_BLOCKS || state.totalChars >= MAX_TOTAL_CHARS) {
        break;
      }
      var el = stack.pop();
      if (!el) continue;
      state.nodes++;

      if (el.nodeType === 1) {
        if (SKIP_TAGS[el.tagName]) continue;
        if (el.tagName === 'IFRAME') {
          try {
            if (el.contentDocument && el.contentDocument.body && el.contentWindow) {
              extractFromRoot(el.contentDocument.body, el.contentWindow, state);
            }
          } catch (e) {
            // cross-origin iframe: skip safely
          }
          continue;
        }
        if (!isElementVisible(el, win)) continue;

        if (el.shadowRoot) {
          extractFromRoot(el.shadowRoot, win, state);
        }

        // Closed <details> hides body children in browsers, but its <summary> is still visible.
        if (el.tagName === 'DETAILS' && !el.hasAttribute('open')) {
          var summary = el.querySelector(':scope > summary');
          if (summary && isElementVisible(summary, win)) {
            stack.push(summary);
          }
          continue;
        }

        if (PRE_TAGS[el.tagName] && el.tagName === 'PRE') {
          var preText = normalizeText(el.innerText || el.textContent, true);
          if (!isGarbage(preText, true, true)) {
            pushBlock(state, preText, 'code');
          }
          continue;
        }

        var isBlock = isVisualBlock(el, win);
        if (isBlock) {
          var hasNestedBlock = hasBlockDescendant(el, win, 0);
          var priority = isSemanticHeadingOrBlock(el);
          if (!hasNestedBlock) {
            var leafRaw = el.innerText !== undefined ? el.innerText : el.textContent;
            var keepNl = (el.tagName === 'P' || el.tagName === 'BLOCKQUOTE' || el.tagName === 'LI' || el.tagName === 'ARTICLE');
            var clean = normalizeText(leafRaw, keepNl);
            var isTinyUiControl = (el.tagName === 'BUTTON' || getRole(el) === 'button') &&
              clean.split(/\s+/).length <= 2 &&
              clean.length < 22 &&
              !isStructuredToken(clean);
            if (!isTinyUiControl && !isGarbage(clean, false, priority)) {
              pushBlock(state, clean, kindForElement(el));
              continue;
            }
          } else {
            var pendingInline = [];
            var toPush = [];
            var node = el.firstChild;
            while (node) {
              if (node.nodeType === 3) {
                if (node.nodeValue && node.nodeValue.trim()) pendingInline.push(node.nodeValue);
              } else if (node.nodeType === 1 && !SKIP_TAGS[node.tagName]) {
                if (node.tagName === 'BR') {
                  pendingInline.push('\n');
                } else if (
                  node.tagName === 'IFRAME' ||
                  node.shadowRoot ||
                  isVisualBlock(node, win) ||
                  hasBlockDescendant(node, win, 0)
                ) {
                  if (pendingInline.length) {
                    var flushed = normalizeText(pendingInline.join(' '), true);
                    if (!isGarbage(flushed, false, false)) {
                      pushBlock(state, flushed, 'text');
                    }
                    pendingInline = [];
                  }
                  toPush.push(node);
                } else if (isElementVisible(node, win)) {
                  if (isSubtleBadgeOrStandaloneInline(node, win)) {
                    var badgeText = normalizeText(collectInlineText(node, win, 0), false);
                    if (!isGarbage(badgeText, false, true)) {
                      if (pendingInline.length) {
                        var preBadge = normalizeText(pendingInline.join(' '), true);
                        if (!isGarbage(preBadge, false, false)) {
                          pushBlock(state, preBadge, 'text');
                        }
                        pendingInline = [];
                      }
                      pushBlock(state, badgeText, kindForElement(node));
                    }
                  } else {
                    pendingInline.push(collectInlineText(node, win, 0));
                  }
                }
              }
              node = node.nextSibling;
            }
            if (pendingInline.length) {
              var tail = normalizeText(pendingInline.join(' '), true);
              if (!isGarbage(tail, false, false)) {
                pushBlock(state, tail, 'text');
              }
            }
            for (var i = toPush.length - 1; i >= 0; i--) {
              stack.push(toPush[i]);
            }
            continue;
          }
        }
      }

      var kids = el.children;
      if (kids) {
        for (var j = kids.length - 1; j >= 0; j--) {
          stack.push(kids[j]);
        }
      }
    }
  }

  function pushBlock(state, text, kind) {
    if (!text) return;
    if (text.length > 8000) {
      text = text.slice(0, 8000).trim();
    }
    var key = text.toLowerCase().replace(LEADING_BULLET_RE, '').replace(/[\s\u00A0]+/g, ' ').replace(/[.,;:!?]+$/, '').trim();
    if (!key || state.seen[key]) return;
    state.seen[key] = 1;
    state.blocks.push({ t: text, k: kind });
    state.totalChars += text.length;
  }

  function extractJsonLdArticleBody() {
    var ARTICLE_TYPES = {
      NewsArticle: 1, Article: 1, BlogPosting: 1, ReportageNewsArticle: 1,
      OpinionNewsArticle: 1, ReviewArticle: 1, TechArticle: 1,
      ScholarlyArticle: 1, BackgroundNewsArticle: 1, AnalysisNewsArticle: 1
    };
    function matchesType(t) {
      if (!t) return false;
      var arr = Array.isArray(t) ? t : [t];
      for (var i = 0; i < arr.length; i++) {
        if (ARTICLE_TYPES[String(arr[i])]) return true;
      }
      return false;
    }
    var scripts = document.querySelectorAll('script[type="application/ld+json"]');
    for (var i = 0; i < scripts.length; i++) {
      var raw = scripts[i].textContent || '';
      if (!raw || raw.length > MAX_JSON_LD_CHARS) continue;
      var data;
      try {
        data = JSON.parse(raw);
      } catch (e) {
        continue;
      }
      var items = Array.isArray(data) ? data : (data && data['@graph'] ? data['@graph'] : [data]);
      for (var j = 0; j < items.length; j++) {
        var it = items[j];
        if (it && typeof it === 'object' && matchesType(it['@type']) && typeof it.articleBody === 'string' && it.articleBody.trim().length > 40) {
          return {
            headline: typeof it.headline === 'string' ? it.headline : '',
            body: it.articleBody
          };
        }
      }
    }
    return null;
  }

  try {
    var state = { nodes: 0, blocks: [], seen: Object.create(null), totalChars: 0 };
    if (document.body) {
      extractFromRoot(document.body, window, state);
    }
    if (state.totalChars < 120) {
      var jsonLd = extractJsonLdArticleBody();
      if (jsonLd) {
        if (jsonLd.headline) {
          var hClean = normalizeText(jsonLd.headline, false);
          if (!isGarbage(hClean, false, true)) pushBlock(state, hClean, 'heading');
        }
        var bodyParts = normalizeText(jsonLd.body, true).split(/\n{2,}/);
        for (var m = 0; m < bodyParts.length && state.blocks.length < MAX_BLOCKS; m++) {
          var p = normalizeText(bodyParts[m], true);
          if (!isGarbage(p, false, true)) pushBlock(state, p, 'text');
        }
      }
    }
    if (state.blocks.length === 0 && document.documentElement) {
      var fallback = normalizeText(document.body ? document.body.innerText : document.documentElement.innerText, true);
      if (fallback) {
        var chunks = fallback.split(/\n{2,}|\n(?=[A-Z\u0410-\u042F])/);
        for (var k = 0; k < chunks.length && state.blocks.length < MAX_BLOCKS; k++) {
          var c = normalizeText(chunks[k], true);
          if (!isGarbage(c, false, true)) pushBlock(state, c, 'text');
        }
      }
    }
    return JSON.stringify(state.blocks);
  } catch (err) {
    return '[]';
  }
})();
