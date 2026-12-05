// Keeps the download link and footer version in sync with the latest GitHub
// Release. The static href in the HTML is version-free
// (releases/latest/download/...) and stays correct even when this script or
// the GitHub API is unreachable, so no release version is ever hardcoded.
(function () {
  var repo = '848488489-ff/mcpack-deobfuscator';
  var api = 'https://api.github.com/repos/' + repo + '/releases/latest';

  function apply(tag) {
    if (!tag) { return; }
    var dl = 'https://github.com/' + repo + '/releases/download/' + tag + '/mcpack-deobfuscator.jar';
    var links = document.querySelectorAll('[data-download]');
    for (var i = 0; i < links.length; i++) {
      links[i].href = dl;
      var label = links[i].getAttribute('data-label');
      if (label) {
        links[i].textContent = label + ' (' + tag + ')';
      }
    }
    var spans = document.querySelectorAll('[data-version]');
    for (var j = 0; j < spans.length; j++) {
      spans[j].textContent = tag;
    }
  }

  fetch(api, { cache: 'no-store', headers: { 'Accept': 'application/vnd.github+json' } })
    .then(function (r) { return r.ok ? r.json() : Promise.reject(r.status); })
    .then(function (d) { apply(d && d.tag_name); })
    .catch(function () { /* keep the version-free static fallback */ });
})();
