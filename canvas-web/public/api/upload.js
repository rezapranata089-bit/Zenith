const crypto = require("crypto");
const zlib = require("zlib");
const { guard } = require("./_guard");
const { isMaintenance } = require("./_maintenance");

const PROJECT_ID = "zenith-canvas-17133";
const SUPABASE_URL = "https://ljckgisqhlypvszlckvf.supabase.co";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
const DAILY_LIMIT = 3;
const ART_DAILY_LIMIT = 5;
const MAX_BYTES = 3 * 1024 * 1024;
const tokenCache = { value: "", exp: 0 };

function b64u(obj) {
  return Buffer.from(JSON.stringify(obj)).toString("base64url");
}

function norm(text) {
  return String(text || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").normalize("NFC")
    .replace(/[^\p{L}\p{N}\s]/gu, " ").replace(/\s+/g, " ").trim();
}

async function googleToken() {
  const now = Math.floor(Date.now() / 1000);
  if (tokenCache.value && tokenCache.exp - 60 > now) return tokenCache.value;
  const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
  const head = b64u({ alg: "RS256", typ: "JWT" });
  const claim = b64u({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600
  });
  const sig = crypto.createSign("RSA-SHA256").update(head + "." + claim).sign(sa.private_key).toString("base64url");
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: head + "." + claim + "." + sig
    }),
    signal: AbortSignal.timeout(8000)
  });
  const json = await res.json();
  if (!res.ok || !json.access_token) throw new Error("google token " + res.status);
  tokenCache.value = json.access_token;
  tokenCache.exp = now + (json.expires_in || 3600);
  return tokenCache.value;
}

function readSession(req) {
  const header = String(req.headers.authorization || "");
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const want = crypto.createHmac("sha256", process.env.SESSION_SECRET).update(parts[0]).digest("base64url");
  const a = Buffer.from(parts[1]);
  const b = Buffer.from(want);
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return null;
  try {
    const payload = JSON.parse(Buffer.from(parts[0], "base64url").toString());
    return payload.uid && payload.exp > Date.now() / 1000 ? payload : null;
  } catch (error) {
    return null;
  }
}

async function isMember(userId) {
  const url = "https://api.telegram.org/bot" + process.env.TELEGRAM_BOT_TOKEN + "/getChatMember?chat_id=" +
    encodeURIComponent(process.env.TELEGRAM_CHAT_ID) + "&user_id=" + encodeURIComponent(userId);
  const res = await fetch(url, { signal: AbortSignal.timeout(8000) });
  const json = await res.json();
  if (!json.ok) throw new Error("telegram check failed");
  const status = json.result.status;
  if (status === "creator" || status === "administrator") return "admin";
  const member = status === "member" || (status === "restricted" && json.result.is_member === true);
  return member ? "member" : "";
}

async function recentUploads(uid, type) {
  const token = await googleToken();
  const headers = { Authorization: "Bearer " + token, "Content-Type": "application/json" };
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers,
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "uploadLog" }],
        where: { fieldFilter: { field: { fieldPath: "uid" }, op: "EQUAL", value: { stringValue: uid } } },
        limit: 200
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) throw new Error("firestore query " + res.status);
  const rows = await res.json();
  const since = Date.now() - 24 * 60 * 60 * 1000;
  let active = 0;
  let removed = 0;
  for (const row of rows) {
    const doc = row.document;
    if (!doc) continue;
    const field = doc.fields && doc.fields.at;
    const at = field && field.timestampValue ? Date.parse(field.timestampValue) : 0;
    if (at >= since) {
      const t = doc.fields && doc.fields.type && doc.fields.type.stringValue ? doc.fields.type.stringValue : "canvas";
      if (t === (type || "canvas")) active += 1;
      continue;
    }
    if (removed < 10) {
      removed += 1;
      try {
        await fetch("https://firestore.googleapis.com/v1/" + doc.name, {
          method: "DELETE",
          headers,
          signal: AbortSignal.timeout(8000)
        });
      } catch (error) {}
    }
  }
  return active;
}

async function urlTaken(coll, url) {
  const token = await googleToken();
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: coll }],
        where: { fieldFilter: { field: { fieldPath: "url" }, op: "EQUAL", value: { stringValue: url } } },
        limit: 1
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) throw new Error("firestore query " + res.status);
  const rows = await res.json();
  return rows.some((row) => row.document);
}

