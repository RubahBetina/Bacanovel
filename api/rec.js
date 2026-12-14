import goAdHandler from "./go-ad.js";

export default async function handler(req, res) {
  const modifiedReq = {
    ...req,
    query: {
      ...(req.query || {}),
      slot: (req.query && (req.query.s ?? req.query.slot)) || "0"
    }
  };
  return goAdHandler(modifiedReq, res);
}
