const crypto = require("crypto");
const { timingSafeEqualStr } = require("./security");

const SUPPORTED_APPS = [
  { id: "caronapaga", name: "CaronaPaga", aliases: ["caronapay", "caronaspu", "carona"] },
  { id: "cademeucelular", name: "CadeMeuCelular", aliases: ["cmc", "cade"] },
  { id: "lovepay", name: "LovePay / NaArea", aliases: ["naarea", "love"] },
  { id: "vendapay", name: "VendaPay", aliases: ["venda", "marketplace"] },
  { id: "premiacity", name: "PremiaCity", aliases: ["premia"] },
  { id: "sextamobile", name: "SextaMobile", aliases: ["sexta"] },
  { id: "outro", name: "Outro App GOS", aliases: ["other", "geral", "gos"] },
];

const TICKET_CATEGORIES = new Set([
  "duvida",
  "problema_tecnico",
  "pagamento",
  "conta",
  "denuncia",
  "sugestao",
]);

const TICKET_STATUSES = new Set(["OPEN", "IN_PROGRESS", "RESOLVED"]);

const MAX_MESSAGES_PER_TICKET = 50;

function normalizeAppId(raw) {
  const clean = String(raw || "")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]/g, "");
  if (!clean) return "outro";
  for (const app of SUPPORTED_APPS) {
    if (app.id === clean || app.aliases.includes(clean)) {
      return app.id;
    }
  }
  return "outro";
}

function getAppName(appId) {
  const found = SUPPORTED_APPS.find((a) => a.id === appId);
  return found ? found.name : "Outro App GOS";
}

function generateProtocol() {
  const num = crypto.randomInt(100000, 999999);
  return `GOS-${num}`;
}

function generateAccessSecret() {
  return crypto.randomBytes(12).toString("hex");
}

function hashAccessSecret(protocol, secret) {
  const cleanProtocol = String(protocol || "").trim().toUpperCase();
  const cleanSecret = String(secret || "").trim();
  if (!cleanProtocol || !cleanSecret) return "";
  return crypto.createHash("sha256").update(`${cleanProtocol}:${cleanSecret}`, "utf8").digest("hex");
}

function normalizeContactForCompare(raw) {
  const trimmed = String(raw || "").trim().toLowerCase();
  if (!trimmed) return "";
  if (trimmed.includes("@")) return trimmed;
  return trimmed.replace(/\D+/g, "");
}

function extractContactLast4(raw) {
  const digits = String(raw || "").replace(/\D+/g, "");
  return digits.length >= 4 ? digits.slice(-4) : "";
}

function verifyTicketAccess(ticketDoc, { secret = "", contact = "" } = {}) {
  if (!ticketDoc || typeof ticketDoc !== "object") return false;
  const cleanSecret = String(secret || "").trim();
  if (cleanSecret && ticketDoc.accessSecretHash) {
    const computed = hashAccessSecret(ticketDoc.protocol, cleanSecret);
    if (computed && timingSafeEqualStr(computed, ticketDoc.accessSecretHash)) {
      return true;
    }
  }
  const cleanContact = normalizeContactForCompare(contact);
  const storedContact = normalizeContactForCompare(ticketDoc.requesterContact);
  if (cleanContact && storedContact) {
    if (cleanContact === storedContact) return true;
    // Permite conferencia pelos ultimos 8+ digitos (ex.: com/sem DDI 55)
    if (!cleanContact.includes("@") && !storedContact.includes("@")) {
      if (cleanContact.length >= 8 && storedContact.endsWith(cleanContact.slice(-8))) {
        return true;
      }
    }
  }
  return false;
}

function validateNewTicketInput(body) {
  const b = body && typeof body === "object" ? body : {};
  // Honeypot anti-spam
  if (String(b.website || "").trim()) {
    return { ok: false, error: "Requisicao rejeitada." };
  }

  const appId = normalizeAppId(b.appId || b.app);
  const categoryRaw = String(b.category || "duvida").trim().toLowerCase();
  const category = TICKET_CATEGORIES.has(categoryRaw) ? categoryRaw : "duvida";
  const subject = String(b.subject || "").trim().slice(0, 120);
  const message = String(b.message || "").trim().slice(0, 1500);
  const requesterName = String(b.requesterName || b.name || "").trim().slice(0, 80);
  const requesterContact = String(b.requesterContact || b.contact || "").trim().slice(0, 120);
  const requesterCity = String(b.requesterCity || b.city || "").trim().slice(0, 80);
  const requesterMeta = String(b.requesterMeta || b.meta || "").trim().slice(0, 200);

  if (requesterName.length < 2) {
    return { ok: false, error: "Informe seu nome (minimo 2 caracteres)." };
  }
  if (requesterContact.length < 5) {
    return { ok: false, error: "Informe um telefone ou e-mail para identificacao do chamado." };
  }
  if (subject.length < 3) {
    return { ok: false, error: "Informe um assunto curto para o chamado." };
  }
  if (message.length < 5) {
    return { ok: false, error: "Descreva sua duvida ou problema com pelo menos 5 caracteres." };
  }

  return {
    ok: true,
    data: {
      appId,
      appName: getAppName(appId),
      category,
      subject,
      message,
      requesterName,
      requesterContact,
      requesterCity,
      requesterMeta,
      contactLast4: extractContactLast4(requesterContact),
    },
  };
}

function toMillis(ts) {
  if (!ts) return 0;
  if (typeof ts === "number") return ts;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts._seconds === "number") return ts._seconds * 1000;
  return 0;
}

function sanitizeTicketForPublic(doc) {
  if (!doc || typeof doc !== "object") return null;
  return {
    protocol: doc.protocol || "",
    appId: doc.appId || "outro",
    appName: doc.appName || getAppName(doc.appId),
    category: doc.category || "duvida",
    subject: doc.subject || "",
    status: doc.status || "OPEN",
    requesterName: doc.requesterName || "",
    requesterCity: doc.requesterCity || "",
    unreadByUser: Boolean(doc.unreadByUser),
    messages: Array.isArray(doc.messages) ? doc.messages : [],
    createdAtMs: toMillis(doc.createdAt),
    updatedAtMs: toMillis(doc.updatedAt),
    resolvedAtMs: toMillis(doc.resolvedAt),
  };
}

function sanitizeTicketForAdmin(doc) {
  if (!doc || typeof doc !== "object") return null;
  return {
    ...sanitizeTicketForPublic(doc),
    requesterContact: doc.requesterContact || "",
    requesterMeta: doc.requesterMeta || "",
    unreadByAdmin: Boolean(doc.unreadByAdmin),
  };
}

module.exports = {
  SUPPORTED_APPS,
  TICKET_CATEGORIES,
  TICKET_STATUSES,
  MAX_MESSAGES_PER_TICKET,
  normalizeAppId,
  getAppName,
  generateProtocol,
  generateAccessSecret,
  hashAccessSecret,
  verifyTicketAccess,
  validateNewTicketInput,
  sanitizeTicketForPublic,
  sanitizeTicketForAdmin,
  toMillis,
};
