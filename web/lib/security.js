const crypto = require("crypto");

const ALLOWED_COMMANDS = new Set([
  "RING_ALARM",
  "STOP_ALARM",
  "LOCATE_NOW",
  "START_LOST_MODE",
  "STOP_LOST_MODE",
  "SHOW_MESSAGE",
  "LOCK_NOW",
]);

function setApiHeaders(res) {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Methods", "GET,POST,PUT,OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type,Authorization,X-Hub-Token");
  res.setHeader("Cache-Control", "no-store, max-age=0");
}

function handleOptions(req, res) {
  setApiHeaders(res);
  if (req.method === "OPTIONS") {
    res.status(204).end();
    return true;
  }
  return false;
}

function sendJson(res, status, payload) {
  setApiHeaders(res);
  res.status(status).json(payload);
}

function parseBody(req) {
  if (!req.body) return {};
  if (typeof req.body === "object") return req.body;
  try {
    return JSON.parse(String(req.body));
  } catch {
    return {};
  }
}

function getBearerToken(req) {
  const auth = String(req.headers.authorization || "");
  if (auth.toLowerCase().startsWith("bearer ")) {
    return auth.slice(7).trim();
  }
  return "";
}

function timingSafeEqualStr(a, b) {
  const bufA = Buffer.from(String(a || ""), "utf8");
  const bufB = Buffer.from(String(b || ""), "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function getHubSecret() {
  return String(process.env.HUB_ADMIN_SECRET || process.env.HUB_ADMIN_PASSWORD || "").trim();
}

function issueHubToken(email, extra = {}) {
  const secret = getHubSecret();
  if (!secret) throw new Error("HUB_ADMIN_SECRET nao configurado no ambiente.");
  const tokenPayload = {
    email: String(email || "").toLowerCase(),
    exp: Date.now() + 7 * 24 * 60 * 60 * 1000, // 7 dias (pratico para uso diario no celular)
  };
  if (extra && extra.name) tokenPayload.name = String(extra.name).slice(0, 80);
  if (extra && extra.picture) tokenPayload.picture = String(extra.picture).slice(0, 300);
  if (extra && extra.provider) tokenPayload.provider = String(extra.provider).slice(0, 40);
  const payload = Buffer.from(JSON.stringify(tokenPayload), "utf8").toString("base64url");
  const sig = crypto.createHmac("sha256", secret).update(payload).digest("base64url");
  return `${payload}.${sig}`;
}

function getAllowedAdminEmails() {
  const raw = String(process.env.HUB_ADMIN_EMAILS || process.env.HUB_ADMIN_EMAIL || "eder.godoi@gmail.com");
  const list = raw
    .split(/[;,\s]+/)
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean);
  return list.length > 0 ? Array.from(new Set(list)) : ["eder.godoi@gmail.com"];
}

function isAllowedAdminEmail(email) {
  const normalized = String(email || "").trim().toLowerCase();
  if (!normalized) return false;
  return getAllowedAdminEmails().some((allowed) => timingSafeEqualStr(normalized, allowed));
}

function verifyHubToken(token) {
  const secret = getHubSecret();
  if (!secret || !token || typeof token !== "string") return null;
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const [payload, sig] = parts;
  const expected = crypto.createHmac("sha256", secret).update(payload).digest("base64url");
  if (!timingSafeEqualStr(sig, expected)) return null;
  try {
    const decoded = JSON.parse(Buffer.from(payload, "base64url").toString("utf8"));
    if (!decoded || typeof decoded.exp !== "number" || decoded.exp < Date.now()) {
      return null;
    }
    return decoded;
  } catch {
    return null;
  }
}

function requireHubAdmin(req) {
  const headerToken = String(req.headers["x-hub-token"] || "").trim() || getBearerToken(req);
  return verifyHubToken(headerToken);
}

/**
 * Avalia se o perfil do usuario possui teste gratis ou assinatura anual vigente.
 * Espelha exatamente a regra do app Android (`SubscriptionAccessState.evaluate`).
 */
function evaluateSubscription(userDoc, nowMs = Date.now()) {
  if (!userDoc || typeof userDoc !== "object") {
    return { hasActiveProtection: false, isTrial: false, isPaidActive: false, isExpired: true, daysRemaining: 0 };
  }
  const toMs = (val) => {
    if (!val) return 0;
    if (typeof val === "number") return val;
    if (typeof val.toMillis === "function") return val.toMillis();
    if (typeof val._seconds === "number") return val._seconds * 1000;
    return 0;
  };
  const paidUntilMs = toMs(userDoc.paidUntil);
  const trialEndsAtMs = toMs(userDoc.trialEndsAt);
  const status = String(userDoc.subscriptionStatus || "trial");

  const paidValid = status === "active" && paidUntilMs > nowMs;
  const trialValid = !paidValid && trialEndsAtMs > nowMs && status !== "expired";
  const effectiveExpiry = paidValid ? paidUntilMs : trialValid ? trialEndsAtMs : Math.max(paidUntilMs, trialEndsAtMs);
  const remMs = Math.max(0, effectiveExpiry - nowMs);
  const dayMs = 24 * 60 * 60 * 1000;
  const daysRemaining = remMs === 0 ? 0 : Math.ceil(remMs / dayMs);

  return {
    hasActiveProtection: paidValid || trialValid,
    isTrial: trialValid,
    isPaidActive: paidValid,
    isExpired: !paidValid && !trialValid,
    expiresAtMs: effectiveExpiry,
    daysRemaining,
  };
}

module.exports = {
  ALLOWED_COMMANDS,
  setApiHeaders,
  handleOptions,
  sendJson,
  parseBody,
  getBearerToken,
  timingSafeEqualStr,
  getAllowedAdminEmails,
  isAllowedAdminEmail,
  issueHubToken,
  verifyHubToken,
  requireHubAdmin,
  evaluateSubscription,
};
