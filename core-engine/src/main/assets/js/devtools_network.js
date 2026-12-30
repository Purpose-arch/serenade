(function () {
  'use strict';
  var FLAG = '__serenadeDevToolsNet';
  if (window[FLAG] || typeof PerformanceObserver !== 'function') return;
  try {
    Object.defineProperty(window, FLAG, { value: true, configurable: true, enumerable: false, writable: false });
  } catch (_) { return; }

  var TYPES = {
    script: 'script',
    css: 'stylesheet',
    link: 'stylesheet',
    img: 'image',
    image: 'image',
    fetch: 'xhr',
    xmlhttprequest: 'xhr',
    iframe: 'frame',
    frame: 'frame',
    audio: 'media',
    video: 'media',
    track: 'media',
    beacon: 'beacon',
    navigation: 'document',
  };

  var entries = [];
  var MAX_ENTRIES = 500;

  function report(entry) {
    try {
      var transfer = entry.transferSize || 0;
      var decoded = entry.decodedBodySize || 0;
      var size = transfer > 0 ? transfer : (decoded > 0 ? decoded : -1);
      var type = entry.entryType === 'navigation' ? 'document' : (TYPES[entry.initiatorType] || 'other');
      if (entries.length >= MAX_ENTRIES) entries.shift();
      entries.push({
        url: entry.name || '',
        type: type,
        status: entry.responseStatus || 0,
        size: size,
        durationMs: Math.round((entry.duration || 0) * 10) / 10,
        fromCache: transfer === 0 && decoded > 0,
      });
    } catch (_) {}
  }

  ['resource', 'navigation'].forEach(function (kind) {
    try {
      new PerformanceObserver(function (list) {
        list.getEntries().forEach(report);
      }).observe({ type: kind, buffered: true });
    } catch (_) {}
  });

  try {
    Object.defineProperty(window, '__serenadeGetNetworkLog', {
      value: function () { return JSON.stringify(entries); },
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {}
})();
