const crypto = require("crypto");
const { timingSafeEqualStr } = require("./security");

const GRAPH_API_VERSION = process.env.WHATSAPP_GRAPH_VERSION || "v22.0";

const COMMAND_ALIASES = {
  tocar: { kind: "REMOTE", type: "RING_ALARM" },
  sirene: { kind: "REMOTE", type: "RING_ALARM" },
  alarme: { kind: "REMOTE", type: "RING_ALARM" },
  ring: { kind: "REMOTE", type: "RING_ALARM" },
  bip: { kind: "REMOTE", type: "RING_ALARM" },
  bipar: { kind: "REMOTE", type: "RING_ALARM" },
  apitar: { kind: "REMOTE", type: "RING_ALARM" },

  parar: { kind: "REMOTE", type: "STOP_ALARM" },
  silenciar: { kind: "REMOTE", type: "STOP_ALARM" },
  silencio: { kind: "REMOTE", type: "STOP_ALARM" },
  stop: { kind: "REMOTE", type: "STOP_ALARM" },

  localizar: { kind: "REMOTE", type: "LOCATE_NOW" },
  gps: { kind: "REMOTE", type: "LOCATE_NOW" },
  onde: { kind: "REMOTE", type: "LOCATE_NOW" },
  mapa: { kind: "REMOTE", type: "LOCATE_NOW" },
  locate: { kind: "REMOTE", type: "LOCATE_NOW" },

  perdido: { kind: "REMOTE", type: "START_LOST_MODE" },
  roubo: { kind: "REMOTE", type: "START_LOST_MODE" },
  roubado: { kind: "REMOTE", type: "START_LOST_MODE" },
  lost: { kind: "REMOTE", type: "START_LOST_MODE" },

  achei: { kind: "REMOTE", type: "STOP_LOST_MODE" },
  encontrei: { kind: "REMOTE", type: "STOP_LOST_MODE" },
  desativar: { kind: "REMOTE", type: "STOP_LOST_MODE" },

  bloquear: { kind: "REMOTE", type: "LOCK_NOW" },
  trancar: { kind: "REMOTE", type: "LOCK_NOW" },
  lock: { kind: "REMOTE", type: "LOCK_NOW" },

  mensagem: { kind: "REMOTE", type: "SHOW_MESSAGE", requiresText: true },
  msg: { kind: "REMOTE", type: "SHOW_MESSAGE", requiresText: true },
  aviso: { kind: "REMOTE", type: "SHOW_MESSAGE", requiresText: true },
  tela: { kind: "REMOTE", type: "SHOW_MESSAGE", requiresText: true },

  status: { kind: "STATUS" },
  dispositivos: { kind: "LIST_DEVICES" },
  aparelhos: { kind: "LIST_DEVICES" },
  celulares: { kind: "LIST_DEVICES" },
  lista: { kind: "LIST_DEVICES" },
};

const HELP_KEYWORDS = new Set(["ajuda", "menu", "comandos", "help", "oi", "ola", "?"]);

