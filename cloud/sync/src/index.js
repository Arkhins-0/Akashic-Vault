// Akashic Vault's sync Worker.
//
// Each account's vault sits in R2 as a small index ("head") and one file per item, every one of them
// encrypted on the device before it is sent: nothing here can read a vault. The Worker only checks who is
// asking (a Firebase sign-in token) and keeps each account to its own files.
//
//   u/<uid>/head.json          the index: the vault's key slots, its check, deletions, and each item's name
//   u/<uid>/i/<id>.<sha1>      one item's sealed blob, named by what it holds
//
// Every call is a POST with a JSON body and the token in "Authorization: Bearer <Firebase ID token>".
//   /v1/head    { etag? }                     -> { head, etag } or { same: true } when etag still matches
//   /v1/fetch   { names: [...] }              -> { items: { name: blob } }
//   /v1/store   { items: { name: blob } }     -> { stored }      each blob must match the hash in its name
//   /v1/has     { names: [...] }              -> { has: [...] }  the names already kept (a first sync picks up where it stopped)
//   /v1/commit  { head, ifMatch, drop: [...] } -> { etag }       409 when the head changed meanwhile
//   /v1/erase   {}                            -> { erased }      everything of this account
//
// Files too big for the vault (a source code zip) live beside it, only here, in encrypted parts the device
// made with a key of their own that only the vault holds:
//   u/<uid>/f/<file>/<n>       part n of a file, raw bytes
//   /v1/file/put?f=<file>&n=<n>   raw bytes, "x-sha1" of them   -> { stored, size }   R2 checks the SHA-1
//   /v1/file/get?f=<file>&n=<n>   {}                           -> the part's bytes (404 when there's none)
//   /v1/file/drop  { files: [...] }                            -> { dropped }   every part of those files
//   /v1/file/usage {}                                          -> { bytes, files }

const KEYS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const NAME = /^[A-Za-z0-9_-]{1,80}\.[0-9a-f]{40}$/;
const MAX_BODY = 48 * 1024 * 1024;
const MAX_HEAD = 8 * 1024 * 1024;
const MAX_NAMES = 500;
const FILE = /^[A-Za-z0-9_-]{8,64}$/;
const MAX_PART = 16 * 1024 * 1024;
const MAX_PARTS = 64;

export default {
  async fetch(request, env) {
    try {
      return await handle(request, env);
    } catch (e) {
      if (e instanceof Refused) return reply({ error: e.message }, e.status);
      return reply({ error: "The sync server failed: " + (e && e.message ? e.message : String(e)) }, 500);
    }
  },
};

class Refused extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

