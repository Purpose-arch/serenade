// WORLD_ISOLATED PiP hook — fixes Rutube & custom HTML5 players losing video in Android PiP.
(function () {
  let saved = null;

  function findVideos(root = document) {
    const out = [];
    const list = root.querySelectorAll('video');
    for (let i = 0; i < list.length; i++) out.push(list[i]);
    const all = root.querySelectorAll('*');
    for (let i = 0; i < all.length; i++) {
      if (all[i].shadowRoot) {
        out.push(...findVideos(all[i].shadowRoot));
      }
    }
    return out;
  }

  function pickBestVideo() {
    const vids = findVideos().filter(v => v.readyState >= 1 || v.videoWidth > 0);
    if (!vids.length) return null;
    vids.sort((a, b) => {
      const pa = (!a.paused && !a.ended) ? 1 : 0;
      const pb = (!b.paused && !b.ended) ? 1 : 0;
      if (pa !== pb) return pb - pa;
      const ra = a.getBoundingClientRect();
      const rb = b.getBoundingClientRect();
      return (rb.width * rb.height) - (ra.width * ra.height);
    });
    return vids[0];
  }

  window.__serenadePreparePip = function () {
    const v = pickBestVideo();
    if (!v) return JSON.stringify({ ok: false, reason: 'no_video' });

    v.removeAttribute('disablePictureInPicture');
    v.disablePictureInPicture = false;
    const cl = v.getAttribute('controlsList');
    if (cl) v.setAttribute('controlsList', cl.replace(/\bnopictureinpicture\b/gi, '').trim());

    saved = {
      video: v,
      cssText: v.style.cssText,
      bodyOverflow: document.body ? document.body.style.overflow : '',
      docOverflow: document.documentElement.style.overflow,
    };

    v.style.cssText = [
      'position:fixed!important',
      'inset:0!important',
      'width:100vw!important',
      'height:100vh!important',
      'max-width:100vw!important',
      'max-height:100vh!important',
      'object-fit:contain!important',
      'background:#000!important',
      'z-index:2147483647!important',
      'visibility:visible!important',
      'opacity:1!important',
      'transform:none!important',
    ].join(';');

    if (document.body) document.body.style.overflow = 'hidden';
    document.documentElement.style.overflow = 'hidden';

    const w = v.videoWidth || 16;
    const h = v.videoHeight || 9;
    return JSON.stringify({ ok: true, width: w, height: h });
  };

  window.__serenadeRestorePip = function () {
    if (!saved) return;
    try {
      saved.video.style.cssText = saved.cssText;
      if (document.body) document.body.style.overflow = saved.bodyOverflow;
      document.documentElement.style.overflow = saved.docOverflow;
    } finally {
      saved = null;
    }
  };
})();
