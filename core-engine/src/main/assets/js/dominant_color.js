(function () {
  function parseColor(str) {
    if (!str) return null;
    const canvas = document.createElement('canvas');
    canvas.width = 1;
    canvas.height = 1;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#000000';
    ctx.fillStyle = str;
    const norm = ctx.fillStyle;
    if (/^#([0-9a-f]{6})$/i.test(norm)) {
      const n = parseInt(norm.slice(1), 16);
      return { r: (n >> 16) & 255, g: (n >> 8) & 255, b: n & 255, a: 1 };
    }
    const m = norm.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/);
    if (!m) return null;
    return { r: +m[1], g: +m[2], b: +m[3], a: m[4] === undefined ? 1 : +m[4] };
  }

  function hex(c) {
    return '#' + [c.r, c.g, c.b].map(v => v.toString(16).padStart(2, '0')).join('');
  }

  window.__serenadeSampleTopColor = function () {
    const metas = Array.from(document.querySelectorAll('meta[name="theme-color"]'));
    const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
    const bestMeta = metas.find(m => m.media && window.matchMedia(m.media).matches)
      || metas.find(m => !m.media)
      || metas[0];
    if (bestMeta && bestMeta.content) {
      const c = parseColor(bestMeta.content.trim());
      if (c && c.a > 0.85) return hex(c);
    }

    const buckets = new Map();
    const y = 6;
    for (let i = 1; i <= 7; i++) {
      const x = Math.floor((window.innerWidth * i) / 8);
      let el = document.elementFromPoint(x, y);
      while (el) {
        const bg = parseColor(getComputedStyle(el).backgroundColor);
        if (bg && bg.a > 0.75) {
          const k = hex(bg);
          buckets.set(k, (buckets.get(k) || 0) + 1);
          break;
        }
        el = el.parentElement;
      }
    }
    let winner = null;
    let max = 0;
    for (const [k, count] of buckets) {
      if (count > max) {
        max = count;
        winner = k;
      }
    }
    return winner || (prefersDark ? '#000000' : '#f5f5f5');
  };
})();
