import { handleAuthRequest } from "./_lib/contentGuard.js";

export default async function handler(req, res) {
  if (req.method !== "POST") {
    return res.status(405).json({ ok: false, error: "Method not allowed" });
  }
  return handleAuthRequest(req, res);
}
