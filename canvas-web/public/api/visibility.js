const { setCanvasPublic } = require("./_maintenance");

const UTC_OFFSET_HOURS = 7;
const PRIVATE_FROM_HOUR = 23;
const PUBLIC_FROM_HOUR = 5;

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  const secret = process.env.CRON_SECRET;
  if (!secret || req.headers.authorization !== "Bearer " + secret) {
    res.status(401).json({ error: "unauthorized" });
    return;
  }
  const hour = (new Date().getUTCHours() + UTC_OFFSET_HOURS) % 24;
  const isPublic = hour >= PUBLIC_FROM_HOUR && hour < PRIVATE_FROM_HOUR;
  const ok = await setCanvasPublic(isPublic);
  res.status(ok ? 200 : 502).json({ ok, public: isPublic });
};