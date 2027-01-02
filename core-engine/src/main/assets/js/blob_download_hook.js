// Intercepts blob: and data: downloads that WebView's DownloadListener cannot fetch.
// Uses single-frame delivery for small payloads and chunked streaming for larger blobs
// so downloads stay well under ContentBridge's 64 KiB UTF-8 per-message limit.
(function () {
  if (window.__serenadeBlobHookInstalled) return;
  try {
    Object.defineProperty(window, '__serenadeBlobHookInstalled', {
      value: true, configurable: true, enumerable: false, writable: false,
    });
  } catch (_) {
    window.__serenadeBlobHookInstalled = true;
  }

  var MAX_BLOB_BYTES = 48 * 1024 * 1024;
  var MAX_DATA_URL_CHARS = Math.floor(MAX_BLOB_BYTES * 1.4);
  var MAX_SINGLE_PAYLOAD_BYTES = 56 * 1024;
  var CHUNK_CHARS = 48 * 1024;
  var transferSeq = 0;

  function sendRaw(obj) {
    var payload = JSON.stringify(obj);
    if (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') {
      window.SerenadeContentBridge.postMessage(payload);
      return true;
    }
    if (window.SerenadeBlobBridge && typeof window.SerenadeBlobBridge.postMessage === 'function') {
      window.SerenadeBlobBridge.postMessage(payload);
      return true;
    }
    return false;
  }

  function postBlob(name, mime, dataUrl) {
    var single = JSON.stringify({
      type: 'blob_download',
      name: name,
      mime: mime,
      dataUrl: dataUrl,
    });
    if (single.length <= MAX_SINGLE_PAYLOAD_BYTES) {
      sendRaw({
        type: 'blob_download',
        name: name,
        mime: mime,
        dataUrl: dataUrl,
      });
      return;
    }

    var marker = 'base64,';
    var idx = dataUrl.indexOf(marker);
    if (idx === -1) return;
    var prefix = dataUrl.slice(0, idx + marker.length);
    var body = dataUrl.slice(idx + marker.length);
    if (!body || dataUrl.length > MAX_DATA_URL_CHARS) return;

    var transferId = 'b_' + Date.now() + '_' + (++transferSeq);
    var totalChunks = Math.ceil(body.length / CHUNK_CHARS);
    if (!sendRaw({
      type: 'blob_download_start',
      transferId: transferId,
      name: name,
      mime: mime,
      totalChunks: totalChunks,
      prefix: prefix,
    })) {
      return;
    }

    var chunkIndex = 0;
    function pumpNext() {
      var batchEnd = Math.min(chunkIndex + 4, totalChunks);
      while (chunkIndex < batchEnd) {
        var start = chunkIndex * CHUNK_CHARS;
        var chunk = body.slice(start, start + CHUNK_CHARS);
        sendRaw({
          type: 'blob_download_chunk',
          transferId: transferId,
          index: chunkIndex,
          chunk: chunk,
        });
        chunkIndex++;
      }
      if (chunkIndex < totalChunks) {
        setTimeout(pumpNext, 25);
      } else {
        sendRaw({
          type: 'blob_download_end',
          transferId: transferId,
        });
      }
    }
    pumpNext();
  }

  var fetchBlobFn = function (blobUrl, suggestedName, mimeType) {
    if (!blobUrl || typeof blobUrl !== 'string') return;
    var name = suggestedName || 'download.bin';
    if (blobUrl.indexOf('data:') === 0) {
      if (blobUrl.length > MAX_DATA_URL_CHARS) return;
      postBlob(name, mimeType || 'application/octet-stream', blobUrl);
      return;
    }
    fetch(blobUrl)
      .then(function (res) {
        if (!res || !res.ok) throw new Error('HTTP error');
        return res.blob();
      })
      .then(function (blob) {
        if (!blob || blob.size > MAX_BLOB_BYTES) return;
        var reader = new FileReader();
        reader.onloadend = function () {
          if (typeof reader.result !== 'string') return;
          postBlob(name, mimeType || blob.type || 'application/octet-stream', reader.result);
        };
        reader.readAsDataURL(blob);
      })
      .catch(function () {});
  };

  try {
    Object.defineProperty(window, '__serenadeFetchBlob', {
      value: fetchBlobFn, configurable: true, enumerable: false, writable: false,
    });
  } catch (_) {
    window.__serenadeFetchBlob = fetchBlobFn;
  }
})();
