(function () {
  try {
    var nodes = document.querySelectorAll('[dsd-pending]');
    for (var i = 0; i < nodes.length; i++) {
      nodes[i].removeAttribute('dsd-pending');
    }
  } catch (_) {}
})();
