(function () {
  var GUARD = '__serenadeAudioOnly';
  if (window[GUARD]) return;
  try {
    Object.defineProperty(window, GUARD, {
      value: true,
      configurable: true,
      enumerable: false,
      writable: false,
    });
  } catch (_) {}

  var styleId = '__serenade_audio_only_css';
  if (document.getElementById(styleId)) return;
  var style = document.createElement('style');
  style.id = styleId;
  style.textContent = [
    'video { opacity: 0 !important; }',
    'video::cue { background-color: #fff !important; color: #000 !important; }',
  ].join('\n');
  (document.head || document.documentElement).appendChild(style);
})();
