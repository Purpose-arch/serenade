(function () {
    'use strict';
    var FLAG = '__serenadeWebRtcGuard';
    if (window[FLAG]) return;
    try {
        Object.defineProperty(window, FLAG, {
            value: true,
            configurable: true,
            enumerable: false,
            writable: false
        });
    } catch (_) {
        return;
    }

    try {
        var Native = window.RTCPeerConnection || window.webkitRTCPeerConnection;
        if (!Native) return;
        var Wrapped = function (config, constraints) {
            var safe = Object.assign({}, config || {});
            safe.iceTransportPolicy = 'relay';
            return new Native(safe, constraints);
        };
        Wrapped.prototype = Native.prototype;
        if (typeof Native.generateCertificate === 'function') {
            Wrapped.generateCertificate = Native.generateCertificate.bind(Native);
        }
        Object.defineProperty(window, 'RTCPeerConnection', {
            value: Wrapped,
            configurable: true,
            enumerable: false,
            writable: true
        });
        if (window.webkitRTCPeerConnection) {
            Object.defineProperty(window, 'webkitRTCPeerConnection', {
                value: Wrapped,
                configurable: true,
                enumerable: false,
                writable: true
            });
        }
    } catch (_) {}
})();
