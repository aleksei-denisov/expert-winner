// Cloudflare Worker: serves the static app from ./public and stores per-user
// state in D1.
//
// Multi-user: accounts are login + password (open self-signup). Passwords are
// stored as PBKDF2-SHA256 hashes with a per-user random salt. A successful
// login/register returns a signed bearer token AND sets an HttpOnly session
// cookie (90 days) — the web app may use either, the mobile app uses the token.
//   POST /api/register  body {login,password} -> 200 {token} | 400 | 409 | 503
//   POST /api/login     body {login,password} -> 200 {token} | 401
//   POST /api/logout                          -> 200, cookie cleared
//   GET  /api/state                           -> 200 {rev,updatedAt,data} | 404 | 401
//   PUT  /api/state     body {rev,data}       -> 200 {rev,updatedAt}
//                       409 if rev does not match the stored one (edited on another device)
//                       409 {error:"upgrade_required"} if the write would downgrade the
//                       state version, or comes from a client that cannot keep it
// A client states the highest state version it can read and write without losing
// data in the X-State-Schema header; no header means 2.
//
// Token format: "<uid>.<expiresMs>.<hmac(uid:expiresMs)>" signed with the
// SESSION_SECRET secret. Changing SESSION_SECRET logs out every device.
//
// Bindings (see wrangler.toml): DB (D1), STATE (KV, legacy data only), ASSETS (static files)
// Secrets: SESSION_SECRET (required), LEGACY_LOGIN (optional, one-time data migration).

const MAX_BYTES = 1_000_000;
const SESSION_DAYS = 90;
const BACKUP_DAYS = 90;
const COOKIE = "session";
const PBKDF2_ITERATIONS = 10_000; // kept low enough for the Workers free CPU limit
const MIN_PASSWORD = 6;
const BASE_SCHEMA = 2; // state version of clients that send no X-State-Schema header

const LOGIN_RE = /^[a-zA-Z0-9][a-zA-Z0-9_.@+-]{2,63}$/;

const enc = new TextEncoder();

const json = (body, status = 200, headers = {}) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers },
  });

function safeEqual(a, b) {
  const x = enc.encode(a), y = enc.encode(b);
  let diff = x.length ^ y.length;
  for (let i = 0; i < Math.max(x.length, y.length); i++) diff |= (x[i] ?? 0) ^ (y[i] ?? 0);
  return diff === 0;
}

async function hmac(secret, msg) {
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("HMAC", key, enc.encode(msg));
  return base64Url(new Uint8Array(sig));
}

const base64Url = (bytes) =>
  btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

const fromBase64 = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));

async function hashPassword(password, saltB64) {
  const key = await crypto.subtle.importKey("raw", enc.encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", hash: "SHA-256", salt: fromBase64(saltB64), iterations: PBKDF2_ITERATIONS },
    key,
    256,
  );
  return base64Url(new Uint8Array(bits));
}

// token: "<uid>.<expiresMs>.<hmac>"
async function makeToken(env, uid) {
  const exp = Date.now() + SESSION_DAYS * 864e5;
  return `${uid}.${exp}.${await hmac(env.SESSION_SECRET, uid + ":" + exp)}`;
}

async function authUser(request, env) {
  if (!env.SESSION_SECRET || !env.DB) return null;
  let token = null;
  const auth = request.headers.get("authorization");
  if (auth && /^Bearer\s+/i.test(auth)) token = auth.replace(/^Bearer\s+/i, "").trim();
  if (!token) {
    const m = (request.headers.get("cookie") || "").match(new RegExp(`(?:^|;\\s*)${COOKIE}=([^;]+)`));
    if (m) token = m[1];
  }
  if (!token) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [uid, exp, sig] = parts;
  if (!uid || !exp || !sig || Number(exp) < Date.now()) return null;
  if (!safeEqual(sig, await hmac(env.SESSION_SECRET, uid + ":" + exp))) return null;
  const row = await env.DB.prepare("SELECT id FROM users WHERE id = ?").bind(uid).first();
  return row ? uid : null;
}

