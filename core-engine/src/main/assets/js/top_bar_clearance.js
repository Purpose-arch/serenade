// Clean top-bar clearance for constant-height WebView (topBarInset = 0.dp in BrowserScreen.kt).
// Keeps WebView height fixed (zero ±56dp resize, zero 100vh / fixed-bottom flicker) while:
// 1. Applying static `padding-top` + `scroll-padding-top` on <html> once for non-locked pages
//    so normal flow and sticky headers clear the expanded bar at scrollY = 0 and scroll off cleanly.
// 2. Shifting only full-width top-edge `position: fixed` headers via a single CSS custom property
//    `--serenade-fixed-shift` and standalone `translate` (GPU compositor only, zero layout thrash).
(function () {
  if (window.__serenadeTopClearanceInstalled) return;
  window.__serenadeTopClearanceInstalled = true;

  var STYLE_ID = 'serenade-top-bar-style';
  var PAD_ATTR = 'data-serenade-top-pad';
  var FIXED_ATTR = 'data-serenade-fixed-top';
  var SKIP_TAGS = {
    SCRIPT: 1, STYLE: 1, META: 1, LINK: 1, HEAD: 1, TITLE: 1, BASE: 1,
    NOSCRIPT: 1, TEMPLATE: 1, SVG: 1, PATH: 1, G: 1, CIRCLE: 1, RECT: 1,
    LINE: 1, POLYGON: 1, POLYLINE: 1, IMG: 1, BR: 1, HR: 1, INPUT: 1,
    TEXTAREA: 1, SELECT: 1, OPTION: 1, P: 1, SPAN: 1, A: 1, LI: 1,
    TD: 1, TH: 1, TR: 1, LABEL: 1, B: 1, I: 1, STRONG: 1, EM: 1
  };

  var currentBarH = 0;
  var currentDissolved = false;

  function ensureStyle() {
    if (document.getElementById(STYLE_ID)) return;
    var parent = document.head || document.documentElement;
    if (!parent) return;
    var style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent =
      'html[' + PAD_ATTR + '="1"]{' +
      'padding-top:var(--serenade-flow-pad,56px)!important;' +
      'scroll-padding-top:var(--serenade-flow-pad,56px)!important;' +
      '}' +
      '[' + FIXED_ATTR + '="1"]{' +
      'translate:0 var(--serenade-fixed-shift,0px)!important;' +
      'transition:translate 220ms cubic-bezier(0.22,1,0.36,1)!important;' +
      '}';
    parent.appendChild(style);
  }

  function isOverflowLockedShell() {
    try {
      var docEl = document.documentElement;
      var body = document.body;
      var docOy = docEl ? getComputedStyle(docEl).overflowY : '';
      var bodyOy = body ? getComputedStyle(body).overflowY : '';
      if (docOy === 'hidden' || docOy === 'clip' || bodyOy === 'hidden' || bodyOy === 'clip') {
        return true;
      }
      var vw = window.innerWidth || (docEl ? docEl.clientWidth : 0);
      var vh = window.innerHeight || (docEl ? docEl.clientHeight : 0);
      if (vw >= 100 && vh >= 100 && body && typeof document.elementFromPoint === 'function') {
        var bY = Math.max(0, vh - 12);
        var bXs = [vw * 0.25, vw * 0.5, vw * 0.75];
        for (var i = 0; i < bXs.length; i++) {
          var node = document.elementFromPoint(bXs[i], bY);
          var depth = 0;
          while (node && node !== body && node !== docEl && depth < 10) {
            var ncs = getComputedStyle(node);
            if (ncs.position === 'fixed') {
              var nr = node.getBoundingClientRect();
              if (nr.width >= vw * 0.5 && nr.height >= 36 && nr.height <= vh * 0.35 && nr.bottom >= vh - 8) {
                return true;
              }
            }
            node = node.parentElement;
            depth++;
          }
        }
      }
    } catch (_) {}
    return false;
  }

  function clearAll() {
    var docEl = document.documentElement;
    if (docEl) {
      docEl.removeAttribute(PAD_ATTR);
      docEl.style.removeProperty('--serenade-flow-pad');
      docEl.style.setProperty('--serenade-fixed-shift', '0px');
    }
    var marked = document.querySelectorAll('[' + FIXED_ATTR + ']');
    for (var i = 0; i < marked.length; i++) {
      marked[i].removeAttribute(FIXED_ATTR);
    }
  }

  function scanFixedTopBars() {
    var docEl = document.documentElement;
    var body = document.body;
    if (!docEl || !body || typeof getComputedStyle !== 'function') return;
    var vw = window.innerWidth || docEl.clientWidth || 0;
    var vh = window.innerHeight || docEl.clientHeight || 0;
    if (vw < 100 || vh < 100) return;

    var marked = document.querySelectorAll('[' + FIXED_ATTR + ']');
    for (var m = 0; m < marked.length; m++) {
      var mel = marked[m];
      if (!mel.isConnected || getComputedStyle(mel).position !== 'fixed') {
        mel.removeAttribute(FIXED_ATTR);
      }
    }

    var maxBarH = Math.min(180, vh * 0.32);
    var minBarW = vw * 0.72;
    var nodes = body.getElementsByTagName('*');
    var limit = Math.min(nodes.length, 2500);
    for (var i = 0; i < limit; i++) {
      var el = nodes[i];
      if (!el || SKIP_TAGS[el.tagName]) continue;
      if (el.hasAttribute(FIXED_ATTR)) continue;
      if (el.parentElement && el.parentElement.closest('[' + FIXED_ATTR + ']')) continue;
      var cs = getComputedStyle(el);
      if (cs.position !== 'fixed') continue;
      if (cs.display === 'none' || cs.visibility === 'hidden' || cs.opacity === '0' || cs.pointerEvents === 'none') continue;
      var r = el.getBoundingClientRect();
      if (r.top < -2 || r.top > 6) continue;
      if (r.width < minBarW) continue;
      if (r.height < 24 || r.height > maxBarH) continue;
      el.setAttribute(FIXED_ATTR, '1');
    }
  }

  window.__serenadeApplyTopBarClearance = function (barHeightPx, isDissolved) {
    var docEl = document.documentElement;
    if (!docEl) return;

    currentBarH = Math.max(0, Math.round(Number(barHeightPx) || 0));
    currentDissolved = !!isDissolved;
    window.__serenadeTopBarHeight = currentBarH;

    if (currentBarH <= 0 || window.__serenadeBarEdge === 'bottom') {
      clearAll();
      return;
    }

    ensureStyle();
    docEl.style.setProperty('--serenade-flow-pad', currentBarH + 'px');
    docEl.style.setProperty('--serenade-fixed-shift', (currentDissolved ? 0 : currentBarH) + 'px');

    if (document.body) {
      if (isOverflowLockedShell()) {
        docEl.removeAttribute(PAD_ATTR);
      } else {
        docEl.setAttribute(PAD_ATTR, '1');
      }
      scanFixedTopBars();
    }
  };

  function bootIfTop() {
    // Only apply once native code explicitly confirms top bar mode (prevents
    // flashing 56px top padding during initial load when address bar is at bottom).
    if (window.__serenadeBarEdge !== 'top') return;
    window.__serenadeApplyTopBarClearance(currentBarH > 0 ? currentBarH : 56, currentDissolved);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', bootIfTop, { once: true });
  } else {
    bootIfTop();
  }
  window.addEventListener('load', bootIfTop, { once: true });
})();