async function hasDuplicate(uid, key) {
  const token = await googleToken();
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "canvases" }],
        where: { fieldFilter: { field: { fieldPath: "key" }, op: "EQUAL", value: { stringValue: key } } },
        limit: 20
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) throw new Error("firestore query " + res.status);
  const rows = await res.json();
  return rows.some((row) => {
    const f = row.document && row.document.fields;
    return f && !(f.status && f.status.stringValue === "rejected");
  });
}

const REJECTED_TTL_MS = 3 * 60 * 60 * 1000;
const STALE_TTL_MS = 3 * 24 * 60 * 60 * 1000;
let lastPurge = 0;

async function purgeStale() {
  if (Date.now() - lastPurge < 60 * 60 * 1000) return;
  lastPurge = Date.now();
  try {
    const token = await googleToken();
    const headers = { Authorization: "Bearer " + token, "Content-Type": "application/json" };
    const res = await fetch(FS + ":runQuery", {
      method: "POST",
      headers,
      body: JSON.stringify({
        structuredQuery: {
          from: [{ collectionId: "canvases" }],
          where: { fieldFilter: { field: { fieldPath: "status" }, op: "NOT_EQUAL", value: { stringValue: "approved" } } },
          limit: 100
        }
      }),
      signal: AbortSignal.timeout(8000)
    });
    if (!res.ok) return;
    const rows = await res.json();
    const cutoff = Date.now() - STALE_TTL_MS;
    let removed = 0;
    for (const row of rows) {
      if (removed >= 5) break;
      const doc = row.document;
      if (!doc) continue;
      const f = doc.fields || {};
      if (f.status && f.status.stringValue === "approved") continue;
      const created = f.createdAt && f.createdAt.timestampValue ? Date.parse(f.createdAt.timestampValue) : 0;
      const isRejected = f.status && f.status.stringValue === "rejected";
      const limit = isRejected ? Date.now() - REJECTED_TTL_MS : cutoff;
      if (!created || created > limit) continue;
      const url = f.url && f.url.stringValue ? f.url.stringValue : "";
      const name = url.split("/").pop();
      if (!/^\d+-[0-9a-f-]{36}\.mp4$/.test(name)) continue;
      const gone = await fetch(
        "https://firestore.googleapis.com/v1/" + doc.name + "?currentDocument.updateTime=" + encodeURIComponent(doc.updateTime),
        { method: "DELETE", headers, signal: AbortSignal.timeout(8000) }
      );
      if (!gone.ok) continue;
      await fetch(SUPABASE_URL + "/storage/v1/object/canvas/" + name, {
        method: "DELETE",
        headers: { apikey: process.env.SUPABASE_SECRET_KEY },
        signal: AbortSignal.timeout(8000)
      });
      removed += 1;
    }
    await purgeOrphans(headers, cutoff);
    await purgeArtworks(headers);
    await purgeArtworkOrphans(headers, cutoff);
  } catch (error) {}
}

async function purgeOrphans(headers, cutoff) {
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers,
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "canvases" }],
        select: { fields: [{ fieldPath: "url" }] },
        limit: 5000
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) return;
  const rows = await res.json();
  if (!Array.isArray(rows) || rows.length >= 5000) return;
  const known = new Set();
  for (const row of rows) {
    const field = row.document && row.document.fields && row.document.fields.url;
    if (field && field.stringValue) known.add(field.stringValue.split("/").pop());
  }
  const storageHeaders = { apikey: process.env.SUPABASE_SECRET_KEY, "Content-Type": "application/json" };
  let removed = 0;
  for (let offset = 0; offset < 500 && removed < 5; offset += 100) {
    const list = await fetch(SUPABASE_URL + "/storage/v1/object/list/canvas", {
      method: "POST",
      headers: storageHeaders,
      body: JSON.stringify({ prefix: "", limit: 100, offset, sortBy: { column: "created_at", order: "asc" } }),
      signal: AbortSignal.timeout(8000)
    });
    if (!list.ok) return;
    const files = await list.json();
    if (!Array.isArray(files) || !files.length) return;
    for (const file of files) {
      if (removed >= 5) break;
      const name = String(file.name || "");
      if (!/^\d+-[0-9a-f-]{36}\.mp4$/.test(name) || known.has(name)) continue;
      const made = Date.parse(file.created_at || "");
      if (!made || made > cutoff) continue;
      const gone = await fetch(SUPABASE_URL + "/storage/v1/object/canvas/" + name, {
        method: "DELETE",
        headers: { apikey: process.env.SUPABASE_SECRET_KEY },
        signal: AbortSignal.timeout(8000)
      });
      if (gone.ok) removed += 1;
    }
    if (files.length < 100) return;
  }
}

