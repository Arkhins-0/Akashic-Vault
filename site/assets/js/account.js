// The page Firebase's emails link to (the "action URL" of the Authentication email templates).
// Firebase adds ?mode=…&oobCode=…&apiKey=… to the link; the page applies it with the Identity
// Toolkit REST API, so no Firebase SDK or config file is needed here.
//
//   verifyEmail            confirm the address of a new account
//   verifyAndChangeEmail   confirm a new address for an account
//   resetPassword          choose a new account password
//   recoverEmail           undo a change of email address
//
// Values from the link and from Firebase are only ever written with textContent.
(function () {
  "use strict";

  var API = "https://identitytoolkit.googleapis.com/v1/";
  var params = new URLSearchParams(location.search);
  var mode = params.get("mode");
  var oobCode = params.get("oobCode");
  var apiKey = params.get("apiKey");

  var views = ["loading", "about", "done", "error", "reset"];
  function $(id) { return document.getElementById(id); }
  function show(name) {
    views.forEach(function (v) { var el = $("view-" + v); if (el) el.hidden = v !== name; });
  }
  function setText(id, text) { $(id).textContent = text; }

  // Once a code is used it can't be used again, so take it out of the address bar.
  function forgetLink() {
    if (window.history && history.replaceState) history.replaceState(null, "", location.pathname);
  }

  function call(method, body) {
    return fetch(API + method + "?key=" + encodeURIComponent(apiKey), {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Firebase-Locale": "en" },
      body: JSON.stringify(body)
    }).then(
      function (res) {
        return res.json().catch(function () { return {}; }).then(function (data) {
          if (res.ok) return data;
          var message = (data && data.error && data.error.message) || ("HTTP_" + res.status);
          var err = new Error(message);
          err.code = message.split(/[\s:]/)[0];
          err.status = data && data.error && data.error.status;
          throw err;
        });
      },
      function () {
        var err = new Error("NETWORK");
        err.code = "NETWORK";
        throw err;
      }
    );
  }

  var ASK_AGAIN = "In the app, open You, then your account, and send the email again (or tap Forgot your password).";

  // A sentence and what to do next, for each thing Firebase can say.
  function explain(err) {
    var code = err.code || "";
    if (code === "EXPIRED_OOB_CODE") {
      return { title: "This link has expired", text: "Links in these emails only work for a while, and only the newest one works.", steps: [ASK_AGAIN, "Open the link in the new email."] };
    }
    if (code === "INVALID_OOB_CODE") {
      return { title: "This link has already been used", text: "Or it's an older link, or part of it is missing.", steps: [
        mode === "resetPassword" ? "If you already chose a new password, sign in with it in the app." : "If your email is already confirmed, go back to the app and tap I've opened the link.",
        "Otherwise: " + ASK_AGAIN.charAt(0).toLowerCase() + ASK_AGAIN.slice(1)
      ] };
    }
    if (code === "USER_DISABLED") {
      return { title: "This account is turned off", text: "It can't be used at the moment.", steps: [] };
    }
    if (code === "USER_NOT_FOUND" || code === "EMAIL_NOT_FOUND") {
      return { title: "This account doesn't exist", text: "It may have been deleted.", steps: ["Make a new account in the app if you'd like one."] };
    }
    if (code === "TOO_MANY_ATTEMPTS_TRY_LATER") {
      return { title: "Too many tries", text: "Wait a few minutes, then open the link again.", steps: [] };
    }
    if (code === "MODE") {
      return { title: "This link isn't for this page", text: "It isn't a link to confirm an email address or reset a password.", steps: [ASK_AGAIN] };
    }
    if (code === "NETWORK") {
      return { title: "Couldn't reach the server", text: "Check your internet connection, then reload this page.", steps: [] };
    }
    if (code === "API" || err.status === "INVALID_ARGUMENT" || /API key/i.test(err.message || "")) {
      return { title: "This link is incomplete", text: "Part of it is missing or was changed.", steps: ["Open the link straight from the email, without editing it.", "If it still doesn't work: " + ASK_AGAIN.charAt(0).toLowerCase() + ASK_AGAIN.slice(1)] };
    }
    return { title: "This link didn't work", text: "Firebase said: " + (err.message || "an unknown error") + ".", steps: [ASK_AGAIN] };
  }

  function fail(err) {
    var e = explain(err);
    setText("error-title", e.title);
    setText("error-text", e.text);
    var list = $("error-steps");
    list.textContent = "";
    e.steps.forEach(function (step, i) {
      var li = document.createElement("li");
      var n = document.createElement("b");
      n.textContent = String(i + 1);
      var span = document.createElement("span");
      span.textContent = step;
      li.appendChild(n);
      li.appendChild(span);
      list.appendChild(li);
    });
    list.hidden = e.steps.length === 0;
    show("error");
  }

  function done(title, text, actions) {
    setText("done-title", title);
    setText("done-text", text);
    var box = $("done-actions");
    box.textContent = "";
    (actions || []).forEach(function (a) { box.appendChild(a); });
    box.hidden = !actions || actions.length === 0;
    show("done");
  }

  // ---- confirming an email address ----

  function verifyEmail(changing) {
    setText("loading-text", "Confirming your email address…");
    show("loading");
    call("accounts:update", { oobCode: oobCode }).then(function (r) {
      forgetLink();
      var email = r.email || "Your email address";
      if (changing) {
        done("Email address changed", email + " is now your account's email. Use it to sign in from now on.");
      } else {
        done("Email confirmed", email + " is confirmed. Go back to Akashic Vault and tap I've opened the link. If the app is still open on that page, it moves on by itself.");
      }
    }, fail);
  }

  // ---- choosing a new password ----

  function hintFor(p) {
    if (!p) return { text: "At least 10 characters", ok: false, quiet: true };
    if (p.length < 10) return { text: "Use at least 10 characters", ok: false };
    var kinds = [/[a-z]/, /[A-Z]/, /[0-9]/, /[^A-Za-z0-9]/].filter(function (r) { return r.test(p); }).length;
    if (p.length >= 16 || (p.length >= 12 && kinds >= 3)) return { text: "Strong", ok: true };
    return { text: "Good. A few more words would make it stronger", ok: true };
  }

  function resetPassword() {
    setText("loading-text", "Checking the link…");
    show("loading");
    call("accounts:resetPassword", { oobCode: oobCode }).then(function (r) {
      setText("reset-email", r.email || "your account");
      show("reset");
      var pw = $("new-password"), again = $("confirm-password"), button = $("reset-button");
      var hint = $("password-hint"), confirmHint = $("confirm-hint"), error = $("reset-error");

      function update() {
        var h = hintFor(pw.value);
        hint.textContent = h.text;
        hint.className = "hint" + (h.quiet ? "" : h.ok ? " good" : " bad");
        var match = again.value.length > 0 && again.value === pw.value;
        confirmHint.textContent = again.value.length === 0 ? "" : match ? "They match" : "The two don't match";
        confirmHint.className = "hint" + (again.value.length === 0 ? "" : match ? " good" : " bad");
        button.disabled = !(h.ok && match);
      }
      pw.addEventListener("input", update);
      again.addEventListener("input", update);
      pw.focus();

      $("reset-form").addEventListener("submit", function (e) {
        e.preventDefault();
        if (button.disabled) return;
        button.disabled = true;
        button.textContent = "Changing…";
        error.hidden = true;
        call("accounts:resetPassword", { oobCode: oobCode, newPassword: pw.value }).then(function (res) {
          forgetLink();
          pw.value = ""; again.value = "";
          done("Password changed", "Sign in to " + (res.email || r.email || "your account") + " in Akashic Vault with the new password. Your master password and your vault haven't changed.");
        }, function (err) {
          button.textContent = "Change password";
          if (err.code === "WEAK_PASSWORD") {
            error.textContent = "That password is too weak. Use at least 10 characters, or a few more words.";
            error.hidden = false;
            update();
          } else if (err.code === "NETWORK") {
            error.textContent = "Couldn't reach the server. Check your connection and try again.";
            error.hidden = false;
            update();
          } else {
            fail(err);
          }
        });
      });
    }, fail);
  }

  // ---- undoing a change of email ----

  function recoverEmail() {
    setText("loading-text", "Restoring your email address…");
    show("loading");
    call("accounts:resetPassword", { oobCode: oobCode }).then(function (info) {
      return call("accounts:update", { oobCode: oobCode }).then(function () {
        forgetLink();
        var email = info.email || "";
        var button = document.createElement("button");
        button.className = "btn btn-primary btn-block";
        button.type = "button";
        button.textContent = "Email me a password reset link";
        var note = document.createElement("p");
        note.className = "message info";
        note.hidden = true;
        button.addEventListener("click", function () {
          button.disabled = true;
          call("accounts:sendOobCode", { requestType: "PASSWORD_RESET", email: email }).then(function () {
            note.className = "message ok";
            note.textContent = "Sent. Open the link in the email to choose a new password.";
            note.hidden = false;
          }, function (err) {
            button.disabled = false;
            note.className = "message error";
            note.textContent = explain(err).title + ". " + explain(err).text;
            note.hidden = false;
          });
        });
        done(
          "Email address restored",
          "Your account's email is back to " + (email || "the one it was before") + ". If you didn't ask for the change, someone may know your account password: choose a new one.",
          email ? [button, note] : []
        );
      });
    }).catch(fail);
  }

  // ---- start ----

  if (!mode || !oobCode) {
    show("about");
    return;
  }
  if (!apiKey) {
    fail({ code: "API", message: "" });
    return;
  }
  if (mode === "verifyEmail") verifyEmail(false);
  else if (mode === "verifyAndChangeEmail") verifyEmail(true);
  else if (mode === "resetPassword") resetPassword();
  else if (mode === "recoverEmail") recoverEmail();
  else fail({ code: "MODE", message: "this kind of link isn't handled here" });
})();
