# Akashic Vault website

The site for **akashic.arkhins.com**. Plain HTML, CSS and JavaScript, with no build step. The pages work on any static host; the feedback inbox in `api/` needs Vercel.

| Path | Page |
|---|---|
| `/` | Home: what the app keeps, developer features, security, platforms, FAQ |
| `/downloads/` | Download buttons for Android and Windows |
| `/privacy/` | Privacy policy |
| `/credits/` | Open-source software and services the app uses |
| `/account/` | Where Firebase's emails link to: confirm an email address, reset an account password |
| `404.html` | Not-found page |
| `/api/feedback/` | The app's feedback inbox: a small server function that keeps each message in a private Vercel Blob store (`akashic-feedback`) |

## Preview locally

The pages use paths that start with `/`, so open them through a local server, not by double-clicking a file:

```powershell
cd site
python -m http.server 8080
```

Then open http://localhost:8080.

## Hosting

Any static host works: Vercel, Cloudflare Pages, Netlify or GitHub Pages. Set the root or publish directory to `site`; there is no build command.

- **Domain:** point `akashic.arkhins.com` at the host with a `CNAME` DNS record. The host's dashboard shows the target to use.
- **`CNAME` file:** only GitHub Pages reads it. Other hosts ignore it.
- **`vercel.json`:** security headers for every page, and a stricter set for `/account/` (no referrer, no caching, no indexing, and a content security policy that only lets the page talk to Firebase Authentication). Other hosts ignore it; copy the headers into their own settings if you like.

## Downloads

The buttons download the files themselves; visitors never land on GitHub. In the HTML they point at the current beta's file (`releases/download/beta-0.0.0.1/akashic-beta.apk`). When the page loads, `assets/js/downloads.js` asks GitHub for the releases, picks the newest stable one (or the newest beta while there is none) and swaps in its files and version. Update the HTML link when a new beta or the first stable release comes out, so the button works without the script too.

Files are matched by name: `*.apk` for Android (names containing alpha or debug are skipped), `*.msi` and `*.exe` for Windows.

## Account page: Firebase setup

The app sends two kinds of email through Firebase Authentication: one to confirm a new account's address, and one to reset a forgotten account password. By default their links open a Firebase page; these steps point them here instead, so they open `/account/` in the site's own look.

In the [Firebase console](https://console.firebase.google.com/), in the project the app uses:

1. **Turn on email sign-in:** Build → Authentication → Sign-in method → Email/Password → Enable (the first switch only) → Save.
2. **Authorise the domain:** Authentication → Settings → Authorized domains → Add domain → `akashic.arkhins.com`. Add `localhost` too if you want to test the page locally.
3. **Point the emails here:** Authentication → Templates. Open **Email address verification**, click the pencil, then **Customize action URL** at the bottom, and enter `https://akashic.arkhins.com/account/`. Save. The action URL is shared by all the templates, so Password reset and Email address change use it too.
4. **Optional:** in the same templates, set the sender name (for example Akashic Vault) and the reply-to address, and edit the wording.

Firebase adds `mode`, `oobCode` and `apiKey` to every link, so the page needs no config file. It handles:

| `mode` | What the page does |
|---|---|
| `verifyEmail` | Confirms the address, then tells the person to go back to the app and tap "I've opened the link" |
| `resetPassword` | Checks the link, asks for a new account password (at least 10 characters, typed twice), then sets it |
| `recoverEmail` | Undoes a change of email address, and offers to send a password reset email |
| `verifyAndChangeEmail` | Confirms a new email address for the account |

Without a `mode` the page explains what it's for. It uses the Identity Toolkit REST API directly (`accounts:update`, `accounts:resetPassword`, `accounts:sendOobCode`); no Firebase SDK is loaded. After a link is used, the code is removed from the address bar.

The account password is separate from the master password: the master password never leaves the device, and this page never asks for it.

## Images

- `assets/img/icon.svg`: the app icon (favicon and header).
- `assets/img/mark.svg`: the mark alone, in rose.
- `assets/img/apple-touch-icon.png` (180 px, square), `icon-512.png`, `og.png` (1200 × 630, the share card): rendered from the SVGs with headless Edge. Render them again if the icon changes.
- `assets/img/arkhins.svg`: the Arkhins Studio logo.