const cookieHeader = (value, maxAge) =>
  `${COOKIE}=${value}; Path=/; HttpOnly; Secure; SameSite=Strict; Max-Age=${maxAge}`;

const wait = (ms) => new Promise((r) => setTimeout(r, ms));

// One-time migration: when the designated LEGACY_LOGIN registers, copy the old
// single-user KV state into their D1 row and remove the legacy key.
async function migrateLegacy(env, uid, login) {
  if (!env.LEGACY_LOGIN || !env.STATE || login !== env.LEGACY_LOGIN) return;
  const legacy = await env.STATE.get("state", "json");
  if (!legacy || typeof legacy.data !== "object" || legacy.data === null) return;
  const exists = await env.DB.prepare("SELECT 1 AS x FROM state WHERE user_id = ?").bind(uid).first();
  if (exists) return;
  await env.DB.prepare("INSERT INTO state (user_id, rev, updated_at, data) VALUES (?, ?, ?, ?)")
    .bind(uid, Number.isInteger(legacy.rev) ? legacy.rev : 0, legacy.updatedAt || new Date().toISOString(), JSON.stringify(legacy.data))
    .run();
  await env.STATE.delete("state");
}

async function handleAuth(request, env, pathname) {
  if (pathname === "/api/logout" && request.method === "POST")
    return json({ ok: true }, 200, { "set-cookie": cookieHeader("", 0) });

  const isRegister = pathname === "/api/register";
  if (!isRegister && pathname !== "/api/login") return json({ error: "not found" }, 404);
  if (request.method !== "POST") return json({ error: "method not allowed" }, 405);
  if (!env.SESSION_SECRET || !env.DB) return json({ error: "server is not configured" }, 503);

  let body = {};
  try { body = await request.json(); } catch {}
  const login = typeof body.login === "string" ? body.login.trim().toLowerCase() : "";
  const password = typeof body.password === "string" ? body.password : "";

  if (isRegister) {
    if (!LOGIN_RE.test(login) || password.length < MIN_PASSWORD)
      return json({ error: "login must be 3-64 chars (letters, digits, . _ - @ +), password at least 6" }, 400);
    const taken = await env.DB.prepare("SELECT id FROM users WHERE login = ?").bind(login).first();
    if (taken) {
      await wait(1000); // slow down account enumeration
      return json({ error: "login is taken" }, 409);
    }
    const uid = crypto.randomUUID();
    const saltB64 = base64Url(crypto.getRandomValues(new Uint8Array(16)));
    const pwHash = await hashPassword(password, saltB64);
    await env.DB.prepare("INSERT INTO users (id, login, pw_hash, salt, created_at) VALUES (?, ?, ?, ?, ?)")
      .bind(uid, login, pwHash, saltB64, new Date().toISOString())
      .run();
    await migrateLegacy(env, uid, login);
    return json({ token: await makeToken(env, uid) }, 200, {
      "set-cookie": cookieHeader(await makeToken(env, uid), SESSION_DAYS * 86400),
    });
  }

  const row = await env.DB.prepare("SELECT id, pw_hash, salt FROM users WHERE login = ?").bind(login).first();
  const ok =
    row && typeof row.pw_hash === "string" &&
    safeEqual(await hashPassword(password, row.salt), row.pw_hash);
  if (!ok) {
    await wait(1000); // slow down guessing
    return json({ error: "wrong login or password" }, 401);
  }
  return json({ token: await makeToken(env, row.id) }, 200, {
    "set-cookie": cookieHeader(await makeToken(env, row.id), SESSION_DAYS * 86400),
  });
}

async function getState(env, uid) {
  const row = await env.DB.prepare("SELECT rev, updated_at, data FROM state WHERE user_id = ?").bind(uid).first();
  return row ? json({ rev: row.rev, updatedAt: row.updated_at, data: JSON.parse(row.data) }) : json({ error: "empty" }, 404);
}

// Version of a state object: data.v, or the base version when it is absent.
const stateVersion = (data) => (Number.isInteger(data?.v) ? data.v : BASE_SCHEMA);

// Highest state version the client can save without dropping fields. Old clients
// echo data.v back even after losing newer fields, so data.v alone proves nothing.
function clientSchema(request) {
  const n = Number(request.headers.get("x-state-schema"));
  return Number.isInteger(n) && n > BASE_SCHEMA ? n : BASE_SCHEMA;
}

