// Points the download buttons straight at the files of the latest GitHub release, and shows its
// version. Without a release (or without GitHub), the buttons keep opening the releases page.
(function () {
  "use strict";

  var REPO = "Arkhins-0/Akashic-Vault";

  // Which release file each button wants. Test builds (alpha, beta, debug) are skipped.
  var test = /(alpha|beta|debug)/i;
  var MATCHERS = {
    apk: function (n) { return /\.apk$/i.test(n) && !test.test(n); },
    msi: function (n) { return /\.msi$/i.test(n); },
    exe: function (n) { return /\.exe$/i.test(n); }
  };

  fetch("https://api.github.com/repos/" + REPO + "/releases/latest", {
    headers: { "Accept": "application/vnd.github+json" }
  })
    .then(function (res) {
      if (res.status === 404) throw new Error("no release");
      if (!res.ok) throw new Error("GitHub API " + res.status);
      return res.json();
    })
    .then(function (release) {
      var assets = release.assets || [];
      document.querySelectorAll("[data-asset]").forEach(function (link) {
        var match = MATCHERS[link.getAttribute("data-asset")];
        var asset = match && assets.find(function (a) { return match(a.name); });
        if (!asset) return;
        link.href = asset.browser_download_url;
        link.title = asset.name + " (" + Math.max(1, Math.round(asset.size / (1024 * 1024))) + " MB)";
      });
      var text = document.getElementById("dl-version-text");
      if (text && release.tag_name) {
        var date = release.published_at ? new Date(release.published_at) : null;
        text.textContent = "Version " + release.tag_name.replace(/^v/i, "") +
          (date ? " · " + date.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" }) : "");
      }
    })
    .catch(function (e) {
      if (String(e && e.message) === "no release") {
        var note = document.getElementById("dl-none");
        if (note) note.hidden = false;
        var text = document.getElementById("dl-version-text");
        if (text) text.textContent = "First release coming soon";
      }
    });
})();