function esc(text) {
  return String(text).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

async function notifyGroup(docId, item) {
  try {
    const base = "https://api.telegram.org/bot" + process.env.TELEGRAM_BOT_TOKEN;
    const text = "\uD83C\uDFAC <b>New canvas awaiting approval</b>\n\n" +
      "<b>Title:</b> " + esc(item.song) + "\n" +
      "<b>Artist:</b> <code>" + esc(item.artist) + "</code>\n" +
      "<b>Album:</b> <code>" + esc(item.album || "-") + "</code>\n" +
      "<b>Uploader:</b> <code>" + esc(item.uname || "-") + "</code>\n" +
      "<b>Duration:</b> " + item.duration + " seconds\n\n" +
      '<a href="' + esc(item.url) + '">Open video</a>';
    const common = {
      chat_id: process.env.TELEGRAM_CHAT_ID,
      parse_mode: "HTML",
      reply_markup: {
        inline_keyboard: [[
          { text: "\u2705 Approve", callback_data: "ok:" + docId },
          { text: "\u274C Reject", callback_data: "no:" + docId }
        ]]
      }
    };
    if (process.env.TELEGRAM_THREAD_ID) common.message_thread_id = Number(process.env.TELEGRAM_THREAD_ID);
    const send = async (method, extra) => {
      const r = await fetch(base + "/" + method, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(Object.assign({}, common, extra)),
        signal: AbortSignal.timeout(8000)
      });
      return r.json();
    };
    const sent = await send("sendVideo", { video: item.url, caption: text, supports_streaming: true });
    if (!sent.ok) await send("sendMessage", { text, disable_web_page_preview: false });
  } catch (error) {}
}

const ART_BUCKET = "artwork";
const ART_MAX_BYTES = 1024 * 1024;
const ART_GIF_MAX_BYTES = 3 * 1024 * 1024;
const ART_SPEC = {
  signature: { minW: 150, maxW: 2400, minH: 40, maxH: 1600, minAspect: 0.8, maxAspect: 10 },
  album: { minW: 100, maxW: 2400, minH: 30, maxH: 1600, minAspect: 1, maxAspect: 8 }
};

// Same folding as the signature API, so keys line up on both sides.
function fold(text) {
  return String(text || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase()
    .replace(/[^\p{L}\p{N}]/gu, "");
}

async function artworkDuplicate(uid, key) {
  const token = await googleToken();
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "artworks" }],
        where: { fieldFilter: { field: { fieldPath: "key" }, op: "EQUAL", value: { stringValue: key } } },
        limit: 20
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) throw new Error("firestore query " + res.status);
  const rows = await res.json();
  return rows.some((row) => {
    const f = row.document && row.document.fields;
    return f && !(f.status && f.status.stringValue === "rejected");
  });
}

// Width and height come from the PNG header itself, never from the client.
async function pngSize(url) {
  const res = await fetch(url, { headers: { Range: "bytes=0-31" }, signal: AbortSignal.timeout(8000) });
  if (!res.ok) return null;
  const buf = Buffer.from(await res.arrayBuffer());
  if (buf.length < 24 || buf.readUInt32BE(0) !== 0x89504e47 || buf.readUInt32BE(4) !== 0x0d0a1a0a ||
      buf.toString("ascii", 12, 16) !== "IHDR") return null;
  return { width: buf.readUInt32BE(16), height: buf.readUInt32BE(20) };
}

// GIF width and height are little-endian 16-bit fields right after the signature.
async function gifSize(url) {
  const res = await fetch(url, { headers: { Range: "bytes=0-31" }, signal: AbortSignal.timeout(8000) });
  if (!res.ok) return null;
  const buf = Buffer.from(await res.arrayBuffer());
  const sig = buf.toString("ascii", 0, 6);
  if (buf.length < 10 || (sig !== "GIF87a" && sig !== "GIF89a")) return null;
  return { width: buf.readUInt16LE(6), height: buf.readUInt16LE(8) };
}