async function putState(request, env, uid) {
  const text = await request.text();
  if (text.length > MAX_BYTES) return json({ error: "too large" }, 413);
  let body;
  try { body = JSON.parse(text); } catch { return json({ error: "invalid json" }, 400); }
  if (!body || typeof body.data !== "object" || body.data === null || !Number.isInteger(body.rev))
    return json({ error: "expected {rev:int, data:object}" }, 400);

  const current = await env.DB.prepare("SELECT rev, updated_at, data FROM state WHERE user_id = ?").bind(uid).first();
  const currentRev = current ? current.rev : 0;
  if (body.rev !== currentRev) return json({ error: "conflict", rev: currentRev }, 409);

  const version = stateVersion(body.data);
  const storedVersion = current ? stateVersion(JSON.parse(current.data)) : BASE_SCHEMA;
  const schema = clientSchema(request);
  // 409 on purpose: existing clients reload the fresh state on it and overwrite nothing.
  if (version < storedVersion || schema < storedVersion || version > schema)
    return json({ error: "upgrade_required", rev: currentRev, v: storedVersion }, 409);

  // Keep the last state of the old version before upgrading. The daily backup is not
  // enough: it is overwritten by every save of the same day. If this fails, nothing is written.
  if (current && version > storedVersion) {
    await env.DB.prepare(
      "INSERT OR IGNORE INTO snapshots (user_id, v, rev, updated_at, data) VALUES (?, ?, ?, ?, ?)",
    ).bind(uid, storedVersion, current.rev, current.updated_at, current.data).run();
  }

  const next = { rev: currentRev + 1, updatedAt: new Date().toISOString(), data: body.data };
  const dataJson = JSON.stringify(next.data);
  // The rev condition is part of the write, so of two simultaneous saves only one wins.
  const write = current
    ? env.DB.prepare("UPDATE state SET rev = ?, updated_at = ?, data = ? WHERE user_id = ? AND rev = ?")
        .bind(next.rev, next.updatedAt, dataJson, uid, currentRev)
    : env.DB.prepare("INSERT INTO state (user_id, rev, updated_at, data) VALUES (?, ?, ?, ?) ON CONFLICT(user_id) DO NOTHING")
        .bind(uid, next.rev, next.updatedAt, dataJson);
  const { meta } = await write.run();
  if (!meta.changes) {
    const row = await env.DB.prepare("SELECT rev FROM state WHERE user_id = ?").bind(uid).first();
    return json({ error: "conflict", rev: row ? row.rev : 0 }, 409);
  }

  const day = next.updatedAt.slice(0, 10);
  await env.DB.prepare(
    "INSERT INTO backups (user_id, day, updated_at, data) VALUES (?, ?, ?, ?) " +
    "ON CONFLICT(user_id, day) DO UPDATE SET updated_at = excluded.updated_at, data = excluded.data",
  ).bind(uid, day, next.updatedAt, dataJson).run();

  const cutoff = new Date(Date.now() - BACKUP_DAYS * 864e5).toISOString().slice(0, 10);
  await env.DB.prepare("DELETE FROM backups WHERE user_id = ? AND day < ?").bind(uid, cutoff).run();

  return json({ rev: next.rev, updatedAt: next.updatedAt });
}

async function handleApi(request, env, url) {
  const { pathname } = url;

  if (pathname.startsWith("/api/")) {
    if (["/api/register", "/api/login", "/api/logout"].includes(pathname))
      return handleAuth(request, env, pathname);

    if (pathname !== "/api/state") return json({ error: "not found" }, 404);
    const uid = await authUser(request, env);
    if (!uid) return json({ error: "unauthorized" }, 401);
    if (request.method === "GET") return getState(env, uid);
    if (request.method === "PUT") return putState(request, env, uid);
    return json({ error: "method not allowed" }, 405);
  }

  return env.ASSETS.fetch(request);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname.startsWith("/api/")) return handleApi(request, env, url);
    return env.ASSETS.fetch(request);
  },
};
