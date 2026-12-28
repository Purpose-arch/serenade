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
    var ctx = getCtx();
    if (!ctx) return null;
    ctx.fillStyle = '#000000';
    ctx.fillStyle = str;
    var norm = ctx.fillStyle;
    if (/^#([0-9a-f]{6})$/i.test(norm)) {
      var n = parseInt(norm.slice(1), 16);
      return { r: (n >> 16) & 255, g: (n >> 8) & 255, b: n & 255, a: 1 };
    }
    var m = norm.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/);
    if (!m) return null;
    var a = m[4] === undefined ? 1 : +m[4];
    if (a < 0.72) return null;
    return { r: +m[1], g: +m[2], b: +m[3], a: a };
  }

  function toHex(r, g, b) {
    return '#' + [r, g, b].map(function (v) {
      return Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0');
    }).join('');
  }

  function samplePointColor(x, y) {
    var el = document.elementFromPoint(x, y);
    while (el) {
      var bg = parseColor(getComputedStyle(el).backgroundColor);
      if (bg) return bg;
      el = el.parentElement;
    }
    return null;
  }

  function sampleStrip(edge) {
    var h = window.innerHeight || document.documentElement.clientHeight || 0;
    var w = window.innerWidth || document.documentElement.clientWidth || 0;
    if (h <= 0 || w <= 0) return null;

    // Sample the nearest 5% strip of the viewport adjacent to the bar.
    var yRatios = edge === 'bottom'
      ? [0.955, 0.970, 0.985]
      : [0.015, 0.030, 0.045];

    var buckets = new Map();
    for (var yi = 0; yi < yRatios.length; yi++) {
      var y = Math.floor(h * yRatios[yi]);
      for (var xi = 1; xi <= 9; xi++) {
        var x = Math.floor((w * xi) / 10);
        var c = samplePointColor(x, y);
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
