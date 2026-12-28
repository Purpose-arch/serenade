// Intercepts blob: and data: downloads that WebView's DownloadListener cannot fetch.
(function () {
  if (window.__serenadeBlobHookInstalled) return;
  window.__serenadeBlobHookInstalled = true;

  window.__serenadeFetchBlob = function (blobUrl, suggestedName, mimeType) {
    fetch(blobUrl)
      .then(res => res.blob())
      .then(blob => {
        const reader = new FileReader();
        reader.onloadend = function () {
          if (window.SerenadeBlobBridge && typeof window.SerenadeBlobBridge.postMessage === 'function') {
            window.SerenadeBlobBridge.postMessage(JSON.stringify({
              name: suggestedName || 'download.bin',
              mime: mimeType || blob.type || 'application/octet-stream',
              dataUrl: reader.result,
            }));
          }
        };
        reader.readAsDataURL(blob);
      })
      .catch(() => {});
  };
})();