function reply(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

async function handle(request, env) {
  const url = new URL(request.url);
  if (request.method !== "POST") throw new Refused(405, "Only POST is answered here.");
  const length = Number(request.headers.get("content-length") || "0");
  if (length > MAX_BODY) throw new Refused(413, "The request is too large (" + Math.round(length / 1048576) + " MB).");
  const uid = await signedIn(request, env);
  const base = "u/" + uid + "/";
  // Parts of a file are raw bytes, not JSON.
  if (url.pathname === "/v1/file/put") return filePut(request, env, base, url);
  if (url.pathname === "/v1/file/get") return fileGet(env, base, url);
  const text = await request.text();
  if (text.length > MAX_BODY) throw new Refused(413, "The request is too large.");
  let body;
  try { body = text ? JSON.parse(text) : {}; } catch { throw new Refused(400, "The request isn't JSON."); }
  switch (url.pathname) {
    case "/v1/head": return head(env, base, body);
    case "/v1/fetch": return fetchItems(env, base, body);
    case "/v1/store": return store(env, base, body);
    case "/v1/has": return has(env, base, body);
    case "/v1/commit": return commit(env, base, body);
    case "/v1/erase": return erase(env, base);
    case "/v1/file/drop": return fileDrop(env, base, body);
    case "/v1/file/usage": return fileUsage(env, base);
    default: throw new Refused(404, "No such call: " + url.pathname);
  }
}

// ---- the calls ----

async function head(env, base, body) {
  const etag = typeof body.etag === "string" ? body.etag : null;
  if (etag) {
    const meta = await env.VAULTS.head(base + "head.json");
    if (meta && meta.etag === etag) return reply({ same: true, etag });
  }
  const obj = await env.VAULTS.get(base + "head.json");
  if (!obj) return reply({ head: null, etag: null });
  return reply({ head: JSON.parse(await obj.text()), etag: obj.etag });
}

async function fetchItems(env, base, body) {
  const names = Array.isArray(body.names) ? body.names : [];
  if (names.length > MAX_NAMES) throw new Refused(400, "At most " + MAX_NAMES + " items a call.");
  const items = {};
  await Promise.all(names.map(async (n) => {
    if (typeof n !== "string" || !NAME.test(n)) throw new Refused(400, "Not an item name: " + String(n).slice(0, 100));
    const obj = await env.VAULTS.get(base + "i/" + n);
    if (obj) items[n] = await obj.text();
  }));
  return reply({ items });
}

async function has(env, base, body) {
  const names = Array.isArray(body.names) ? body.names : [];
  if (names.length > MAX_NAMES) throw new Refused(400, "At most " + MAX_NAMES + " items a call.");
  const kept = [];
  await Promise.all(names.map(async (n) => {
    if (typeof n !== "string" || !NAME.test(n)) throw new Refused(400, "Not an item name: " + String(n).slice(0, 100));
    if (await env.VAULTS.head(base + "i/" + n)) kept.push(n);
  }));
  return reply({ has: kept });
}

async function store(env, base, body) {
  const items = body.items && typeof body.items === "object" ? body.items : {};
  const names = Object.keys(items);
  if (names.length > MAX_NAMES) throw new Refused(400, "At most " + MAX_NAMES + " items a call.");
  for (const n of names) {
    if (!NAME.test(n) || typeof items[n] !== "string") throw new Refused(400, "Not an item: " + n.slice(0, 100));
    const want = n.slice(n.lastIndexOf(".") + 1);
    if (await sha1(items[n]) !== want) throw new Refused(400, "An item arrived damaged: " + n);
  }
  await Promise.all(names.map((n) => env.VAULTS.put(base + "i/" + n, items[n])));
  return reply({ stored: names.length });
}

async function commit(env, base, body) {
  const h = body.head;
  if (!h || typeof h !== "object" || !Array.isArray(h.items)) throw new Refused(400, "No head to keep.");
  const text = JSON.stringify(h);
  if (text.length > MAX_HEAD) throw new Refused(413, "The index is too large.");
  const live = new Set();
  for (const e of h.items) {
    // An item's file is named by its id (or "k", for an id with other characters) and its blob's SHA-1.
    const id = e && typeof e.k === "string" ? e.k : e && e.id;
    const n = typeof id === "string" && typeof e.h === "string" ? id + "." + e.h : "";
    if (!NAME.test(n)) throw new Refused(400, "The index names an item badly: " + n.slice(0, 100));
    live.add(n);
  }
  const key = base + "head.json";
  const ifMatch = typeof body.ifMatch === "string" ? body.ifMatch : null;
  let put;
  if (ifMatch) {
    put = await env.VAULTS.put(key, text, { onlyIf: { etagMatches: ifMatch } });
  } else {
    // A first copy: only when there is none yet.
    put = (await env.VAULTS.head(key)) ? null : await env.VAULTS.put(key, text);
  }
  if (!put) throw new Refused(409, "The cloud copy changed while this was sent.");
  // Items the new index no longer names: gone for good.
  const drop = (Array.isArray(body.drop) ? body.drop : []).filter((n) => typeof n === "string" && NAME.test(n) && !live.has(n));
  for (let i = 0; i < drop.length; i += 1000) await env.VAULTS.delete(drop.slice(i, i + 1000).map((n) => base + "i/" + n));
  return reply({ etag: put.etag });
}

async function erase(env, base) {
  let erased = 0;
  let cursor;
  do {
    const list = await env.VAULTS.list({ prefix: base, cursor, limit: 1000 });
    const keys = list.objects.map((o) => o.key);
    if (keys.length) await env.VAULTS.delete(keys);
    erased += keys.length;
    cursor = list.truncated ? list.cursor : undefined;
  } while (cursor);
  return reply({ erased });
}

// ---- files beside the vault ----

function partOf(url) {
  const f = url.searchParams.get("f") || "";
  const n = Number(url.searchParams.get("n"));
  if (!FILE.test(f)) throw new Refused(400, "Not a file name.");
  if (!Number.isInteger(n) || n < 0 || n >= MAX_PARTS) throw new Refused(400, "Not a part of a file.");
  return { f, n };
}

async function filePut(request, env, base, url) {
  const { f, n } = partOf(url);
  const size = Number(request.headers.get("content-length") || "0");
  if (!size) throw new Refused(411, "A part needs its length.");
  if (size > MAX_PART) throw new Refused(413, "A part is at most " + MAX_PART / 1048576 + " MB.");
  const want = (request.headers.get("x-sha1") || "").toLowerCase();
  if (!/^[0-9a-f]{40}$/.test(want)) throw new Refused(400, "A part needs its SHA-1.");
  // Streamed straight into R2, which checks the SHA-1 itself: the Worker never holds the bytes.
  try {
    await env.VAULTS.put(base + "f/" + f + "/" + n, request.body, { sha1: want });
  } catch (e) {
    throw new Refused(400, "The part arrived damaged.");
  }
  return reply({ stored: true, size });
}

async function fileGet(env, base, url) {
  const { f, n } = partOf(url);
  const obj = await env.VAULTS.get(base + "f/" + f + "/" + n);
  if (!obj) throw new Refused(404, "That file isn't in the cloud.");
  return new Response(obj.body, { headers: { "content-type": "application/octet-stream", "cache-control": "no-store", "content-length": String(obj.size) } });
}

async function fileDrop(env, base, body) {
  const files = (Array.isArray(body.files) ? body.files : []).filter((f) => typeof f === "string" && FILE.test(f)).slice(0, 100);
  let dropped = 0;
  for (const f of files) {
    const list = await env.VAULTS.list({ prefix: base + "f/" + f + "/", limit: 1000 });
    const keys = list.objects.map((o) => o.key);
    if (keys.length) await env.VAULTS.delete(keys);
    dropped += keys.length ? 1 : 0;
  }
  return reply({ dropped });
}

async function fileUsage(env, base) {
  let bytes = 0;
  const files = new Set();
  let cursor;
  do {
    const list = await env.VAULTS.list({ prefix: base + "f/", cursor, limit: 1000 });
    for (const o of list.objects) { bytes += o.size; files.add(o.key.split("/")[3]); }
    cursor = list.truncated ? list.cursor : undefined;
  } while (cursor);
  return reply({ bytes, files: files.size });
}

// ---- who is asking ----

let keyCache = { until: 0, keys: null };

async function signingKeys() {
  if (keyCache.keys && Date.now() < keyCache.until) return keyCache.keys;
  const res = await fetch(KEYS_URL);
  if (!res.ok) throw new Error("Google's sign-in keys answered " + res.status);
  const { keys } = await res.json();
  const age = /max-age=(\d+)/.exec(res.headers.get("cache-control") || "");
  keyCache = { keys, until: Date.now() + Math.min(Number(age ? age[1] : 3600), 21600) * 1000 };
  return keys;
}

function b64url(s) {
  const b = atob(s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4));
  return Uint8Array.from(b, (c) => c.charCodeAt(0));
}

