const crypto = require("crypto");
const { guard } = require("./_guard");
const { googleToken, readSession, isAdminUid, signForOwner } = require("./_maintenance");

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";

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
  const session = readSession(req);
  if (!session || !(await isAdminUid(session.uid))) {
    res.status(403).json({ error: "admin_only" });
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
    const media = { url: text("url") };
    await signForOwner(session.uid, [media]);
    res.status(200).json({
      kind: text("kind"),
      style: text("style"),
      artist: text("artist"),
      album: text("album"),
      url: media.url,
      format: text("format"),
      accent: text("accent"),
      pageColor: text("pageColor"),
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