// Rejected and never-approved artworks go away like canvases do.
async function purgeArtworks(headers) {
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers,
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "artworks" }],
        where: { fieldFilter: { field: { fieldPath: "status" }, op: "NOT_EQUAL", value: { stringValue: "approved" } } },
        limit: 100
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) return;
  const rows = await res.json();
  let removed = 0;
  for (const row of rows) {
    if (removed >= 5) break;
    const doc = row.document;
    if (!doc) continue;
    const f = doc.fields || {};
    const created = f.createdAt && f.createdAt.timestampValue ? Date.parse(f.createdAt.timestampValue) : 0;
    const rejected = f.status && f.status.stringValue === "rejected";
    if (!created || created > Date.now() - (rejected ? REJECTED_TTL_MS : STALE_TTL_MS)) continue;
    const name = (f.url && f.url.stringValue ? f.url.stringValue : "").split("/").pop();
    if (!/^\d+-[0-9a-f-]{36}\.(png|gif)$/.test(name)) continue;
    const gone = await fetch(
      "https://firestore.googleapis.com/v1/" + doc.name + "?currentDocument.updateTime=" + encodeURIComponent(doc.updateTime),
      { method: "DELETE", headers, signal: AbortSignal.timeout(8000) }
    );
    if (!gone.ok) continue;
    await fetch(SUPABASE_URL + "/storage/v1/object/" + ART_BUCKET + "/" + name, {
      method: "DELETE",
      headers: { apikey: process.env.SUPABASE_SECRET_KEY },
      signal: AbortSignal.timeout(8000)
    });
    removed += 1;
  }
}

async function purgeArtworkOrphans(headers, cutoff) {
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers,
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "artworks" }],
        select: { fields: [{ fieldPath: "url" }] },
        limit: 5000
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) return;
  const rows = await res.json();
  if (!Array.isArray(rows) || rows.length >= 5000) return;
  const known = new Set();
  for (const row of rows) {
    const field = row.document && row.document.fields && row.document.fields.url;
    if (field && field.stringValue) known.add(field.stringValue.split("/").pop());
  }
  const storageHeaders = { apikey: process.env.SUPABASE_SECRET_KEY, "Content-Type": "application/json" };
  let removed = 0;
  for (let offset = 0; offset < 500 && removed < 5; offset += 100) {
    const list = await fetch(SUPABASE_URL + "/storage/v1/object/list/" + ART_BUCKET, {
      method: "POST",
      headers: storageHeaders,
      body: JSON.stringify({ prefix: "", limit: 100, offset, sortBy: { column: "created_at", order: "asc" } }),
      signal: AbortSignal.timeout(8000)
    });
    if (!list.ok) return;
    const files = await list.json();
    if (!Array.isArray(files) || !files.length) return;
    for (const file of files) {
      if (removed >= 5) break;
      const name = String(file.name || "");
      if (!/^\d+-[0-9a-f-]{36}\.(png|gif)$/.test(name) || known.has(name)) continue;
      const made = Date.parse(file.created_at || "");
      if (!made || made > cutoff) continue;
      const gone = await fetch(SUPABASE_URL + "/storage/v1/object/" + ART_BUCKET + "/" + name, {
        method: "DELETE",
        headers: { apikey: process.env.SUPABASE_SECRET_KEY },
        signal: AbortSignal.timeout(8000)
      });
      if (gone.ok) removed += 1;
    }
    if (files.length < 100) return;
  }
}

// Telegram fills transparency with white, so a white logo vanishes in the chat.
// The preview is the logo flattened onto a background that contrasts with it.
// Handles what the site uploads (8-bit RGBA, not interlaced); else null.
function previewPng(buf) {
  if (buf.length < 33 || buf.readUInt32BE(0) !== 0x89504e47 || buf[24] !== 8 || buf[25] !== 6 || buf[28] !== 0) return null;
  const width = buf.readUInt32BE(16);
  const height = buf.readUInt32BE(20);
  if (!width || !height || width > 2400 || height > 1600) return null;
  const data = [];
  for (let at = 8; at + 8 <= buf.length; at += buf.readUInt32BE(at) + 12) {
    if (buf.toString("ascii", at + 4, at + 8) === "IDAT") data.push(buf.subarray(at + 8, at + 8 + buf.readUInt32BE(at)));
  }
  const stride = width * 4;
  const raw = zlib.inflateSync(Buffer.concat(data), { maxOutputLength: (stride + 1) * height });
  if (raw.length !== (stride + 1) * height) return null;
  const px = Buffer.alloc(stride * height);
  for (let y = 0; y < height; y++) {
    const filter = raw[y * (stride + 1)];
    for (let x = 0; x < stride; x++) {
      const i = y * stride + x;
      const a = x >= 4 ? px[i - 4] : 0;
      const b = y ? px[i - stride] : 0;
      const c = x >= 4 && y ? px[i - stride - 4] : 0;
      let add = 0;
      if (filter === 1) add = a;
      else if (filter === 2) add = b;
      else if (filter === 3) add = (a + b) >> 1;
      else if (filter === 4) {
        const pa = Math.abs(b - c), pb = Math.abs(a - c), pc = Math.abs(a + b - 2 * c);
        add = pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
      }
      px[i] = raw[y * (stride + 1) + 1 + x] + add;
    }
  }
  let light = 0, weight = 0;
  for (let i = 0; i < px.length; i += 4) {
    light += (0.299 * px[i] + 0.587 * px[i + 1] + 0.114 * px[i + 2]) * px[i + 3];
    weight += px[i + 3];
  }
  const back = weight && light / weight > 127 ? 30 : 240;
  const out = Buffer.alloc((width * 3 + 1) * height);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const from = y * stride + x * 4;
      const to = y * (width * 3 + 1) + 1 + x * 3;
      const alpha = px[from + 3] / 255;
      for (let k = 0; k < 3; k++) out[to + k] = Math.round(px[from + k] * alpha + back * (1 - alpha));
    }
  }
  const head = Buffer.alloc(13);
  head.writeUInt32BE(width, 0);
  head.writeUInt32BE(height, 4);
  head[8] = 8;
  head[9] = 2;
  return Buffer.concat([
    buf.subarray(0, 8),
    pngChunk("IHDR", head),
    pngChunk("IDAT", zlib.deflateSync(out)),
    pngChunk("IEND", Buffer.alloc(0))
  ]);
}

