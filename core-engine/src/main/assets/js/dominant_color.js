(function () {
  if (window.__serenadeColorInstalled) return;
  window.__serenadeColorInstalled = true;

  var _canvas = null;
  var _ctx = null;

  function getCtx() {
    if (!_ctx) {
      _canvas = document.createElement('canvas');
      _canvas.width = 1;
      _canvas.height = 1;
      _ctx = _canvas.getContext('2d');
    }
    return _ctx;
  }

  function parseColor(str) {
    if (!str || str === 'transparent' || str === 'rgba(0, 0, 0, 0)') return null;
    // Fast-path for standard computed rgb()/rgba() strings without touching 2D canvas.
    if (str.charCodeAt(0) === 114 /* 'r' */) {
      var m = str.match(/^rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)$/);
      if (m) {
        var a = m[4] === undefined ? 1 : +m[4];
        if (a < 0.72) return null;
        return { r: +m[1], g: +m[2], b: +m[3], a: a };
      }
    } else if (str.charCodeAt(0) === 35 /* '#' */ && str.length === 7) {
      var nHex = parseInt(str.slice(1), 16);
      if (!isNaN(nHex)) {
        return { r: (nHex >> 16) & 255, g: (nHex >> 8) & 255, b: nHex & 255, a: 1 };
      }
    }
    var ctx = getCtx();
    if (!ctx) return null;
    ctx.fillStyle = '#000000';
    ctx.fillStyle = str;
    var norm = ctx.fillStyle;
    if (/^#([0-9a-f]{6})$/i.test(norm)) {
      var n = parseInt(norm.slice(1), 16);
      return { r: (n >> 16) & 255, g: (n >> 8) & 255, b: n & 255, a: 1 };
    }
    var m2 = norm.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/);
    if (!m2) return null;
    var a2 = m2[4] === undefined ? 1 : +m2[4];
    if (a2 < 0.72) return null;
    return { r: +m2[1], g: +m2[2], b: +m2[3], a: a2 };
  }

  function toHex(r, g, b) {
    return '#' + [r, g, b].map(function (v) {
      return Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0');
    }).join('');
  }

  function samplePointColor(x, y, bgCache) {
    var el = document.elementFromPoint(x, y);
    while (el) {
      var bg;
      if (bgCache.has(el)) {
        bg = bgCache.get(el);
      } else {
        bg = parseColor(getComputedStyle(el).backgroundColor);
        bgCache.set(el, bg);
      }
      if (bg) return bg;
      el = el.parentElement;
    }
    return null;
  }

  function sampleStrip(edge) {
    var h = window.innerHeight || document.documentElement.clientHeight || 0;
    var w = window.innerWidth || document.documentElement.clientWidth || 0;
    if (h <= 0 || w <= 0) return null;

    var sampleYs;
    var scrollY = window.scrollY || window.pageYOffset || document.documentElement.scrollTop || 0;
    if (edge === 'bottom') {
      sampleYs = [Math.floor(h * 0.955), Math.floor(h * 0.970), Math.floor(h * 0.985)];
    } else {
      sampleYs = null;
      if (scrollY <= 8) {
        // If top_bar_clearance.js shifted a fixed top bar down, sample THAT bar directly
        // instead of the empty top padding strip behind the browser bar.
        var docEl = document.documentElement;
        var fixedShift = docEl ? parseFloat(docEl.style.getPropertyValue('--serenade-fixed-shift') || '0') : 0;
        if (fixedShift > 0) {
          var shiftedBars = document.querySelectorAll('[data-serenade-fixed-top="1"]');
          for (var si = 0; si < shiftedBars.length; si++) {
            var sr = shiftedBars[si].getBoundingClientRect();
            if (sr.width >= w * 0.55 && sr.height >= 24 && sr.bottom > 0 && sr.top < h) {
              sampleYs = [
                Math.floor(Math.max(0, Math.min(h - 1, sr.top + Math.min(8, sr.height * 0.25)))),
                Math.floor(Math.max(0, Math.min(h - 1, sr.top + sr.height * 0.5))),
                Math.floor(Math.max(0, Math.min(h - 1, sr.bottom - Math.min(8, sr.height * 0.25)))),
              ];
              break;
            }
          }
        }
        if (!sampleYs && docEl && docEl.getAttribute('data-serenade-top-pad') === '1') {
          var flowPad = parseFloat(docEl.style.getPropertyValue('--serenade-flow-pad') || '0');
          if (flowPad > 0) {
            sampleYs = [
              Math.floor(Math.min(h - 1, flowPad + 8)),
              Math.floor(Math.min(h - 1, flowPad + 18)),
              Math.floor(Math.min(h - 1, flowPad + 28)),
            ];
          }
        }
      }
      if (!sampleYs) {
        sampleYs = [Math.floor(h * 0.015), Math.floor(h * 0.030), Math.floor(h * 0.045)];
      }
    }

    var bgCache = new Map();
    var buckets = new Map();
    for (var yi = 0; yi < sampleYs.length; yi++) {
      var y = sampleYs[yi];
      for (var xi = 1; xi <= 5; xi++) {
        var x = Math.floor((w * xi) / 6);
        var c = samplePointColor(x, y, bgCache);
        if (!c) continue;
        // Quantize softly (step 4) so gradients/anti-aliasing merge into the dominant tone.
        var qr = Math.round(c.r / 4) * 4;
        var qg = Math.round(c.g / 4) * 4;
        var qb = Math.round(c.b / 4) * 4;
        var key = qr + ',' + qg + ',' + qb;
        var entry = buckets.get(key);
        if (entry) {
          entry.count += 1;
          entry.r += c.r;
          entry.g += c.g;
          entry.b += c.b;
        } else {
          buckets.set(key, { count: 1, r: c.r, g: c.g, b: c.b });
        }
      }
    }

    var winner = null;
    buckets.forEach(function (entry) {
      if (!winner || entry.count > winner.count) {
        winner = entry;
      }
    });
    if (winner && winner.count > 0) {
      return toHex(winner.r / winner.count, winner.g / winner.count, winner.b / winner.count);
    }
    return null;
  }

  window.__serenadeSampleEdgeColor = function (edge) {
    var targetEdge = edge === 'bottom' ? 'bottom' : (edge === 'top' ? 'top' : (window.__serenadeBarEdge || 'top'));
    window.__serenadeBarEdge = targetEdge;

    // 1. Always prefer the actual dominant color of the nearest 5% viewport strip.
    var stripColor = sampleStrip(targetEdge);
    if (stripColor) return stripColor;

    // 2. Fallback to body / documentElement background color.
    var bodyBg = document.body ? parseColor(getComputedStyle(document.body).backgroundColor) : null;
    if (bodyBg) return toHex(bodyBg.r, bodyBg.g, bodyBg.b);
    var rootBg = document.documentElement ? parseColor(getComputedStyle(document.documentElement).backgroundColor) : null;
    if (rootBg) return toHex(rootBg.r, rootBg.g, rootBg.b);

    // 3. Fallback to theme-color meta only if DOM edge & root backgrounds are transparent.
    var metas = Array.from(document.querySelectorAll('meta[name="theme-color"]'));
    var bestMeta = metas.find(function (m) {
      return m.media && window.matchMedia && window.matchMedia(m.media).matches;
    }) || metas.find(function (m) { return !m.media; }) || metas[0];
    if (bestMeta && bestMeta.content) {
      var mc = parseColor(bestMeta.content.trim());
      if (mc && mc.a > 0.85) return toHex(mc.r, mc.g, mc.b);
    }

    // 4. Neutral tinted fallback (never pure #000000 or #ffffff).
    var rootScheme = document.documentElement ? (getComputedStyle(document.documentElement).colorScheme || '') : '';
    if (rootScheme.includes('dark') && !rootScheme.includes('light')) return '#14151a';
    return '#f2f3f5';
  };

  window.__serenadeSampleTopColor = function () {
    return window.__serenadeSampleEdgeColor(window.__serenadeBarEdge || 'top');
  };
})();
