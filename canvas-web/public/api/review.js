const crypto = require("crypto");
const { guard } = require("./_guard");

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";

function b64u(obj) {
  return Buffer.from(JSON.stringify(obj)).toString("base64url");
}

async function googleToken() {
  const now = Math.floor(Date.now() / 1000);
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
  return json.access_token;
}

// The link in the Telegram notification is signed, so only that link opens a pending artwork.
function signed(id, sig) {
  const want = Buffer.from(crypto.createHmac("sha256", process.env.SESSION_SECRET).update("review:" + id).digest("base64url"));
  const got = Buffer.from(sig);
  return got.length === want.length && crypto.timingSafeEqual(got, want);
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (!guard(req, res, "review", 30, 60 * 1000)) return;
  if (req.method !== "GET") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  if (!process.env.SESSION_SECRET || !process.env.FIREBASE_SERVICE_ACCOUNT) {
    res.status(500).json({ error: "not_configured" });
    return;
  }
  const id = String((req.query && req.query.id) || "");
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(id) || !signed(id, String((req.query && req.query.sig) || ""))) {
    res.status(403).json({ error: "bad_link" });
    return;
  }
  try {
    const token = await googleToken();
    const found = await fetch(FS + "/artworks/" + id, {
      headers: { Authorization: "Bearer " + token },
      signal: AbortSignal.timeout(8000)
    });
    if (found.status === 404) {
      res.status(404).json({ error: "not_found" });
      return;
    }
    if (!found.ok) throw new Error("firestore get " + found.status);
    const f = (await found.json()).fields || {};
    const text = (key) => (f[key] && f[key].stringValue) || "";
    res.status(200).json({
      kind: text("kind"),
      style: text("style"),
      artist: text("artist"),
      album: text("album"),
      url: text("url"),
      format: text("format"),
      accent: text("accent"),
      appleId: Number((f.appleId && f.appleId.integerValue) || 0),
      cover: text("cover"),
      albumColors: text("albumColors"),
      status: text("status"),
      width: Number((f.width && f.width.integerValue) || 0),
      height: Number((f.height && f.height.integerValue) || 0)
    });
  } catch (error) {
    res.status(502).json({ error: "lookup_failed" });
  }
};