// Intercepts blob: and data: downloads that WebView's DownloadListener cannot fetch.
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

  function postBlob(name, mime, dataUrl) {
    var payload = JSON.stringify({
      type: 'blob_download',
      name: name,
      mime: mime,
      dataUrl: dataUrl,
    });
    if (window.SerenadeContentBridge && typeof window.SerenadeContentBridge.postMessage === 'function') {
      window.SerenadeContentBridge.postMessage(payload);
    } else if (window.SerenadeBlobBridge && typeof window.SerenadeBlobBridge.postMessage === 'function') {
      window.SerenadeBlobBridge.postMessage(payload);
    }
  }

  window.__serenadeFetchBlob = function (blobUrl, suggestedName, mimeType) {
    if (!blobUrl || typeof blobUrl !== 'string') return;
    var name = suggestedName || 'download.bin';
    if (blobUrl.indexOf('data:') === 0) {
      if (blobUrl.length > MAX_BLOB_BYTES * 1.4) return;
      postBlob(name, mimeType || 'application/octet-stream', blobUrl);
      return;
    }
    fetch(blobUrl)
      .then(function (res) { return res.blob(); })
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
})();
