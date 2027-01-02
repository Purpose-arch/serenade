(function () {
  'use strict';

  var PIP_STYLE_ID = '__serenade_pip_style';
  var PIP_TARGET_ATTR = 'data-serenade-pip-target';
  var PIP_FRAME_ATTR = 'data-serenade-pip-frame';
  var PIP_ANCESTOR_ATTR = 'data-serenade-pip-ancestor';
  var PIP_ACTIVE_ATTR = 'data-serenade-pip-active';
  var PIP_HIDE_ATTR = 'data-serenade-pip-hide';

  var state = window.__serenadePipState || null;
  var SPEED_STEPS = [1, 1.25, 1.5, 2];

  function getBridge() {
    if (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') {
      return window.SerenadeContentBridge;
    }
    if (window.SerenadePageBridge && typeof window.SerenadePageBridge.postMessage === 'function') {
      return window.SerenadePageBridge;
    }
    return null;
  }

  function postBridge(payload) {
    try {
      var bridge = getBridge();
      if (bridge) bridge.postMessage(JSON.stringify(payload));
    } catch (e) {}
  }

  function collectVideos(root, doc, win, out, depth, frameChain, includeShadow) {
    if (!root || !doc || depth > 6) return;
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
        out.push({
          video: el,
          doc: doc,
          win: win,
          frames: frameChain.slice(),
        });
      } else if (el.tagName === 'IFRAME') {
        try {
          if (el.contentDocument && el.contentWindow) {
            var nextChain = frameChain.slice();
            nextChain.push({ el: el, doc: doc, contentDoc: el.contentDocument });
            collectVideos(el.contentDocument, el.contentDocument, el.contentWindow, out, depth + 1, nextChain, includeShadow);
          }
        } catch (e) {
          // Cross-origin iframe: skip safely.
        }
      }
    }
    if (!includeShadow) return;
    var all;
    try {
      all = root.querySelectorAll('*');
    } catch (e) {
      return;
    }
    for (var j = 0; j < all.length; j++) {
      var host = all[j];
      if (host && host.shadowRoot) {
        collectVideos(host.shadowRoot, doc, win, out, depth + 1, frameChain, true);
      }
    }
  }

  function scoreVideo(entry) {
    var v = entry.video;
    if (!v) return -1;
    var hasMedia = !!(
      v.currentSrc ||
      v.src ||
      v.srcObject ||
      v.readyState >= 1 ||
      (v.videoWidth > 0 && v.videoHeight > 0)
    );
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
    collectVideos(document, document, window, candidates, 0, [], true);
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

  function computeSourceRect(entry) {
    try {
      var r = entry.video.getBoundingClientRect();
      var left = r.left;
      var top = r.top;
      var right = r.right;
      var bottom = r.bottom;
      if (entry.frames && entry.frames.length > 0) {
        for (var i = entry.frames.length - 1; i >= 0; i--) {
          var fr = entry.frames[i].el.getBoundingClientRect();
          left += fr.left;
          right += fr.left;
          top += fr.top;
          bottom += fr.top;
        }
      }
      var vw = window.innerWidth || document.documentElement.clientWidth || 1;
      var vh = window.innerHeight || document.documentElement.clientHeight || 1;
      left = Math.max(0, Math.min(vw, left));
      right = Math.max(left, Math.min(vw, right));
      top = Math.max(0, Math.min(vh, top));
      bottom = Math.max(top, Math.min(vh, bottom));
      if (right - left < 8 || bottom - top < 8) return null;
      return {
        left: left / vw,
        top: top / vh,
        right: right / vw,
        bottom: bottom / vh,
      };
    } catch (e) {
      return null;
    }
  }

  function buildPipCss() {
    return (
      'html[' + PIP_ACTIVE_ATTR + '],body[' + PIP_ACTIVE_ATTR + ']{' +
      'overflow:hidden!important;background:#000!important;margin:0!important;padding:0!important;' +
      'border:0!important;width:100%!important;height:100%!important;min-height:100%!important;' +
      'max-width:none!important;max-height:none!important;position:fixed!important;inset:0!important;' +
      'transform:none!important;translate:none!important;scale:none!important;rotate:none!important;' +
      'zoom:1!important;box-sizing:border-box!important;}' +
      '[' + PIP_HIDE_ATTR + ']{visibility:hidden!important;pointer-events:none!important;}' +
      '[' + PIP_ANCESTOR_ATTR + ']{' +
      'transform:none!important;translate:none!important;scale:none!important;rotate:none!important;' +
      'filter:none!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important;' +
      'perspective:none!important;contain:none!important;container-type:normal!important;' +
      'content-visibility:visible!important;clip-path:none!important;clip:auto!important;' +
      'mask:none!important;-webkit-mask:none!important;overflow:visible!important;' +
      'will-change:auto!important;opacity:1!important;visibility:visible!important;' +
      'isolation:auto!important;position:static!important;margin:0!important;padding:0!important;' +
      'border:0!important;width:auto!important;height:auto!important;max-width:none!important;' +
      'max-height:none!important;min-width:0!important;min-height:0!important;' +
      'z-index:2147483646!important;}' +
      'video[' + PIP_TARGET_ATTR + ']{' +
      'position:fixed!important;inset:0!important;top:0!important;left:0!important;' +
      'right:0!important;bottom:0!important;width:100%!important;height:100%!important;' +
      'max-width:none!important;max-height:none!important;min-width:0!important;' +
      'min-height:0!important;margin:0!important;padding:0!important;border:0!important;' +
      'border-radius:0!important;box-sizing:border-box!important;background:#000!important;' +
      'object-fit:contain!important;object-position:center center!important;' +
      'aspect-ratio:auto!important;transform:none!important;translate:none!important;' +
      'scale:none!important;rotate:none!important;clip-path:none!important;clip:auto!important;' +
      'filter:none!important;opacity:1!important;visibility:visible!important;display:block!important;' +
      'z-index:2147483647!important;}' +
      'iframe[' + PIP_FRAME_ATTR + ']{' +
      'position:fixed!important;inset:0!important;top:0!important;left:0!important;' +
      'right:0!important;bottom:0!important;width:100%!important;height:100%!important;' +
      'max-width:none!important;max-height:none!important;min-width:0!important;' +
      'min-height:0!important;margin:0!important;padding:0!important;border:0!important;' +
      'border-radius:0!important;box-sizing:border-box!important;background:#000!important;' +
      'transform:none!important;translate:none!important;scale:none!important;rotate:none!important;' +
      'clip-path:none!important;clip:auto!important;opacity:1!important;visibility:visible!important;' +
      'display:block!important;z-index:2147483647!important;}'
    );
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

  function hideSiblings(el, savedHidden) {
    var body = el && el.ownerDocument ? el.ownerDocument.body : null;
    if (!body) return;
    var children = body.children;
    for (var i = 0; i < children.length; i++) {
      var child = children[i];
      if (!child || child.nodeType !== 1) continue;
      if (
        child === el ||
        child.hasAttribute(PIP_ANCESTOR_ATTR) ||
        child.hasAttribute(PIP_TARGET_ATTR) ||
        child.hasAttribute(PIP_FRAME_ATTR) ||
        child.tagName === 'SCRIPT' ||
        child.tagName === 'STYLE'
      ) {
        continue;
      }
      if (!child.hasAttribute(PIP_HIDE_ATTR)) {
        child.setAttribute(PIP_HIDE_ATTR, '1');
        savedHidden.push(child);
      }
    }
  }

  function promoteAncestors(el, savedAncestors, savedHidden) {
    var ownerDoc = el && el.ownerDocument ? el.ownerDocument : document;
    var cur = el ? (el.parentElement || (el.getRootNode && el.getRootNode().host)) : null;
    while (cur && cur.nodeType === 1) {
      savedAncestors.push({
        el: cur,
        style: cur.getAttribute('style'),
        hadAttr: cur.hasAttribute(PIP_ANCESTOR_ATTR),
      });
      cur.setAttribute(PIP_ANCESTOR_ATTR, '1');
      if (cur === ownerDoc.documentElement || cur === ownerDoc.body) {
        break;
      }
      cur = cur.parentElement || (cur.getRootNode && cur.getRootNode().host);
    }
    if (ownerDoc.documentElement) ownerDoc.documentElement.setAttribute(PIP_ACTIVE_ATTR, '1');
    if (ownerDoc.body) ownerDoc.body.setAttribute(PIP_ACTIVE_ATTR, '1');
    hideSiblings(el, savedHidden);
  }

  function detachObservers() {
    if (!state || !state.video) return;
    try {
      if (state.onVideoUpdate) {
        var evs = ['loadedmetadata', 'resize', 'play', 'pause', 'ratechange', 'ended'];
        for (var i = 0; i < evs.length; i++) {
          state.video.removeEventListener(evs[i], state.onVideoUpdate);
        }
      }
      if (state.resizeObserver) {
        state.resizeObserver.disconnect();
      }
    } catch (e) {}
  }

  function restorePip() {
    if (!state) return;
    detachObservers();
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
      if (state.frames) {
        for (var f = 0; f < state.frames.length; f++) {
          var fr = state.frames[f];
          if (!fr || !fr.el) continue;
          fr.el.removeAttribute(PIP_FRAME_ATTR);
          if (fr.style === null || fr.style === undefined) {
            fr.el.removeAttribute('style');
          } else {
            fr.el.setAttribute('style', fr.style);
          }
        }
      }
      if (state.hidden) {
        for (var h = 0; h < state.hidden.length; h++) {
          var he = state.hidden[h];
          if (he && he.removeAttribute) he.removeAttribute(PIP_HIDE_ATTR);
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
      if (state.docs) {
        for (var d = 0; d < state.docs.length; d++) {
          var doc = state.docs[d];
          if (!doc) continue;
          if (doc.documentElement) doc.documentElement.removeAttribute(PIP_ACTIVE_ATTR);
          if (doc.body) doc.body.removeAttribute(PIP_ACTIVE_ATTR);
          removeStyle(doc);
        }
      }
      removeStyle(document);
      if (
        state.url === location.href &&
        typeof state.scrollX === 'number' &&
        typeof state.scrollY === 'number'
      ) {
        window.scrollTo(state.scrollX, state.scrollY);
      }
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
    var videoDoc = entry.doc || document;
    var frames = entry.frames || [];
    var dims = getDimensions(video);
    var sourceRect = computeSourceRect(entry);

    var savedScrollX = window.scrollX || window.pageXOffset || 0;
    var savedScrollY = window.scrollY || window.pageYOffset || 0;

    var hadDisablePipAttr = video.hasAttribute('disablepictureinpicture');
    try {
      video.removeAttribute('disablepictureinpicture');
      video.disablePictureInPicture = false;
    } catch (e) {}

    var savedAncestors = [];
    var savedHidden = [];
    var savedFrames = [];
    var touchedDocs = [];
    var videoStyle = video.getAttribute('style');
    var css = buildPipCss();

    function trackDoc(d) {
      if (d && touchedDocs.indexOf(d) === -1) touchedDocs.push(d);
    }

    // Reset page scroll before locking fixed 0..100% viewport so WebView never offsets the frame.
    try {
      window.scrollTo(0, 0);
    } catch (e) {}

    video.setAttribute(PIP_TARGET_ATTR, '1');
    promoteAncestors(video, savedAncestors, savedHidden);
    injectStyle(videoDoc, css);
    trackDoc(videoDoc);

    // Promote every intermediate iframe in the chain (handles nested iframe players cleanly).
    for (var i = frames.length - 1; i >= 0; i--) {
      var frEntry = frames[i];
      if (!frEntry || !frEntry.el) continue;
      savedFrames.push({
        el: frEntry.el,
        style: frEntry.el.getAttribute('style'),
      });
      frEntry.el.setAttribute(PIP_FRAME_ATTR, '1');
      promoteAncestors(frEntry.el, savedAncestors, savedHidden);
      injectStyle(frEntry.doc, css);
      trackDoc(frEntry.doc);
    }

    if (touchedDocs.indexOf(document) === -1) {
      injectStyle(document, css);
      trackDoc(document);
    }

    var onVideoUpdate = function () {
      var dNow = getDimensions(video);
      postBridge({
        type: 'pip_state',
        width: dNow.width,
        height: dNow.height,
        playing: !video.paused && !video.ended,
        rate: Number(video.playbackRate || 1),
      });
    };

    var evs = ['loadedmetadata', 'resize', 'play', 'pause', 'ratechange', 'ended'];
    for (var e = 0; e < evs.length; e++) {
      try {
        video.addEventListener(evs[e], onVideoUpdate);
      } catch (err) {}
    }

    var ro = null;
    if (typeof ResizeObserver === 'function') {
      try {
        ro = new ResizeObserver(onVideoUpdate);
        ro.observe(video);
      } catch (err) {}
    }

    state = {
      video: video,
      videoDoc: videoDoc,
      videoStyle: videoStyle,
      hadDisablePipAttr: hadDisablePipAttr,
      frames: savedFrames,
      ancestors: savedAncestors,
      hidden: savedHidden,
      docs: touchedDocs,
      scrollX: savedScrollX,
      scrollY: savedScrollY,
      url: location.href,
      onVideoUpdate: onVideoUpdate,
      resizeObserver: ro,
    };
    window.__serenadePipState = state;

    try {
      if (video.paused && !video.ended && video.readyState >= 2) {
        var p = video.play();
        if (p && typeof p.catch === 'function') p.catch(function () {});
      }
    } catch (err) {}

    return JSON.stringify({
      ok: true,
      width: dims.width,
      height: dims.height,
      playing: !video.paused && !video.ended,
      rate: Number(video.playbackRate || 1),
      sourceRect: sourceRect,
    });
  }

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
    collectVideos(document, document, window, candidates, 0, [], true);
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
    collectVideos(document, document, window, candidates, 0, [], false);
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
  var mediaEvents = ['play', 'playing', 'pause', 'ended', 'emptied', 'volumechange'];
  function notifyMediaState() {
    if (mediaTimer) clearTimeout(mediaTimer);
    mediaTimer = setTimeout(function () {
      mediaTimer = null;
      var active = hasAnyActiveMedia();
      if (active === lastMediaState) return;
      lastMediaState = active;
      postBridge({ type: 'media_state', playing: active });
    }, 180);
  }

  function detachMediaListeners() {
    if (mediaTimer) {
      clearTimeout(mediaTimer);
      mediaTimer = null;
    }
    for (var k = 0; k < mediaEvents.length; k++) {
      document.removeEventListener(mediaEvents[k], notifyMediaState, true);
    }
    window.removeEventListener('pagehide', detachMediaListeners);
    window.__serenadeMediaHookInstalled = false;
  }

  if (!window.__serenadeMediaHookInstalled) {
    try {
      Object.defineProperty(window, '__serenadeMediaHookInstalled', {
        value: true, configurable: true, enumerable: false, writable: true,
      });
    } catch (_) {
      window.__serenadeMediaHookInstalled = true;
    }
    for (var k = 0; k < mediaEvents.length; k++) {
      document.addEventListener(mediaEvents[k], notifyMediaState, true);
    }
    window.addEventListener('pagehide', detachMediaListeners);
  }

  window.__serenadePreparePip = preparePip;
  window.__serenadeRestorePip = restorePip;
  window.__serenadeHasPlayingVideo = hasPlayingVideo;
  window.__serenadePipTogglePlay = pipTogglePlay;
  window.__serenadePipCycleSpeed = pipCycleSpeed;
})();
