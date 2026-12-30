// Deterministic seed-based fingerprint protection modeled on DuckDuckGo
// fingerprint-protection. Same session/profile seed yields stable per-page
// readbacks so legitimate apps do not break while cross-session tracking fails.
(function (config) {
    'use strict';
    const opts = config || {};
    if (opts.disabled === true) return;
    if (window.__serenadeFpShieldActive) return;
    try {
        Object.defineProperty(window, '__serenadeFpShieldActive', {
            value: true,
            configurable: true,
            enumerable: false,
            writable: false,
        });
    } catch (_) {
        return;
    }

    const seed = (typeof opts.seed === 'number' && Number.isFinite(opts.seed))
        ? (opts.seed >>> 0)
        : 0x5EED1234;

    function hash32(x) {
        let h = (x ^ seed) >>> 0;
        h = Math.imul(h ^ (h >>> 16), 0x85ebca6b) >>> 0;
        h = Math.imul(h ^ (h >>> 13), 0xc2b2ae35) >>> 0;
        return (h ^ (h >>> 16)) >>> 0;
    }

    function nudgeChannel(val, idx) {
        const bit = hash32(idx) & 1;
        return bit === 0 ? val : (val > 0 ? val - 1 : val + 1);
    }

    // 1. Canvas getImageData subtle deterministic perturbation
    if (typeof CanvasRenderingContext2D !== 'undefined' && opts.canvas !== false) {
        const origGetImageData = CanvasRenderingContext2D.prototype.getImageData;
        if (typeof origGetImageData === 'function') {
            CanvasRenderingContext2D.prototype.getImageData = function (sx, sy, sw, sh) {
                const img = origGetImageData.call(this, sx, sy, sw, sh);
                const data = img && img.data;
                if (data && data.length >= 16) {
                    const stride = Math.max(4, Math.floor(data.length / 64) & ~3);
                    for (let i = 0; i < data.length; i += stride) {
                        data[i] = nudgeChannel(data[i], i);
                    }
                }
                return img;
            };
        }
    }

    // 2. WebGL unmasked vendor/renderer spoofing
    if (opts.webgl !== false) {
        const patchWebGL = function (proto) {
            if (!proto || typeof proto.getParameter !== 'function') return;
            const origGetParam = proto.getParameter;
            proto.getParameter = function (param) {
                // UNMASKED_VENDOR_WEBGL (0x9245), UNMASKED_RENDERER_WEBGL (0x9246)
                if (param === 0x9245) return 'Generic GPU Vendor';
                if (param === 0x9246) return 'Generic Mobile GPU';
                return origGetParam.call(this, param);
            };
        };
        if (typeof WebGLRenderingContext !== 'undefined') patchWebGL(WebGLRenderingContext.prototype);
        if (typeof WebGL2RenderingContext !== 'undefined') patchWebGL(WebGL2RenderingContext.prototype);
    }

    // 3. Hardware signals normalization
    if (opts.hardware !== false && typeof navigator !== 'undefined') {
        const bucketMemory = function (v) { return (typeof v === 'number' && v >= 8) ? 8 : 4; };
        const bucketCores = function (v) { return (typeof v === 'number' && v >= 8) ? 8 : 4; };
        try {
            if ('deviceMemory' in navigator) {
                Object.defineProperty(navigator, 'deviceMemory', {
                    get: function () { return bucketMemory(4); },
                    configurable: true,
                });
            }
            if ('hardwareConcurrency' in navigator) {
                Object.defineProperty(navigator, 'hardwareConcurrency', {
                    get: function () { return bucketCores(4); },
                    configurable: true,
                });
            }
        } catch (_) {}
    }

    // 4. AudioContext getChannelData subtle deterministic offset
    if (opts.audio !== false && typeof AudioBuffer !== 'undefined') {
        const origChannelData = AudioBuffer.prototype.getChannelData;
        if (typeof origChannelData === 'function') {
            AudioBuffer.prototype.getChannelData = function (channel) {
                const buf = origChannelData.call(this, channel);
                if (buf && buf.length > 0) {
                    const step = Math.max(1, Math.floor(buf.length / 32));
                    const delta = ((hash32(channel + 17) % 3) - 1) * 1e-7;
                    for (let i = 0; i < buf.length; i += step) {
                        buf[i] += delta;
                    }
                }
                return buf;
            };
        }
    }
})(window.__serenadeFpConfig);