/** The account's uid, from a Firebase ID token whose signature, project and times all check out. */
async function signedIn(request, env) {
  const auth = request.headers.get("authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  const parts = token.split(".");
  if (parts.length !== 3) throw new Refused(401, "Not signed in.");
  let header, claims;
  try {
    header = JSON.parse(new TextDecoder().decode(b64url(parts[0])));
    claims = JSON.parse(new TextDecoder().decode(b64url(parts[1])));
  } catch { throw new Refused(401, "The sign-in token can't be read."); }
  if (header.alg !== "RS256" || typeof header.kid !== "string") throw new Refused(401, "The sign-in token isn't Firebase's.");
  const jwk = (await signingKeys()).find((k) => k.kid === header.kid);
  if (!jwk) throw new Refused(401, "The sign-in token's key isn't Google's. Sign in again.");
  const key = await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, b64url(parts[2]), new TextEncoder().encode(parts[0] + "." + parts[1]));
  if (!ok) throw new Refused(401, "The sign-in token's signature is wrong.");
  const now = Math.floor(Date.now() / 1000);
  const project = env.FIREBASE_PROJECT;
  if (claims.aud !== project || claims.iss !== "https://securetoken.google.com/" + project) throw new Refused(401, "The sign-in token is for another app.");
  if (typeof claims.exp !== "number" || claims.exp < now - 30) throw new Refused(401, "The sign-in token expired.");
  if (typeof claims.iat !== "number" || claims.iat > now + 300) throw new Refused(401, "The sign-in token isn't valid yet.");
  if (typeof claims.sub !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(claims.sub)) throw new Refused(401, "The sign-in token names no account.");
  if (env.REQUIRE_VERIFIED !== "false" && claims.email_verified !== true) throw new Refused(403, "Confirm your email address first.");
  return claims.sub;
}

async function sha1(text) {
  const d = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(text));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
