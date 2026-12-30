(function () {
  'use strict';

  var PIP_STYLE_ID = '__serenade_pip_style';
  var PIP_TARGET_ATTR = 'data-serenade-pip-target';
  var PIP_FRAME_ATTR = 'data-serenade-pip-frame';
  var PIP_ANCESTOR_ATTR = 'data-serenade-pip-ancestor';

  var state = window.__serenadePipState || null;

  function collectVideos(root, doc, win, out, depth, parentFrame) {
    if (!root || !doc || depth > 4) return;
    var nodes;
    try {
      nodes = root.querySelectorAll('video, iframe');
    } catch (e) {
      return;
    }
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (!el || !el.tagName) continue;
      if (el.tagName === 'VIDEO') {
        out.push({ video: el, doc: doc, win: win, frame: parentFrame || null });
      } else if (el.tagName === 'IFRAME') {
        try {
          if (el.contentDocument && el.contentWindow) {
            collectVideos(el.contentDocument, el.contentDocument, el.contentWindow, out, depth + 1, el);
          }
        } catch (e) {
          // Cross-origin iframe: skip safely.
        }
      }
    }
    var all;
    try {
      all = root.querySelectorAll('*');
    } catch (e) {
      return;
    }
    for (var j = 0; j < all.length; j++) {
      var host = all[j];
      if (host && host.shadowRoot) {
        collectVideos(host.shadowRoot, doc, win, out, depth + 1, parentFrame || null);
      }
    }
  }

  function scoreVideo(entry) {
    var v = entry.video;
    if (!v) return -1;
    var hasMedia = !!(v.currentSrc || v.src || (v.readyState >= 1) || (v.videoWidth > 0 && v.videoHeight > 0));
    var playing = !v.paused && !v.ended && v.readyState >= 2;
    var rect = { width: 0, height: 0 };
    try {
      rect = v.getBoundingClientRect() || rect;
    } catch (e) {}
    var area = Math.max(0, rect.width) * Math.max(0, rect.height);
    if (!hasMedia && area < 1000) return -1;

    var score = 0;
    if (playing) score += 1000000;
    else if (!v.ended && v.readyState >= 2) score += 200000;
    else if (hasMedia) score += 50000;

    if (v.videoWidth > 0 && v.videoHeight > 0) score += 100000;
    score += Math.min(area, 500000);
    if (v.muted && !playing) score -= 50000;
    if (v.loop && v.muted && rect.width > 0 && rect.width < 120) score -= 120000;
    return score;
  }

  function findBestVideo() {
    var candidates = [];
    collectVideos(document, document, window, candidates, 0, null);
    var best = null;
    var bestScore = -1;
    for (var i = 0; i < candidates.length; i++) {
      var s = scoreVideo(candidates[i]);
      if (s > bestScore) {
        bestScore = s;
        best = candidates[i];
      }
    }
    return best;
  }

  function getDimensions(video) {
    var w = video.videoWidth || 0;
    var h = video.videoHeight || 0;
    if (w <= 0 || h <= 0) {
      try {
        var r = video.getBoundingClientRect();
        if (r && r.width > 0 && r.height > 0) {
          w = Math.round(r.width);
          h = Math.round(r.height);
        }
      } catch (e) {}
    }
    if (w <= 0 || h <= 0) {
      w = 16;
      h = 9;
    }
    return { width: w, height: h };
  }

  function injectStyle(doc, css) {
    if (!doc || (!doc.head && !doc.documentElement)) return;
    var existing = doc.getElementById(PIP_STYLE_ID);
    if (existing) existing.remove();
    var style = doc.createElement('style');
    style.id = PIP_STYLE_ID;
    style.textContent = css;
    (doc.head || doc.documentElement).appendChild(style);
  }

  function removeStyle(doc) {
    if (!doc) return;
    try {
      var existing = doc.getElementById(PIP_STYLE_ID);
      if (existing) existing.remove();
    } catch (e) {}
  }

  function promoteAncestors(el, savedAncestors) {
    var cur = el ? (el.parentElement || (el.getRootNode && el.getRootNode().host)) : null;
    while (cur && cur.nodeType === 1) {
      savedAncestors.push({
        el: cur,
        style: cur.getAttribute('style'),
        hadAttr: cur.hasAttribute(PIP_ANCESTOR_ATTR),
      });
      cur.setAttribute(PIP_ANCESTOR_ATTR, '1');
      if (cur === el.ownerDocument.documentElement || cur === el.ownerDocument.body) {
        break;
      }
      cur = cur.parentElement || (cur.getRootNode && cur.getRootNode().host);
    }
  }

  function restorePip() {
    if (!state) return;
    try {
      if (state.video) {
        state.video.removeAttribute(PIP_TARGET_ATTR);
        if (state.videoStyle === null || state.videoStyle === undefined) {
          state.video.removeAttribute('style');
        } else {
          state.video.setAttribute('style', state.videoStyle);
        }
        if (state.hadDisablePipAttr) {
          state.video.setAttribute('disablepictureinpicture', '');
        }
      }
      if (state.frame) {
        state.frame.removeAttribute(PIP_FRAME_ATTR);
        if (state.frameStyle === null || state.frameStyle === undefined) {
          state.frame.removeAttribute('style');
        } else {
          state.frame.setAttribute('style', state.frameStyle);
        }
      }
      if (state.ancestors) {
        for (var i = 0; i < state.ancestors.length; i++) {
          var a = state.ancestors[i];
          if (!a || !a.el) continue;
          if (!a.hadAttr) a.el.removeAttribute(PIP_ANCESTOR_ATTR);
          if (a.style === null || a.style === undefined) {
            a.el.removeAttribute('style');
          } else {
            a.el.setAttribute('style', a.style);
          }
        }
      }
      if (state.videoDoc) removeStyle(state.videoDoc);
      removeStyle(document);
    } catch (e) {}
    state = null;
    window.__serenadePipState = null;
  }

  function preparePip() {
    restorePip();
    var entry = findBestVideo();
    if (!entry || !entry.video) {
      return JSON.stringify({ ok: false, reason: 'no_video' });
    }

    var video = entry.video;
    var doc = entry.doc || document;
    var frame = entry.frame || null;
    var dims = getDimensions(video);

    var hadDisablePipAttr = video.hasAttribute('disablepictureinpicture');
    try {
      video.removeAttribute('disablepictureinpicture');
      video.disablePictureInPicture = false;
    } catch (e) {}

    var savedAncestors = [];
    var videoStyle = video.getAttribute('style');
    var frameStyle = frame ? frame.getAttribute('style') : null;

    var css =
      'html[' + PIP_ANCESTOR_ATTR + '],body[' + PIP_ANCESTOR_ATTR + ']{' +
      'overflow:hidden!important;background:#000!important;margin:0!important;padding:0!important;}' +
      '[' + PIP_ANCESTOR_ATTR + ']{' +
      'transform:none!important;filter:none!important;perspective:none!important;' +
      'contain:none!important;clip-path:none!important;clip:auto!important;' +
      'mask:none!important;-webkit-mask:none!important;overflow:visible!important;' +
      'will-change:auto!important;opacity:1!important;visibility:visible!important;' +
      'z-index:2147483646!important;}' +
      'video[' + PIP_TARGET_ATTR + ']{' +
      'position:fixed!important;inset:0!important;top:0!important;left:0!important;' +
      'right:0!important;bottom:0!important;width:100vw!important;height:100vh!important;' +
      'max-width:100vw!important;max-height:100vh!important;min-width:100vw!important;' +
      'min-height:100vh!important;margin:0!important;padding:0!important;' +
      'background:#000!important;object-fit:contain!important;transform:none!important;' +
      'opacity:1!important;visibility:visible!important;display:block!important;' +
      'z-index:2147483647!important;}' +
      'iframe[' + PIP_FRAME_ATTR + ']{' +
      'position:fixed!important;inset:0!important;top:0!important;left:0!important;' +
      'width:100vw!important;height:100vh!important;margin:0!important;padding:0!important;' +
      'border:0!important;background:#000!important;z-index:2147483647!important;' +
      'transform:none!important;opacity:1!important;visibility:visible!important;}';

    video.setAttribute(PIP_TARGET_ATTR, '1');
    promoteAncestors(video, savedAncestors);
    injectStyle(doc, css);

    if (frame) {
      frame.setAttribute(PIP_FRAME_ATTR, '1');
      promoteAncestors(frame, savedAncestors);
      injectStyle(document, css);
    }

    state = {
      video: video,
      videoDoc: doc,
      videoStyle: videoStyle,
      hadDisablePipAttr: hadDisablePipAttr,
      frame: frame,
      frameStyle: frameStyle,
      ancestors: savedAncestors,
    };
    window.__serenadePipState = state;

    try {
      if (video.paused && !video.ended && video.readyState >= 2) {
        var p = video.play();
        if (p && typeof p.catch === 'function') p.catch(function () {});
      }
    } catch (e) {}

    return JSON.stringify({
      ok: true,
      width: dims.width,
      height: dims.height,
      playing: !video.paused && !video.ended,
      rate: Number(video.playbackRate || 1),
    });
  }

  var SPEED_STEPS = [1, 1.25, 1.5, 2];

  function getActivePipVideo() {
    if (state && state.video) return state.video;
    var best = findBestVideo();
    return best ? best.video : null;
  }

  function pipTogglePlay() {
    var v = getActivePipVideo();
    if (!v) return JSON.stringify({ ok: false, playing: false, rate: 1 });
    try {
      if (v.paused || v.ended) {
        var p = v.play();
        if (p && typeof p.catch === 'function') p.catch(function () {});
        return JSON.stringify({ ok: true, playing: true, rate: Number(v.playbackRate || 1) });
      } else {
        v.pause();
        return JSON.stringify({ ok: true, playing: false, rate: Number(v.playbackRate || 1) });
      }
    } catch (e) {
      return JSON.stringify({ ok: false, playing: !v.paused, rate: Number(v.playbackRate || 1) });
    }
  }

  function pipCycleSpeed() {
    var v = getActivePipVideo();
    if (!v) return JSON.stringify({ ok: false, playing: false, rate: 1 });
    var cur = Number(v.playbackRate || 1);
    var nextIdx = 0;
    for (var i = 0; i < SPEED_STEPS.length; i++) {
      if (Math.abs(cur - SPEED_STEPS[i]) < 0.05) {
        nextIdx = (i + 1) % SPEED_STEPS.length;
        break;
      }
      if (cur < SPEED_STEPS[i]) {
        nextIdx = i;
        break;
      }
    }
    var next = SPEED_STEPS[nextIdx];
    try {
      v.playbackRate = next;
    } catch (e) {}
    return JSON.stringify({ ok: true, playing: !v.paused && !v.ended, rate: Number(v.playbackRate || next) });
  }

  function hasPlayingVideo() {
    var candidates = [];
    collectVideos(document, document, window, candidates, 0, null);
    for (var i = 0; i < candidates.length; i++) {
      var v = candidates[i].video;
      if (v && !v.paused && !v.ended && v.readyState >= 2) {
        var dims = getDimensions(v);
        return JSON.stringify({ playing: true, width: dims.width, height: dims.height });
      }
    }
    return JSON.stringify({ playing: false, width: 16, height: 9 });
  }

  function hasAnyActiveMedia() {
    var candidates = [];
    collectVideos(document, document, window, candidates, 0, null);
    for (var i = 0; i < candidates.length; i++) {
      var v = candidates[i].video;
      if (v && !v.paused && !v.ended && !v.muted && v.readyState >= 2) return true;
    }
    var audios;
    try {
      audios = document.querySelectorAll('audio');
    } catch (e) {
      audios = [];
    }
    for (var j = 0; j < audios.length; j++) {
      var a = audios[j];
      if (a && !a.paused && !a.ended && !a.muted && a.readyState >= 2) return true;
    }
    return false;
  }

  var lastMediaState = null;
  var mediaTimer = null;
  function notifyMediaState() {
    if (mediaTimer) clearTimeout(mediaTimer);
    mediaTimer = setTimeout(function () {
      mediaTimer = null;
      var active = hasAnyActiveMedia();
      if (active === lastMediaState) return;
      lastMediaState = active;
      try {
        var __sb = (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') ? window.SerenadeContentBridge : window.SerenadePageBridge; if (__sb && typeof __sb.postMessage === 'function') {
          __sb.postMessage(JSON.stringify({ type: 'media_state', playing: active }));
        }
      } catch (e) {}
    }, 180);
  }

  if (!window.__serenadeMediaHookInstalled) {
    window.__serenadeMediaHookInstalled = true;
    var events = ['play', 'playing', 'pause', 'ended', 'emptied', 'volumechange'];
    for (var k = 0; k < events.length; k++) {
      document.addEventListener(events[k], notifyMediaState, true);
    }
  }

  window.__serenadePreparePip = preparePip;
  window.__serenadeRestorePip = restorePip;
  window.__serenadeHasPlayingVideo = hasPlayingVideo;
  window.__serenadePipTogglePlay = pipTogglePlay;
  window.__serenadePipCycleSpeed = pipCycleSpeed;
})();