function pngChunk(type, body) {
  const data = Buffer.concat([Buffer.from(type, "ascii"), body]);
  let crc = 0xffffffff;
  for (const byte of data) {
    crc ^= byte;
    for (let k = 0; k < 8; k++) crc = (crc >>> 1) ^ (0xedb88320 & -(crc & 1));
  }
  const out = Buffer.alloc(data.length + 8);
  out.writeUInt32BE(body.length, 0);
  data.copy(out, 4);
  out.writeUInt32BE((crc ^ 0xffffffff) >>> 0, data.length + 4);
  return out;
}

// Uploads the flattened preview; null means the caller sends the original.
async function sendPreview(base, common, caption, url) {
  try {
    const file = await fetch(url, { signal: AbortSignal.timeout(8000) });
    if (!file.ok) return null;
    const png = previewPng(Buffer.from(await file.arrayBuffer()));
    if (!png) return null;
    const form = new FormData();
    for (const [key, value] of Object.entries(Object.assign({ caption }, common))) {
      form.append(key, typeof value === "object" ? JSON.stringify(value) : String(value));
    }
    form.append("photo", new Blob([png], { type: "image/png" }), "preview.png");
    const res = await fetch(base + "/sendPhoto", { method: "POST", body: form, signal: AbortSignal.timeout(8000) });
    const sent = await res.json();
    return sent.ok ? sent : null;
  } catch (error) {
    return null;
  }
}

// The app's own album cover and colors, kept for the preview when Apple Music has no match.
function albumFallback(body) {
  const cover = String(body.cover || "");
  const colors = String(body.albumColors || "").toLowerCase();
  if (cover.length > 600 || !/^https:\/\/[a-z0-9.-]+\.(googleusercontent\.com|ggpht\.com|ytimg\.com)\//.test(cover) ||
      !/^#[0-9a-f]{6},#[0-9a-f]{6}$/.test(colors)) return {};
  return { cover: { stringValue: cover }, albumColors: { stringValue: colors } };
}

// Opens the site's app preview for this artwork (see api/review.js).
function reviewLink(docId) {
  const host = process.env.VERCEL_PROJECT_PRODUCTION_URL;
  const site = process.env.SITE_URL || (host ? "https://" + host : "");
  if (!site) return "";
  const sig = crypto.createHmac("sha256", process.env.SESSION_SECRET).update("review:" + docId).digest("base64url");
  return site.replace(/\/+$/, "") + "/?review=" + encodeURIComponent(docId) + "&sig=" + sig;
}

async function notifyArtwork(docId, item) {
  try {
    const link = reviewLink(docId);
    const base = "https://api.telegram.org/bot" + process.env.TELEGRAM_BOT_TOKEN;
    const label = item.kind === "album" ? "album logo" : item.style === "logo" ? "signature logo (Apple Music style)" : "signature";
    const text = "\uD83C\uDFA8 <b>New " + label + " awaiting approval</b>\n\n" +
      "<b>Artist:</b> <code>" + esc(item.artist) + "</code>\n" +
      (item.kind === "album" ? "<b>Album:</b> <code>" + esc(item.album) + "</code>\n" : "") +
      "<b>Uploader:</b> <code>" + esc(item.uname || "-") + "</code>\n" +
      "<b>Size:</b> " + item.width + "x" + item.height + "\n" +
      (item.accent ? "<b>Button color:</b> <code>" + esc(item.accent) + "</code>\n" : "");
    const common = {
      chat_id: process.env.TELEGRAM_CHAT_ID,
      parse_mode: "HTML",
      reply_markup: {
        inline_keyboard: [
          ...(link ? [[{ text: "\uD83D\uDC41 Preview in app", url: link }]] : []),
          [
            { text: "\u2705 Approve", callback_data: "oka:" + docId },
            { text: "\u274C Reject", callback_data: "noa:" + docId }
          ]
        ]
      }
    };
    if (process.env.TELEGRAM_THREAD_ID) common.message_thread_id = Number(process.env.TELEGRAM_THREAD_ID);
    const send = async (method, extra) => {
      const r = await fetch(base + "/" + method, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(Object.assign({}, common, extra)),
        signal: AbortSignal.timeout(8000)
      });
      return r.json();
    };
    const animated = /\.gif$/i.test(item.url);
    const sent = animated
      ? await send("sendAnimation", { animation: item.url, caption: text })
      : (await sendPreview(base, common, text, item.url)) ||
        (await send("sendPhoto", { photo: item.url, caption: text }));
    if (!sent.ok) await send("sendMessage", { text, disable_web_page_preview: false });
  } catch (error) {}
}

