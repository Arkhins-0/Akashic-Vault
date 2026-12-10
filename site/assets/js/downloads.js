// Makes the download buttons download the files themselves, so nobody leaves the site.
// The newest stable release wins; until there is one, the newest beta is offered and labelled.
// The links in the HTML already point at the current beta's file, so the buttons work without
// this script too.
(function () {
  "use strict";

  var REPO = "Arkhins-0/Akashic-Vault";

  // Which release file each button wants. Debug and alpha builds are never offered.
  var skip = /(alpha|debug)/i;
  var MATCHERS = {
    apk: function (n) { return /\.apk$/i.test(n) && !skip.test(n); },
    msi: function (n) { return /\.msi$/i.test(n); },
    exe: function (n) { return /\.exe$/i.test(n); }
  };

  function hasApk(release) {
    return (release.assets || []).some(function (a) { return MATCHERS.apk(a.name); });
  }

  fetch("https://api.github.com/repos/" + REPO + "/releases?per_page=20", {
    headers: { "Accept": "application/vnd.github+json" }
  })
    .then(function (res) {
      if (!res.ok) throw new Error("GitHub API " + res.status);
      return res.json();
    })
    .then(function (releases) {
      var usable = releases.filter(function (r) { return !r.draft && hasApk(r); });
      var release = usable.find(function (r) { return !r.prerelease; }) || usable[0];
      if (!release) return;
      var assets = release.assets || [];
      document.querySelectorAll("[data-asset]").forEach(function (link) {
        var match = MATCHERS[link.getAttribute("data-asset")];
        var asset = match && assets.find(function (a) { return match(a.name); });
        if (!asset) return;
        link.href = asset.browser_download_url;
        link.setAttribute("download", asset.name);
        link.title = asset.name + " (" + Math.max(1, Math.round(asset.size / (1024 * 1024))) + " MB)";
      });
      var text = document.getElementById("dl-version-text");
      if (text && release.tag_name) {
        var date = release.published_at ? new Date(release.published_at) : null;
        var name = release.tag_name.replace(/^v/i, "").replace(/^beta-/i, "");
        text.textContent = (release.prerelease ? "Beta " : "Version ") + name +
          (date ? " · " + date.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" }) : "");
      }
    })
    .catch(function () { /* keep the links in the HTML */ });
})();
