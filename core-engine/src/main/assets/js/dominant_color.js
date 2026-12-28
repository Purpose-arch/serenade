(function () {
  function parseColor(str) {
    if (!str || str === 'transparent' || str === 'rgba(0, 0, 0, 0)') return null;
    const canvas = document.createElement('canvas');
    canvas.width = 1;
    canvas.height = 1;
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;
    ctx.fillStyle = '#000000';
    ctx.fillStyle = str;
    const norm = ctx.fillStyle;
    if (/^#([0-9a-f]{6})$/i.test(norm)) {
      const n = parseInt(norm.slice(1), 16);
      return { r: (n >> 16) & 255, g: (n >> 8) & 255, b: n & 255, a: 1 };
    }
    const m = norm.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/);
    if (!m) return null;
    const a = m[4] === undefined ? 1 : +m[4];
    if (a < 0.75) return null;
    return { r: +m[1], g: +m[2], b: +m[3], a: a };
  }

  function hex(c) {
    return '#' + [c.r, c.g, c.b].map(v => v.toString(16).padStart(2, '0')).join('');
  }

  window.__serenadeSampleTopColor = function () {
    const metas = Array.from(document.querySelectorAll('meta[name="theme-color"]'));
    const bestMeta = metas.find(m => m.media && window.matchMedia && window.matchMedia(m.media).matches)
      || metas.find(m => !m.media)
      || metas[0];
    if (bestMeta && bestMeta.content) {
      const c = parseColor(bestMeta.content.trim());
      if (c && c.a > 0.85) return hex(c);
    }

    const buckets = new Map();
    const ys = [4, 12];
    for (let yi = 0; yi < ys.length; yi++) {
      const y = ys[yi];
      for (let i = 1; i <= 7; i++) {
        const x = Math.floor((window.innerWidth * i) / 8);
        let el = document.elementFromPoint(x, y);
        while (el) {
          const bg = parseColor(getComputedStyle(el).backgroundColor);
          if (bg) {
            const k = hex(bg);
            buckets.set(k, (buckets.get(k) || 0) + 1);
            break;
          }
          el = el.parentElement;
        }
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
    if (winner) return winner;

    const bodyBg = document.body ? parseColor(getComputedStyle(document.body).backgroundColor) : null;
    if (bodyBg) return hex(bodyBg);
    const rootBg = document.documentElement ? parseColor(getComputedStyle(document.documentElement).backgroundColor) : null;
    if (rootBg) return hex(rootBg);

    const rootScheme = document.documentElement ? (getComputedStyle(document.documentElement).colorScheme || '') : '';
    if (rootScheme.includes('dark') && !rootScheme.includes('light')) return '#121214';
    return '#ffffff';
  };
})();