async function artworkAction(body, session, used, res, role) {
  const kind = body.kind;

  if (body.action === "ticket") {
    await purgeStale();
    if (body.ext === "gif" && role !== "admin") {
      res.status(403).json({ error: "gif_admin_only" });
      return;
    }
    const logoStyle = kind === "signature" && body.style === "logo";
    const ext = (kind === "album" || logoStyle) && body.ext === "gif" ? "gif" : "png";
    const name = session.uid + "-" + crypto.randomUUID() + "." + ext;
    const r = await fetch(SUPABASE_URL + "/storage/v1/object/upload/sign/" + ART_BUCKET + "/" + name, {
      method: "POST",
      headers: { apikey: process.env.SUPABASE_SECRET_KEY, "Content-Type": "application/json" },
      body: "{}",
      signal: AbortSignal.timeout(8000)
    });
    if (!r.ok) throw new Error("supabase sign " + r.status);
    const data = await r.json();
    res.status(200).json({ name, uploadUrl: SUPABASE_URL + "/storage/v1" + data.url, remaining: ART_DAILY_LIMIT - used });
    return;
  }

  if (body.action === "submit") {
    const name = String(body.name || "");
    if (name.endsWith(".gif") && role !== "admin") {
      res.status(403).json({ error: "gif_admin_only" });
      return;
    }
    const logoStyle = kind === "signature" && body.style === "logo";
    if (!new RegExp("^" + session.uid + "-[0-9a-f-]{36}\\.(png|gif)$").test(name) ||
        (name.endsWith(".gif") && kind !== "album" && !logoStyle)) {
      res.status(400).json({ error: "bad_file" });
      return;
    }
    const artist = String(body.artist || "").trim();
    const album = kind === "album" ? String(body.album || "").trim() : "";
    const accent = (kind === "album" || logoStyle) && /^#[0-9a-fA-F]{6}$/.test(String(body.accent || ""))
      ? String(body.accent).toLowerCase()
      : "";
    if (!artist || artist.length >= 120 || (kind === "album" && (!album || album.length >= 120))) {
      res.status(400).json({ error: "bad_text" });
      return;
    }
    const key = (logoStyle ? "signaturelogo" : kind) + "|" + fold(album) + "|" + fold(artist);
    if (await artworkDuplicate(session.uid, key)) {
      res.status(409).json({ error: "duplicate" });
      return;
    }
    if (await urlTaken("artworks", SUPABASE_URL + "/storage/v1/object/public/" + ART_BUCKET + "/" + name)) {
      res.status(409).json({ error: "duplicate" });
      return;
    }
    const url = SUPABASE_URL + "/storage/v1/object/public/" + ART_BUCKET + "/" + name;
    const head = await fetch(url, { method: "HEAD", signal: AbortSignal.timeout(8000) });
    const size = Number(head.headers.get("content-length") || 0);
    const type = head.headers.get("content-type") || "";
    const isGif = name.endsWith(".gif");
    if (!head.ok || !size || size > (isGif ? ART_GIF_MAX_BYTES : ART_MAX_BYTES) || !type.startsWith(isGif ? "image/gif" : "image/png")) {
      res.status(400).json({ error: "file_invalid" });
      return;
    }
    const dims = isGif ? await gifSize(url) : await pngSize(url);
    const spec = ART_SPEC[kind];
    const aspect = dims ? dims.width / dims.height : 0;
    if (!dims || dims.width < spec.minW || dims.width > spec.maxW || dims.height < spec.minH ||
        dims.height > spec.maxH || aspect < spec.minAspect || aspect > spec.maxAspect) {
      res.status(400).json({ error: "spec_invalid" });
      return;
    }
    const token = await googleToken();
    const logged = await fetch(FS + "/uploadLog", {
      method: "POST",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({
        fields: {
          uid: { stringValue: session.uid },
          at: { timestampValue: new Date().toISOString() },
          type: { stringValue: "art" }
        }
      }),
      signal: AbortSignal.timeout(8000)
    });
    if (!logged.ok) throw new Error("firestore log " + logged.status);
    if (role !== "admin") {
      const loggedDoc = await logged.json();
      if ((await recentUploads(session.uid, "art")) > ART_DAILY_LIMIT) {
        try {
          await fetch("https://firestore.googleapis.com/v1/" + loggedDoc.name, {
            method: "DELETE",
            headers: { Authorization: "Bearer " + token },
            signal: AbortSignal.timeout(8000)
          });
        } catch (error) {}
        res.status(429).json({ error: "limit_reached", limit: ART_DAILY_LIMIT });
        return;
      }
    }
    const created = await fetch(FS + "/artworks", {
      method: "POST",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({
        fields: {
          kind: { stringValue: kind },
          artist: { stringValue: artist },
          album: { stringValue: album },
          key: { stringValue: key },
          url: { stringValue: url },
          format: { stringValue: isGif ? "gif" : "png" },
          ...(logoStyle ? { style: { stringValue: "logo" } } : {}),
          status: { stringValue: "pending" },
          likes: { integerValue: "0" },
          createdAt: { timestampValue: new Date().toISOString() },
          size: { integerValue: String(size) },
          width: { integerValue: String(dims.width) },
          height: { integerValue: String(dims.height) },
          specVersion: { integerValue: "1" },
          uid: { stringValue: session.uid },
          uname: { stringValue: String(session.name || "") },
          ...(accent ? { accent: { stringValue: accent } } : {}),
          ...(Number.isSafeInteger(body.appleId) && body.appleId > 0 ? { appleId: { integerValue: String(body.appleId) } } : {}),
          ...(kind === "album" ? albumFallback(body) : {})
        }
      }),
      signal: AbortSignal.timeout(8000)
    });
    if (!created.ok) throw new Error("firestore create " + created.status);
    const createdDoc = await created.json();
    const docId = String(createdDoc.name || "").split("/").pop();
    if (docId) {
      await notifyArtwork(docId, { kind, artist, album, url, accent, style: logoStyle ? "logo" : "", width: dims.width, height: dims.height, uname: session.name });
    }
    res.status(200).json({ ok: true });
    return;
  }

  res.status(400).json({ error: "bad_action" });
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (!guard(req, res, "upload", 20, 60 * 1000)) return;
  if (await isMaintenance(req)) {
    res.status(503).json({ error: "maintenance" });
    return;
  }
  if (req.method !== "POST") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  const needed = ["SESSION_SECRET", "TELEGRAM_BOT_TOKEN", "TELEGRAM_CHAT_ID", "FIREBASE_SERVICE_ACCOUNT", "SUPABASE_SECRET_KEY"];
  if (needed.some((key) => !process.env[key])) {
    res.status(500).json({ error: "not_configured" });
    return;
  }
  const session = readSession(req);
  if (!session) {
    res.status(401).json({ error: "login_required" });
    return;
  }
  const body = req.body && typeof req.body === "object" ? req.body : {};
  try {
    const role = await isMember(session.uid);
    if (!role) {
      res.status(403).json({ error: "not_member" });
      return;
    }
    const isArt = body.kind === "signature" || body.kind === "album";
    const limit = isArt ? ART_DAILY_LIMIT : DAILY_LIMIT;
    const used = role === "admin" ? 0 : await recentUploads(session.uid, isArt ? "art" : "canvas");
    if (role !== "admin" && used >= limit) {
      res.status(429).json({ error: "limit_reached", limit });
      return;
    }

    if (body.kind === "signature" || body.kind === "album") {
      await artworkAction(body, session, used, res, role);
      return;
    }

    if (body.action === "ticket") {
      await purgeStale();
      const name = session.uid + "-" + crypto.randomUUID() + ".mp4";
      const r = await fetch(SUPABASE_URL + "/storage/v1/object/upload/sign/canvas/" + name, {
        method: "POST",
        headers: { apikey: process.env.SUPABASE_SECRET_KEY, "Content-Type": "application/json" },
        body: "{}",
        signal: AbortSignal.timeout(8000)
      });
      if (!r.ok) throw new Error("supabase sign " + r.status);
      const data = await r.json();
      res.status(200).json({ name, uploadUrl: SUPABASE_URL + "/storage/v1" + data.url, remaining: DAILY_LIMIT - used });
      return;
    }

    if (body.action === "submit") {
      const name = String(body.name || "");
      if (!new RegExp("^" + session.uid + "-[0-9a-f-]{36}\\.mp4$").test(name)) {
        res.status(400).json({ error: "bad_file" });
        return;
      }
      const song = String(body.song || "").trim();
      const artist = String(body.artist || "").trim();
      const album = String(body.album || "").trim();
      if (!song || song.length >= 120 || !artist || artist.length >= 120 || album.length >= 120) {
        res.status(400).json({ error: "bad_text" });
        return;
      }
      if (await hasDuplicate(session.uid, norm(song) + "|" + norm(artist))) {
        res.status(409).json({ error: "duplicate" });
        return;
      }
      if (await urlTaken("canvases", SUPABASE_URL + "/storage/v1/object/public/canvas/" + name)) {
        res.status(409).json({ error: "duplicate" });
        return;
      }
      const duration = Number(body.duration);
      const width = Number(body.width);
      const height = Number(body.height);
      if (!(duration >= 3 && duration <= 8) || !Number.isInteger(width) || width !== height || width < 720 || width > 1280) {
        res.status(400).json({ error: "spec_invalid" });
        return;
      }
      const url = SUPABASE_URL + "/storage/v1/object/public/canvas/" + name;
      const head = await fetch(url, { method: "HEAD", signal: AbortSignal.timeout(8000) });
      const size = Number(head.headers.get("content-length") || 0);
      const type = head.headers.get("content-type") || "";
      if (!head.ok || !size || size > MAX_BYTES || !type.startsWith("video/mp4")) {
        res.status(400).json({ error: "file_invalid" });
        return;
      }
      const token = await googleToken();
      const logged = await fetch(FS + "/uploadLog", {
        method: "POST",
        headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
        body: JSON.stringify({
          fields: {
            uid: { stringValue: session.uid },
            at: { timestampValue: new Date().toISOString() },
            type: { stringValue: "canvas" }
          }
        }),
        signal: AbortSignal.timeout(8000)
      });
      if (!logged.ok) throw new Error("firestore log " + logged.status);
      if (role !== "admin") {
        const loggedDoc = await logged.json();
        if ((await recentUploads(session.uid)) > DAILY_LIMIT) {
          try {
            await fetch("https://firestore.googleapis.com/v1/" + loggedDoc.name, {
              method: "DELETE",
              headers: { Authorization: "Bearer " + token },
              signal: AbortSignal.timeout(8000)
            });
          } catch (error) {}
          res.status(429).json({ error: "limit_reached", limit: DAILY_LIMIT });
          return;
        }
      }
      const created = await fetch(FS + "/canvases", {
        method: "POST",
        headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
        body: JSON.stringify({
          fields: {
            song: { stringValue: song },
            artist: { stringValue: artist },
            album: { stringValue: album },
            key: { stringValue: norm(song) + "|" + norm(artist) },
            url: { stringValue: url },
            status: { stringValue: "pending" },
            likes: { integerValue: "0" },
            createdAt: { timestampValue: new Date().toISOString() },
            size: { integerValue: String(size) },
            duration: { doubleValue: duration },
            width: { integerValue: String(width) },
            height: { integerValue: String(height) },
            specVersion: { integerValue: "1" },
            uid: { stringValue: session.uid },
            uname: { stringValue: String(session.name || "") }
          }
        }),
        signal: AbortSignal.timeout(8000)
      });
      if (!created.ok) throw new Error("firestore create " + created.status);
      const createdDoc = await created.json();
      const docId = String(createdDoc.name || "").split("/").pop();
      if (docId) await notifyGroup(docId, { song, artist, album, url, duration, uname: session.name });
      res.status(200).json({ ok: true });
      return;
    }

    res.status(400).json({ error: "bad_action" });
  } catch (error) {
    res.status(502).json({ error: "server_error" });
  }
};