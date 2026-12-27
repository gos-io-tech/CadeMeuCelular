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

const PLAN_CATALOG = [
  {
    id: "pass_24h",
    title: "Acao Unica (24 horas)",
    priceBrl: 20.0,
    durationHours: 24,
    maxAccounts: 1,
    validityLabel: "Validade de 24 horas",
  },
  {
    id: "individual",
    title: "Individual (Anual)",
    priceBrl: 50.0,
    durationHours: 365 * 24,
    maxAccounts: 1,
    validityLabel: "Validade de 1 ano (1 conta)",
  },
  {
    id: "family",
    title: "Familiar (Anual — 3 contas)",
    priceBrl: 70.0,
    durationHours: 365 * 24,
    maxAccounts: 3,
    validityLabel: "Validade de 1 ano (ate 3 contas)",
  },
];

function getPlanById(raw) {
  const id = String(raw || "").trim().toLowerCase();
  if (id === "pass_24h" || id === "24h" || id === "unica") return PLAN_CATALOG[0];
  if (id === "individual" || id === "annual" || id === "anual") return PLAN_CATALOG[1];
  if (id === "family" || id === "familiar") return PLAN_CATALOG[2];
  return null;
}

function crc16Ccitt(str) {
  const buf = Buffer.from(str, "utf8");
  let crc = 0xffff;
  for (let i = 0; i < buf.length; i += 1) {
    crc ^= buf[i] << 8;
    for (let bit = 0; bit < 8; bit += 1) {
      crc = (crc & 0x8000) !== 0 ? ((crc << 1) ^ 0x1021) & 0xffff : (crc << 1) & 0xffff;
    }
  }
  return crc.toString(16).toUpperCase().padStart(4, "0");
}

function tlv(id, val) {
  const s = String(val || "");
  const len = String(Buffer.byteLength(s, "utf8")).padStart(2, "0");
  return `${id}${len}${s}`;
}

function buildPixBrCode({ pixKey, merchantName = "GOS APPS", merchantCity = "PASSOS", amountBrl, txId = "CMC", description = "" }) {
  const key = String(pixKey || "").trim();
  if (!key) return "";
  const cleanAscii = (v, max) =>
    String(v || "")
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .replace(/[^A-Za-z0-9 .\-/]/g, "")
      .trim()
      .slice(0, max)
      .toUpperCase();

  const name = cleanAscii(merchantName || "GOS APPS", 25);
  const city = cleanAscii(merchantCity || "PASSOS", 15);
  const tx = String(txId || "CMC").replace(/[^A-Za-z0-9]/g, "").slice(0, 25).toUpperCase() || "CMC";
  const desc = cleanAscii(description, 40);

  const mai = tlv("26", tlv("00", "br.gov.bcb.pix") + tlv("01", key) + (desc ? tlv("02", desc) : ""));
  const amt = Math.max(0.01, Number(amountBrl || 0)).toFixed(2);
  const add = tlv("62", tlv("05", tx));
  const payload =
    tlv("00", "01") +
    mai +
    tlv("52", "0000") +
    tlv("53", "986") +
    tlv("54", amt) +
    tlv("58", "BR") +
    tlv("59", name) +
    tlv("60", city) +
    add +
    "6304";
  return payload + crc16Ccitt(payload);
}

/**
 * Avalia se o perfil do usuario possui teste gratis, Passe 24h ou assinatura anual vigente.
 * Espelha exatamente a regra do app Android (`SubscriptionAccessState.evaluate`).
 */
function evaluateSubscription(userDoc, nowMs = Date.now()) {
  if (!userDoc || typeof userDoc !== "object") {
    return {
      hasActiveProtection: false,
      isTrial: false,
      isPaidActive: false,
      isPass24h: false,
      isFamily: false,
      isExpired: true,
      planType: "expired",
      daysRemaining: 0,
      hoursRemaining: 0,
    };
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
  const plan = getPlanById(userDoc.planType);

  const paidValid = status === "active" && paidUntilMs > nowMs;
  const trialValid = !paidValid && trialEndsAtMs > nowMs && status !== "expired";
  const effectiveExpiry = paidValid ? paidUntilMs : trialValid ? trialEndsAtMs : Math.max(paidUntilMs, trialEndsAtMs);
  const remMs = Math.max(0, effectiveExpiry - nowMs);
  const dayMs = 24 * 60 * 60 * 1000;
  const daysRemaining = remMs === 0 ? 0 : Math.ceil(remMs / dayMs);
  const hoursRemaining = Math.floor(remMs / (60 * 60 * 1000));

  return {
    hasActiveProtection: paidValid || trialValid,
    isTrial: trialValid,
    isPaidActive: paidValid,
    isPass24h: paidValid && plan?.id === "pass_24h",
    isFamily: paidValid && plan?.id === "family",
    isExpired: !paidValid && !trialValid,
    planType: paidValid ? plan?.id || String(userDoc.planType || "individual") : trialValid ? "trial" : "expired",
    expiresAtMs: effectiveExpiry,
    daysRemaining,
    hoursRemaining,
  };
}

module.exports = {
  ALLOWED_COMMANDS,
  PLAN_CATALOG,
  getPlanById,
  buildPixBrCode,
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
