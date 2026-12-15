import { handleChapterRequest } from "./_lib/contentGuard.js";

export default async function handler(req, res) {
  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }
  return handleChapterRequest(req, res);
}
