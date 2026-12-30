// Procedural filter preview API modeled on uBlock picker.js (ProceduralFiltererAPI).
// Evaluates candidate CSS + basic procedural filters (:has-text, :min-text-length)
// and highlights or temporarily hides matching nodes with clean rollback.
(function () {
    'use strict';
    const PREVIEW_ATTR = 'data-serenade-proc-preview';
    const STYLE_ID = 'serenade-proc-preview-style';

    function ensureStyle() {
        let style = document.getElementById(STYLE_ID);
        if (!style) {
            style = document.createElement('style');
            style.id = STYLE_ID;
            style.textContent =
                '[' + PREVIEW_ATTR + '="hide"]{display:none!important;}' +
                '[' + PREVIEW_ATTR + '="highlight"]{outline:2px dashed #ef4444!important;outline-offset:-1px!important;background-color:rgba(239,68,68,0.12)!important;}';
            (document.head || document.documentElement).appendChild(style);
        }
        return style;
    }

    function clear() {
        const nodes = document.querySelectorAll('[' + PREVIEW_ATTR + ']');
        for (let i = 0; i < nodes.length; i++) {
            nodes[i].removeAttribute(PREVIEW_ATTR);
        }
    }

    function matchProcedural(rawSelector) {
        if (!rawSelector || typeof rawSelector !== 'string') return [];
        const hasTextMatch = rawSelector.match(/^(.*):has-text\((.+)\)\s*$/i);
        if (hasTextMatch) {
            const base = (hasTextMatch[1] || '*').trim() || '*';
            const needle = hasTextMatch[2].replace(/^['"]|['"]$/g, '').toLowerCase();
            try {
                const els = document.querySelectorAll(base);
                const matched = [];
                for (let i = 0; i < els.length; i++) {
                    const txt = (els[i].textContent || '').toLowerCase();
                    if (txt.includes(needle)) matched.push(els[i]);
                }
                return matched;
            } catch (_) {
                return [];
            }
        }
        const minLenMatch = rawSelector.match(/^(.*):min-text-length\((\d+)\)\s*$/i);
        if (minLenMatch) {
            const base = (minLenMatch[1] || '*').trim() || '*';
            const minLen = parseInt(minLenMatch[2], 10);
            try {
                const els = document.querySelectorAll(base);
                const matched = [];
                for (let i = 0; i < els.length; i++) {
                    if ((els[i].textContent || '').trim().length >= minLen) matched.push(els[i]);
                }
                return matched;
            } catch (_) {
                return [];
            }
        }
        try {
            return Array.prototype.slice.call(document.querySelectorAll(rawSelector));
        } catch (_) {
            return [];
        }
    }

    function preview(selector, mode) {
        clear();
        ensureStyle();
        const action = mode === 'hide' ? 'hide' : 'highlight';
        const matched = matchProcedural(selector);
        for (let i = 0; i < matched.length; i++) {
            matched[i].setAttribute(PREVIEW_ATTR, action);
        }
        return matched.length;
    }

    const api = { preview: preview, clear: clear, count: function (s) { return matchProcedural(s).length; } };
    try {
        Object.defineProperty(window, '__serenadeProceduralPreview', {
            value: api,
            configurable: true,
            enumerable: false,
            writable: false,
        });
    } catch (_) {}
})();
