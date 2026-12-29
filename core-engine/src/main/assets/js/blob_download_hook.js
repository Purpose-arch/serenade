// Intercepts blob: and data: downloads that WebView's DownloadListener cannot fetch.
(function () {
  if (window.__serenadeBlobHookInstalled) return;
  window.__serenadeBlobHookInstalled = true;

  var MAX_BLOB_BYTES = 48 * 1024 * 1024;

  window.__serenadeFetchBlob = function (blobUrl, suggestedName, mimeType) {
    if (!blobUrl || typeof blobUrl !== 'string') return;
    var name = suggestedName || 'download.bin';
    if (blobUrl.indexOf('data:') === 0) {
      if (blobUrl.length > MAX_BLOB_BYTES * 1.4) return;
      if (window.SerenadeBlobBridge && typeof window.SerenadeBlobBridge.postMessage === 'function') {
        window.SerenadeBlobBridge.postMessage(JSON.stringify({
          name: name,
          mime: mimeType || 'application/octet-stream',
          dataUrl: blobUrl,
        }));
      }
      return;
    }
    fetch(blobUrl)
      .then(function (res) { return res.blob(); })
      .then(function (blob) {
        if (!blob || blob.size > MAX_BLOB_BYTES) return;
        var reader = new FileReader();
        reader.onloadend = function () {
          if (typeof reader.result !== 'string') return;
          if (window.SerenadeBlobBridge && typeof window.SerenadeBlobBridge.postMessage === 'function') {
            window.SerenadeBlobBridge.postMessage(JSON.stringify({
              name: name,
              mime: mimeType || blob.type || 'application/octet-stream',
              dataUrl: reader.result,
            }));
          }
        };
        reader.readAsDataURL(blob);
      })
      .catch(function () {});
  };
})();
