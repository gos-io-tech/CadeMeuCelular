const { handleOptions, sendJson } = require("../lib/security");

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;
  sendJson(res, 200, {
    ok: true,
    service: "cademeucelular-web",
    firebaseConfigured: Boolean(process.env.FIREBASE_SERVICE_ACCOUNT_JSON),
    hubConfigured: Boolean(process.env.HUB_ADMIN_PASSWORD || process.env.HUB_ADMIN_SECRET),
    timestamp: new Date().toISOString(),
  });
};
