import { handleFeedRequest } from "./_lib/contentGuard.js";

export default async function handler(req, res) {
  return handleFeedRequest(req, res);
}
