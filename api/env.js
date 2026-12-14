export default function handler(_req, res) {
  const env = {};
  const publicKeys = [
    "FEED_ENDPOINT_URL",
    "COMMENTS_ENDPOINT_URL",
    "ADS_ENDPOINT_URL",
    "AD_HOME_BELOW_HERO_HTML",
    "AD_ABOVE_FOOTER_HTML",
    "AD_DETAIL_SPONSOR_URL"
  ];

  for (const key of publicKeys) {
    const val = process.env[key];
    if (typeof val === "string" && val.trim() !== "") {
      env[key] = val.trim();
    }
  }

  res.setHeader("Content-Type", "application/javascript; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  return res.status(200).send(`window.__ENV__ = ${JSON.stringify(env)};`);
}
