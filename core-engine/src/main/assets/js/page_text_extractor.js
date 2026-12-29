(function () {
  'use strict';

  var MAX_NODES = 18000;
  var MAX_BLOCKS = 600;
  var MAX_TOTAL_CHARS = 480000;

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

  function isGarbage(text, isPreformatted) {
    if (!text) return true;
    if (text.length < 2) return true;
    if (!HAS_WORD_RE.test(text)) return true;
    if (PURE_URL_RE.test(text)) return true;

    if (!isPreformatted) {
      if (CODE_JUNK_RE.test(text) && text.length < 400) return true;
      var nonSpace = text.replace(/\s/g, '');
      if (!nonSpace.length) return true;
      var letters = nonSpace.match(LETTER_RE);
      var letterCount = letters ? letters.length : 0;
      if (letterCount < 2) return true;
      // Reject dense symbol/punctuation/brace/hash noise
      var symbolCount = (nonSpace.match(/[{};=<>\\|`^~@#$%*_]/g) || []).length;
      if (symbolCount / nonSpace.length > 0.25) return true;
      if (letterCount / nonSpace.length < 0.32 && text.length < 80) return true;
      // Reject single repeated characters like "aaaaaaa"
      if (text.length >= 6 && /^(.)\1+$/.test(nonSpace.toLowerCase())) return true;
    }
    return false;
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
    // Allow elements with overflow visible or display contents even if rect is 0
    if (style.display === 'contents') return true;
    try {
      var rect = el.getBoundingClientRect();
      if (rect && rect.width === 0 && rect.height === 0) {
        // Still skip truly collapsed boxes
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
    try {
      var d = win.getComputedStyle(el).display;
      if (d === 'block' || d === 'flex' || d === 'grid' || d === 'list-item' || d === 'table-cell' || d === 'table-row') {
        return true;
      }
    } catch (e) {
      // ignore
    }
    return false;
  }

  function getDirectText(el, win) {
    var parts = [];
    var child = el.firstChild;
    while (child) {
      if (child.nodeType === 3) {
        var t = child.nodeValue;
        if (t && t.trim()) parts.push(t);
      } else if (child.nodeType === 1 && !SKIP_TAGS[child.tagName] && child.tagName !== 'IFRAME') {
        if (child.tagName === 'BR') {
          parts.push('\n');
        } else if (!isVisualBlock(child, win) && isElementVisible(child, win)) {
          parts.push(collectInlineText(child, win, 0));
        }
      }
      child = child.nextSibling;
    }
    return parts.join(' ');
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
        } else if (child.tagName === 'IMG') {
          // ignore image alt noise unless explicitly meaningful? skip alt noise to avoid junk
        } else if (!isVisualBlock(child, win)) {
          parts.push(collectInlineText(child, win, depth + 1));
        }
      }
      child = child.nextSibling;
    }
    return parts.join('');
  }

  function hasBlockChild(el, win) {
    var child = el.firstElementChild;
    while (child) {
      if (!SKIP_TAGS[child.tagName] && isVisualBlock(child, win)) return true;
      child = child.nextElementSibling;
    }
    return false;
  }

  function extractFromRoot(root, win, state) {
    if (!root || state.nodes >= MAX_NODES || state.blocks.length >= MAX_BLOCKS || state.totalChars >= MAX_TOTAL_CHARS) {
      return;
    }

    var stack = [root];
    // Traverse in document order (reverse push onto stack)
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

        // Always traverse open Shadow DOM
        if (el.shadowRoot) {
          extractFromRoot(el.shadowRoot, win, state);
        }

        // Leaf-most PRE block: emit formatted text directly without splitting lines into children
        if (PRE_TAGS[el.tagName] && el.tagName === 'PRE') {
          var preText = normalizeText(el.innerText || el.textContent, true);
          if (!isGarbage(preText, true)) {
            pushBlock(state, preText, 'code');
          }
          continue;
        }

        var isBlock = isVisualBlock(el, win);
        if (isBlock) {
          if (!hasBlockChild(el, win)) {
            var leafRaw = el.innerText !== undefined ? el.innerText : el.textContent;
            var keepNl = (el.tagName === 'P' || el.tagName === 'BLOCKQUOTE' || el.tagName === 'LI' || el.tagName === 'ARTICLE');
            var clean = normalizeText(leafRaw, keepNl);
            var isTinyUiControl = (el.tagName === 'BUTTON' || (el.getAttribute && el.getAttribute('role') === 'button')) && clean.split(/\s+/).length <= 2 && clean.length < 22;
            if (!isTinyUiControl && !isGarbage(clean, false)) {
              var tag = el.tagName;
              var kind = (tag === 'H1' || tag === 'H2' || tag === 'H3' || tag === 'H4' || tag === 'H5' || tag === 'H6')
                ? 'heading'
                : (tag === 'BLOCKQUOTE'
                  ? 'quote'
                  : (tag === 'LI' || tag === 'DD' || tag === 'DT'
                    ? 'list'
                    : (tag === 'TD' || tag === 'TH' || tag === 'CAPTION' ? 'table' : 'text')));
              pushBlock(state, clean, kind);
              continue;
            }
          } else {
            // Container has block children: only capture its own direct non-block text (if any)
            var direct = normalizeText(getDirectText(el, win), true);
            if (!isGarbage(direct, false)) {
              pushBlock(state, direct, 'text');
            }
            // Push block/relevant children in reverse document order
            var children = el.children;
            if (children) {
              for (var i = children.length - 1; i >= 0; i--) {
                var ch = children[i];
                if (!SKIP_TAGS[ch.tagName] && (isVisualBlock(ch, win) || ch.tagName === 'IFRAME' || ch.shadowRoot)) {
                  stack.push(ch);
                }
              }
            }
            continue;
          }
        }
      }

      // ShadowRoot or non-block wrapper: push all element children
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
    // Truncate extremely massive single blobs cleanly
    if (text.length > 8000) {
      text = text.slice(0, 8000).trim();
    }
    var key = text.toLowerCase().replace(LEADING_BULLET_RE, '').replace(/[\s\u00A0]+/g, ' ').replace(/[.,;:!?]+$/, '').trim();
    if (!key || state.seen[key]) return;
    state.seen[key] = 1;
    state.blocks.push({ t: text, k: kind });
    state.totalChars += text.length;
  }

  try {
    var state = { nodes: 0, blocks: [], seen: Object.create(null), totalChars: 0 };
    if (document.body) {
      extractFromRoot(document.body, window, state);
    }
    // Fallback if body yielded nothing (e.g. non-standard HTML or bare Shadow host)
    if (state.blocks.length === 0 && document.documentElement) {
      var fallback = normalizeText(document.body ? document.body.innerText : document.documentElement.innerText, true);
      if (fallback) {
        var chunks = fallback.split(/\n{2,}|\n(?=[A-Z\u0410-\u042F])/);
        for (var k = 0; k < chunks.length && state.blocks.length < MAX_BLOCKS; k++) {
          var c = normalizeText(chunks[k], true);
          if (!isGarbage(c, false)) pushBlock(state, c, 'text');
        }
      }
    }
    return JSON.stringify(state.blocks);
  } catch (err) {
    return '[]';
  }
})();