/** Remove acentos e normaliza para caixa baixa. */
function stripAccents(str) {
  return String(str || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .trim();
}

/**
 * Normaliza telefone para formato apenas digitos E.164 (ex.: 5511999998888).
 * Numeros brasileiros informados com 10 ou 11 digitos recebem automaticamente o DDI 55.
 */
function normalizeWhatsAppPhone(raw) {
  let digits = String(raw || "").replace(/\D+/g, "");
  if (digits.startsWith("00")) {
    digits = digits.slice(2);
  }
  if (digits.length === 10 || digits.length === 11) {
    digits = `55${digits}`;
  }
  if (digits.length < 10 || digits.length > 15) {
    return "";
  }
  return digits;
}

/**
 * Gera variantes com/sem o 9o digito para celulares brasileiros (DDI 55),
 * pois a WhatsApp Cloud API pode entregar o remetente com 12 ou 13 digitos.
 */
function expandBrazilPhoneVariants(raw) {
  const base = normalizeWhatsAppPhone(raw);
  if (!base) return [];
  const variants = new Set([base]);

  if (base.startsWith("55")) {
    const ddd = base.slice(2, 4);
    const local = base.slice(4);
    if (local.length === 9 && local.startsWith("9")) {
      variants.add(`55${ddd}${local.slice(1)}`);
    } else if (local.length === 8 && /^[6-9]/.test(local)) {
      variants.add(`55${ddd}9${local}`);
    }
  }
  return Array.from(variants);
}

/** Valida PIN numerico de 4 a 8 digitos. */
function isValidPinFormat(pin) {
  return /^\d{4,8}$/.test(String(pin || "").trim());
}

/** Calcula hash SHA-256 com sal do UID (mesma formula usada no app Android e Web PWA). */
function hashWhatsAppPin(uid, pin) {
  const cleanUid = String(uid || "").trim();
  const cleanPin = String(pin || "").trim();
  if (!cleanUid || !isValidPinFormat(cleanPin)) return "";
  return crypto.createHash("sha256").update(`${cleanUid}:${cleanPin}`, "utf8").digest("hex");
}

function verifyWhatsAppPin(uid, pin, storedHash) {
  if (!storedHash || typeof storedHash !== "string" || storedHash.length !== 64) return false;
  const computed = hashWhatsAppPin(uid, pin);
  if (!computed) return false;
  return timingSafeEqualStr(computed, storedHash.toLowerCase());
}

/** Valida cabecalho `X-Hub-Signature-256` enviado pela Meta no webhook. */
function verifyMetaSignature(rawBodyBuffer, signatureHeader, appSecret) {
  const secret = String(appSecret || "").trim();
  const header = String(signatureHeader || "").trim();
  if (!secret || !header.startsWith("sha256=")) return false;
  const receivedHex = header.slice("sha256=".length).toLowerCase();
  const expectedHex = crypto.createHmac("sha256", secret).update(rawBodyBuffer).digest("hex").toLowerCase();
  return timingSafeEqualStr(receivedHex, expectedHex);
}

/** Valida formato simples de e-mail para acionamento a partir de qualquer celular de amigo. */
function isValidEmailToken(token) {
  const clean = String(token || "").trim().toLowerCase();
  return clean.length >= 5 && clean.length <= 160 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(clean);
}

/**
 * Interpreta uma mensagem de texto recebida no WhatsApp.
 * Exemplos aceitos:
 *   - "ajuda"
 *   - "localizar 1234"
 *   - "bip 1234" / "tocar 1234 #2"
 *   - "bip amigo@email.com 1234" (de qualquer celular, mesmo nao cadastrado)
 *   - "CadeMeuCelular_bip_1234" ou "CadeMeuCelular_bip_amigo@email.com_1234"
 *   - "mensagem 1234 Por favor devolva meu celular!"
 *   - "perdido 1234 Celular extraviado, recompensa!"
 */
function parseWhatsAppCommand(rawText) {
  let original = String(rawText || "").trim();
  if (!original) {
    return { kind: "INVALID", reason: "EMPTY" };
  }

  // Suporta tambem formato compacto por palavra-chave:
  // "CadeMeuCelular_bip_1234" ou "CadeMeuCelular_bip_usuario@email.com_1234"
  const compactMatch = original.match(/^cademeucelular_([a-zA-ZÀ-ÿ]+)_(.+)$/i);
  if (compactMatch) {
    const compactVerb = compactMatch[1];
    const compactRest = compactMatch[2].trim();
    const withEmailAndPin = compactRest.match(/^([^\s@]+@[^\s@]+\.[^\s@]+)_(\d{4,8})(?:_(#\d+))?$/);
    if (withEmailAndPin) {
      original = `${compactVerb} ${withEmailAndPin[1]} ${withEmailAndPin[2]}${withEmailAndPin[3] ? ` ${withEmailAndPin[3]}` : ""}`;
    } else if (/^\d{4,8}(?:_#\d+)?$/.test(compactRest)) {
      original = `${compactVerb} ${compactRest.replace("_", " ")}`;
    }
  }

  const parts = original.split(/\s+/).filter(Boolean);
  const rawVerb = stripAccents(parts[0]).toLowerCase().replace(/^[/#!]+/, "");

  if (HELP_KEYWORDS.has(rawVerb)) {
    return { kind: "HELP" };
  }

  const def = COMMAND_ALIASES[rawVerb];
  if (!def) {
    return { kind: "INVALID", reason: "UNKNOWN_COMMAND", verb: rawVerb };
  }

  let idx = 1;
  let deviceIndex = 1; // 1-based default (dispositivo visto mais recentemente)
  let targetEmail = "";

  // Aceita "#2" ou e-mail antes do PIN (ex.: "bip meu@email.com 1234 #2" ou "status #2 1234")
  while (idx < parts.length) {
    if (/^#\d+$/.test(parts[idx])) {
      deviceIndex = Math.max(1, Number(parts[idx].slice(1)));
      idx += 1;
      continue;
    }
    if (!targetEmail && isValidEmailToken(parts[idx])) {
      targetEmail = parts[idx].trim().toLowerCase();
      idx += 1;
      continue;
    }
    break;
  }

  const pin = parts[idx] || "";
  if (!isValidPinFormat(pin)) {
    return { kind: "INVALID", reason: "MISSING_OR_INVALID_PIN", verb: rawVerb };
  }
  idx += 1;

  // Aceita "#2" ou e-mail tambem logo apos o PIN
  while (idx < parts.length) {
    if (/^#\d+$/.test(parts[idx])) {
      deviceIndex = Math.max(1, Number(parts[idx].slice(1)));
      idx += 1;
      continue;
    }
    if (!targetEmail && isValidEmailToken(parts[idx])) {
      targetEmail = parts[idx].trim().toLowerCase();
      idx += 1;
      continue;
    }
    break;
  }

  const payloadMessage = parts.slice(idx).join(" ").trim().slice(0, 300);
  if (def.requiresText && !payloadMessage) {
    return { kind: "INVALID", reason: "MISSING_MESSAGE", verb: rawVerb };
  }

  return {
    kind: def.kind,
    type: def.type || null,
    pin,
    deviceIndex,
    targetEmail,
    payloadMessage,
  };
}

function buildHelpMessage() {
  return [
    "🛡️ *CadeMeuCelular — Comandos via WhatsApp*",
    "",
    "Do celular de um numero autorizado, envie comando + *PIN* (ex.: `bip 1234`):",
    "• *bip PIN* ou *tocar PIN* — Dispara sirene no volume maximo",
    "• *parar PIN* — Silencia a sirene",
    "• *localizar PIN* — Captura GPS agora",
    "• *bloquear PIN* — Bloqueia a tela imediatamente",
    "• *perdido PIN [msg]* — Ativa Modo Perdido (GPS a cada 30s)",
    "• *achei PIN* — Desativa Modo Perdido e sirene",
    "• *mensagem PIN texto* — Exibe aviso em tela cheia",
    "• *status PIN* — Mostra bateria e ultima localizacao",
    "• *dispositivos PIN* — Lista seus aparelhos (#1, #2...)",
    "",
    "📲 *Usando o celular de um amigo nao cadastrado?*",
    "Informe tambem o seu e-mail da conta: `bip seu@email.com 1234` ou `CadeMeuCelular_bip_seu@email.com_1234`",
    "",
    "Tem mais de 1 celular? Informe o numero do aparelho: `bip 1234 #2`",
  ].join("\n");
}

/** Envia resposta de texto via Meta WhatsApp Cloud API. */
async function sendWhatsAppText(toPhone, bodyText, options = {}) {
  const token = String(options.accessToken || process.env.WHATSAPP_ACCESS_TOKEN || "").trim();
  const phoneNumberId = String(options.phoneNumberId || process.env.WHATSAPP_PHONE_NUMBER_ID || "").trim();
  const to = normalizeWhatsAppPhone(toPhone);

  if (!token || !phoneNumberId || !to) {
    return { sent: false, reason: "whatsapp_not_configured" };
  }

  const url = `https://graph.facebook.com/${GRAPH_API_VERSION}/${encodeURIComponent(phoneNumberId)}/messages`;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 8000);
  try {
    const res = await fetch(url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        messaging_product: "whatsapp",
        recipient_type: "individual",
        to,
        type: "text",
        text: {
          preview_url: true,
          body: String(bodyText || "").slice(0, 4000),
        },
      }),
      signal: controller.signal,
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      return { sent: false, status: res.status, reason: data?.error?.message || `HTTP ${res.status}` };
    }
    return { sent: true, messageId: data?.messages?.[0]?.id || "" };
  } catch (err) {
    return { sent: false, reason: err.message || "fetch_failed" };
  } finally {
    clearTimeout(timer);
  }
}

module.exports = {
  normalizeWhatsAppPhone,
  expandBrazilPhoneVariants,
  isValidPinFormat,
  hashWhatsAppPin,
  verifyWhatsAppPin,
  verifyMetaSignature,
  parseWhatsAppCommand,
  buildHelpMessage,
  sendWhatsAppText,
};
