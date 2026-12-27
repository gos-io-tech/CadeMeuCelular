const crypto = require("crypto");
const {
  ALLOWED_COMMANDS,
  sendJson,
  timingSafeEqualStr,
  evaluateSubscription,
} = require("../lib/security");
const {
  normalizeWhatsAppPhone,
  expandBrazilPhoneVariants,
  verifyWhatsAppPin,
  verifyMetaSignature,
  parseWhatsAppCommand,
  buildHelpMessage,
  sendWhatsAppText,
} = require("../lib/whatsapp");

const MAX_FAILED_PIN_ATTEMPTS = 5;
const LOCKOUT_MS = 15 * 60 * 1000; // 15 minutos
const MAX_MESSAGE_AGE_SEC = 300; // 5 minutos

function readRawBody(req) {
  return new Promise((resolve, reject) => {
    if (Buffer.isBuffer(req.body)) return resolve(req.body);
    if (typeof req.body === "string") return resolve(Buffer.from(req.body, "utf8"));
    if (req.body && typeof req.body === "object") {
      return resolve(Buffer.from(JSON.stringify(req.body), "utf8"));
    }
    const chunks = [];
    req.on("data", (chunk) => chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk)));
    req.on("end", () => resolve(Buffer.concat(chunks)));
    req.on("error", reject);
  });
}

function getQueryParam(req, name) {
  if (req.query && typeof req.query[name] !== "undefined") {
    return String(req.query[name]);
  }
  try {
    const parsed = new URL(req.url || "/", "https://localhost");
    return String(parsed.searchParams.get(name) || "");
  } catch {
    return "";
  }
}

function toMillis(ts) {
  if (!ts) return 0;
  if (typeof ts === "number") return ts;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts._seconds === "number") return ts._seconds * 1000;
  return 0;
}

function formatDateBr(ms) {
  if (!ms) return "sem registro";
  return new Date(ms).toLocaleString("pt-BR", {
    timeZone: "America/Sao_Paulo",
    day: "2-digit",
    month: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function formatDeviceLocationLines(dev) {
  const lat = Number(dev.lastLat || 0);
  const lng = Number(dev.lastLng || 0);
  if (!lat && !lng) {
    return ["📍 Localizacao: ainda sem coordenadas salvas."];
  }
  const acc = Number(dev.lastAccuracy || 0);
  const mapsUrl = `https://maps.google.com/?q=${lat.toFixed(6)},${lng.toFixed(6)}`;
  const lines = [
    `📍 Coordenadas: ${lat.toFixed(5)}, ${lng.toFixed(5)}${acc > 0 ? ` (±${Math.round(acc)}m)` : ""}`,
  ];
  if (dev.lastAddress) {
    lines.push(`🗺️ Endereco: ${dev.lastAddress}`);
  }
  lines.push(`🔗 Mapa: ${mapsUrl}`);
  if (dev.lastLocationAt) {
    lines.push(`🕒 Posicao em: ${formatDateBr(toMillis(dev.lastLocationAt))}`);
  }
  return lines;
}

async function claimMessageOnce(db, admin, messageId) {
  if (!messageId) return true;
  const safeId = String(messageId).replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 120);
  const ref = db.collection("whatsappProcessedMessages").doc(safeId);
  try {
    await ref.create({
      createdAt: admin.firestore.Timestamp.now(),
    });
    return true;
  } catch (err) {
    // Codigo 6 = ALREADY_EXISTS no Firestore gRPC
    if (err && (err.code === 6 || String(err.message || "").includes("ALREADY_EXISTS"))) {
      return false;
    }
    throw err;
  }
}

async function checkRateLimit(db, phoneKey) {
  const ref = db.collection("whatsappRateLimits").doc(phoneKey);
  const snap = await ref.get();
  if (!snap.exists) return { locked: false, remainingMinutes: 0 };
  const data = snap.data() || {};
  const lockedUntilMs = toMillis(data.lockedUntil);
  if (lockedUntilMs > Date.now()) {
    const remainingMinutes = Math.max(1, Math.ceil((lockedUntilMs - Date.now()) / 60000));
    return { locked: true, remainingMinutes };
  }
  return { locked: false, remainingMinutes: 0 };
}

async function recordFailedPin(db, admin, phoneKey) {
  const ref = db.collection("whatsappRateLimits").doc(phoneKey);
  const snap = await ref.get();
  const prev = snap.exists ? snap.data() || {} : {};
  const lastFailMs = toMillis(prev.lastFailedAt);
  const withinWindow = lastFailMs > Date.now() - LOCKOUT_MS;
  const attempts = (withinWindow ? Number(prev.failedAttempts || 0) : 0) + 1;
  const lockedUntil =
    attempts >= MAX_FAILED_PIN_ATTEMPTS
      ? admin.firestore.Timestamp.fromMillis(Date.now() + LOCKOUT_MS)
      : null;

  await ref.set({
    failedAttempts: attempts,
    lastFailedAt: admin.firestore.Timestamp.now(),
    lockedUntil,
  });
  return { attempts, isLockedNow: Boolean(lockedUntil) };
}

async function clearRateLimit(db, phoneKey) {
  await db.collection("whatsappRateLimits").doc(phoneKey).delete().catch(() => {});
}

async function waitForCommandResult(cmdRef, maxWaitMs = 4500, intervalMs = 750) {
  const deadline = Date.now() + maxWaitMs;
  while (Date.now() < deadline) {
    await new Promise((r) => setTimeout(r, intervalMs));
    const snap = await cmdRef.get();
    if (!snap.exists) return null;
    const data = snap.data() || {};
    if (data.status === "DONE" || data.status === "FAILED") {
      return data;
    }
  }
  return null;
}

async function handleIncomingMessage(db, admin, msg) {
  const senderRaw = msg.from;
  const sender = normalizeWhatsAppPhone(senderRaw);
  const textBody = msg?.text?.body || "";
  if (!sender || !textBody) return;

  // Ignora mensagens antigas de reentrega tardia (> 5 min)
  const msgTs = Number(msg.timestamp || 0);
  if (msgTs > 0 && Math.abs(Date.now() / 1000 - msgTs) > MAX_MESSAGE_AGE_SEC) {
    return;
  }

  // Deduplicacao por message.id da Meta
  const claimed = await claimMessageOnce(db, admin, msg.id);
  if (!claimed) return;

  const supportBaseUrl = String(process.env.GOS_SUPPORT_URL || "https://cademeucelular.vercel.app/suporte").replace(/\/+$/, "");

  // Transicao suave: se um usuario antigo do CaronaPaga mandar mensagem para este numero,
  // redireciona imediatamente para a Central de Suporte Unificada GOS.
  if (/carona\s*paga|carona\s*pay|caronaspu/i.test(textBody)) {
    await sendWhatsAppText(
      sender,
      [
        "🚗 *Atendimento CaronaPaga mudou para a Central de Suporte Online!*",
        "",
        "Este numero agora e exclusivo para comandos automaticos do app *CadeMeuCelular*.",
        "Para falar com nossa equipe do *CaronaPaga*, abra seu chamado rapidamente pelo link abaixo:",
        `👉 ${supportBaseUrl}?app=caronapaga`,
      ].join("\n"),
    );
    return;
  }

  const parsed = parseWhatsAppCommand(textBody);
  if (parsed.kind === "HELP") {
    await sendWhatsAppText(
      sender,
      `${buildHelpMessage()}\n\n🎧 Precisa de suporte (CaronaPaga, CadeMeuCelular ou outros apps GOS)?\n👉 ${supportBaseUrl}`,
    );
    return;
  }

  if (parsed.kind === "INVALID") {
    let hint = "Nao entendi o comando. Envie *ajuda* para ver a lista completa.";
    if (parsed.reason === "MISSING_OR_INVALID_PIN") {
      hint = `Informe seu PIN numerico (4 a 8 digitos) apos o comando.\nExemplo: *${parsed.verb || "localizar"} 1234*`;
    } else if (parsed.reason === "MISSING_MESSAGE") {
      hint = "Escreva o texto da mensagem apos o PIN.\nExemplo: *mensagem 1234 Celular perdido, ligue para o dono!*";
    }
    await sendWhatsAppText(
      sender,
      `⚠️ ${hint}\n\n🎧 Para atendimento humano / suporte (CaronaPaga, CadeMeuCelular e outros apps GOS), acesse:\n👉 ${supportBaseUrl}`,
    );
    return;
  }

  // Protecao contra forca bruta de PIN (por remetente e tambem por e-mail alvo)
  const emailRateKey = parsed.targetEmail
    ? `email_${crypto.createHash("sha256").update(parsed.targetEmail, "utf8").digest("hex").slice(0, 32)}`
    : "";

  const rate = await checkRateLimit(db, sender);
  const emailRate = emailRateKey ? await checkRateLimit(db, emailRateKey) : { locked: false, remainingMinutes: 0 };
  if (rate.locked || emailRate.locked) {
    const waitMin = Math.max(rate.remainingMinutes || 0, emailRate.remainingMinutes || 0, 1);
    await sendWhatsAppText(
      sender,
      `🔒 Muitas tentativas de PIN incorretas. Aguarde ${waitMin} min para tentar novamente.`,
    );
    return;
  }

  let matchedUser = null;

  if (parsed.targetEmail) {
    // Acionamento universal a partir do celular de qualquer amigo usando e-mail + PIN
    let candidateUser = null;
    try {
      const authUser = await admin.auth().getUserByEmail(parsed.targetEmail);
      if (authUser && authUser.uid) {
        const userSnap = await db.collection("users").doc(authUser.uid).get();
        if (userSnap.exists) {
          candidateUser = { uid: authUser.uid, data: userSnap.data() || {} };
        }
      }
    } catch {
      // Nao expoe se o e-mail existe ou nao (anti-enumeracao)
      candidateUser = null;
    }

    if (
      candidateUser &&
      candidateUser.data.whatsappEnabled === true &&
      typeof candidateUser.data.whatsappPinHash === "string" &&
      candidateUser.data.whatsappPinHash.length === 64 &&
      verifyWhatsAppPin(candidateUser.uid, parsed.pin, candidateUser.data.whatsappPinHash)
    ) {
      matchedUser = candidateUser;
    } else {
      const failSender = await recordFailedPin(db, admin, sender);
      const failEmail = await recordFailedPin(db, admin, emailRateKey);
      const lockedNow = failSender.isLockedNow || failEmail.isLockedNow;
      const remaining = Math.max(
        0,
        MAX_FAILED_PIN_ATTEMPTS - Math.max(failSender.attempts, failEmail.attempts),
      );
      await sendWhatsAppText(
        sender,
        lockedNow
          ? "🔒 E-mail ou PIN incorreto. Acesso temporariamente bloqueado por 15 minutos por seguranca."
          : `❌ E-mail ou PIN incorreto (ou comandos por WhatsApp desativados nesta conta). Tentativas restantes: ${remaining}.`,
      );
      return;
    }
  } else {
    // Localiza contas vinculadas a este numero autorizado (considerando 9o digito no Brasil)
    const variants = expandBrazilPhoneVariants(sender);
    const usersSnap = await db
      .collection("users")
      .where("whatsappPhones", "array-contains-any", variants)
      .limit(5)
      .get();

    const enabledUsers = usersSnap.docs
      .map((doc) => ({ uid: doc.id, data: doc.data() || {} }))
      .filter((u) => u.data.whatsappEnabled === true && typeof u.data.whatsappPinHash === "string" && u.data.whatsappPinHash.length === 64);

    if (enabledUsers.length === 0) {
      await sendWhatsAppText(
        sender,
        [
          "🛡️ Este numero nao esta na lista de contatos autorizados do *CadeMeuCelular*.",
          "",
          "📲 *Esta usando o celular de um amigo?*",
          "Envie o comando com o seu e-mail da conta + PIN:",
          "Ex.: `bip seu@email.com 1234` ou `localizar seu@email.com 1234`",
          "",
          "Para autorizar este numero sem precisar digitar e-mail: abra o app *CadeMeuCelular* -> *Cofre B.O.* -> *Comandos por WhatsApp*.",
          "",
          "🎧 Precisa de suporte para CaronaPaga, CadeMeuCelular ou outros apps GOS?",
          `👉 ${supportBaseUrl}`,
        ].join("\n"),
      );
      return;
    }

    matchedUser = enabledUsers.find((u) => verifyWhatsAppPin(u.uid, parsed.pin, u.data.whatsappPinHash)) || null;
    if (!matchedUser) {
      const fail = await recordFailedPin(db, admin, sender);
      const remaining = Math.max(0, MAX_FAILED_PIN_ATTEMPTS - fail.attempts);
      await sendWhatsAppText(
        sender,
        fail.isLockedNow
          ? "🔒 PIN incorreto. Acesso temporariamente bloqueado por 15 minutos por seguranca."
          : `❌ PIN incorreto. Tentativas restantes antes do bloqueio temporario: ${remaining}.`,
      );
      return;
    }
  }

  await clearRateLimit(db, sender);
  if (emailRateKey) {
    await clearRateLimit(db, emailRateKey);
  }

  const { uid, data: userData } = matchedUser;
  const userRef = db.collection("users").doc(uid);

  // Carrega dispositivos da conta ordenados pelo mais recentemente ativo
  const devSnap = await userRef.collection("devices").get();
  const devices = devSnap.docs
    .map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => toMillis(b.lastSeenAt) - toMillis(a.lastSeenAt));

  if (devices.length === 0) {
    await sendWhatsAppText(
      sender,
      "📱 Nenhum smartphone sincronizado nesta conta ainda. Abra o app *CadeMeuCelular* no celular para sincronizar.",
    );
    return;
  }

  if (parsed.kind === "LIST_DEVICES") {
    const lines = ["📱 *Seus aparelhos protegidos:*", ""];
    devices.forEach((d, idx) => {
      const bat = Number(d.batteryLevel ?? -1);
      const batTxt = bat >= 0 ? `${bat}%` : "--";
      const lostTag = d.isLostMode ? " 🚨 MODO PERDIDO" : "";
      lines.push(`*#${idx + 1}* — ${d.alias || d.model || d.id} (🔋 ${batTxt})${lostTag}`);
    });
    lines.push("", "Para escolher um aparelho especifico, use `#numero`. Ex.: `tocar 1234 #2`");
    await sendWhatsAppText(sender, lines.join("\n"));
    return;
  }

  const targetDevice = devices[parsed.deviceIndex - 1] || devices[0];
  const deviceLabel = targetDevice.alias || targetDevice.model || targetDevice.id;

  if (parsed.kind === "STATUS") {
    const bat = Number(targetDevice.batteryLevel ?? -1);
    const lines = [
      `📱 *Status — ${deviceLabel}*`,
      `• Bateria: ${bat >= 0 ? `${bat}%${targetDevice.isCharging ? " ⚡ carregando" : ""}` : "desconhecida"}`,
      `• Modo Perdido: ${targetDevice.isLostMode ? "🔴 ATIVO" : "🟢 Normal"}`,
      `• Sirene: ${targetDevice.isAlarmActive ? "🔊 Tocando" : "Silenciosa"}`,
      `• Visto por ultimo: ${formatDateBr(toMillis(targetDevice.lastSeenAt))}`,
      ...formatDeviceLocationLines(targetDevice),
    ];
    await sendWhatsAppText(sender, lines.join("\n"));
    return;
  }

  // Comandos remotos de acao
  const cmdType = parsed.type;
  if (!ALLOWED_COMMANDS.has(cmdType)) {
    await sendWhatsAppText(sender, "⚠️ Comando nao suportado.");
    return;
  }

  const access = evaluateSubscription(userData);
  const allowWhenExpired = cmdType === "STOP_ALARM" || cmdType === "STOP_LOST_MODE";
  if (!access.hasActiveProtection && !allowWhenExpired) {
    await sendWhatsAppText(
      sender,
      "🔒 Sua assinatura anual do *CadeMeuCelular* expirou. Renove pelo aplicativo Android para reativar os comandos remotos.",
    );
    return;
  }

  const now = admin.firestore.Timestamp.now();
  const deviceRef = userRef.collection("devices").doc(targetDevice.id);
  const payloadPhone = String(userData.trustedContactPhone || "").trim().slice(0, 30);
  const payloadMessage = String(parsed.payloadMessage || "").trim().slice(0, 300);

  const cmdRef = deviceRef.collection("commands").doc();
  await cmdRef.set({
    uid,
    type: cmdType,
    payloadMessage,
    payloadPhone,
    status: "PENDING",
    resultNote: "",
    createdAt: now,
    executedAt: null,
  });

  const { sendHighPriorityCommandPush } = require("../lib/firebaseAdmin");
  const pushResult = await sendHighPriorityCommandPush(targetDevice.fcmToken, {
    commandId: cmdRef.id,
    uid,
    type: cmdType,
    payloadMessage,
    payloadPhone,
  });

  // Para LOCATE_NOW, aguarda alguns segundos pelo retorno de GPS do aparelho
  if (cmdType === "LOCATE_NOW" && pushResult.sent) {
    const doneCmd = await waitForCommandResult(cmdRef, 4500, 750);
    if (doneCmd && doneCmd.status === "DONE") {
      const freshDevSnap = await deviceRef.get();
      const freshDev = freshDevSnap.exists ? freshDevSnap.data() || targetDevice : targetDevice;
      const lines = [
        `🛰️ *Localizacao atualizada — ${deviceLabel}*`,
        ...formatDeviceLocationLines(freshDev),
      ];
      await sendWhatsAppText(sender, lines.join("\n"));
      return;
    }
    if (doneCmd && doneCmd.status === "FAILED") {
      await sendWhatsAppText(
        sender,
        `⚠️ *${deviceLabel}* nao conseguiu obter GPS agora: ${doneCmd.resultNote || "sinal indisponivel"}.\n\nUltima posicao salva:\n${formatDeviceLocationLines(targetDevice).join("\n")}`,
      );
      return;
    }
  }

  const friendlyAction = {
    RING_ALARM: "🚨 Sirene em volume maximo",
    STOP_ALARM: "🔇 Silenciar sirene",
    LOCATE_NOW: "🛰️ Capturar localizacao GPS",
    START_LOST_MODE: "📡 Ativar Modo Perdido (GPS a cada 30s)",
    STOP_LOST_MODE: "✅ Desativar Modo Perdido",
    SHOW_MESSAGE: "💬 Exibir mensagem na tela",
    LOCK_NOW: "🔒 Bloquear tela imediatamente",
  }[cmdType] || cmdType;

  const replyLines = [
    `✅ *Comando enviado para ${deviceLabel}*`,
    `• Acao: ${friendlyAction}`,
    pushResult.sent
      ? "• Entrega: Push de alta prioridade disparado agora."
      : "• Entrega: Na fila (sera executado assim que o celular ficar online).",
  ];

  if (cmdType === "LOCATE_NOW") {
    replyLines.push("", "Envie *status SEU_PIN* em ~10 segundos para ver a nova posicao.", ...formatDeviceLocationLines(targetDevice));
  }

  await sendWhatsAppText(sender, replyLines.join("\n"));
}

async function handler(req, res) {
  if (req.method === "GET") {
    const mode = getQueryParam(req, "hub.mode");
    const token = getQueryParam(req, "hub.verify_token");
    const challenge = getQueryParam(req, "hub.challenge");
    const expectedToken = String(process.env.WHATSAPP_VERIFY_TOKEN || "").trim();

    if (mode === "subscribe" && expectedToken && timingSafeEqualStr(token, expectedToken)) {
      res.status(200).setHeader("Content-Type", "text/plain; charset=utf-8");
      res.end(challenge);
      return;
    }
    return sendJson(res, 403, { error: "Falha na verificacao do webhook WhatsApp." });
  }

  if (req.method !== "POST") {
    return sendJson(res, 405, { error: "Metodo nao permitido." });
  }

  try {
    const rawBody = await readRawBody(req);
    const appSecret = String(process.env.WHATSAPP_APP_SECRET || "").trim();
    if (appSecret) {
      const signature = req.headers["x-hub-signature-256"] || "";
      if (!verifyMetaSignature(rawBody, signature, appSecret)) {
        return sendJson(res, 401, { error: "Assinatura Meta X-Hub-Signature-256 invalida." });
      }
    }

    let payload = {};
    try {
      payload = JSON.parse(rawBody.toString("utf8") || "{}");
    } catch {
      return sendJson(res, 400, { error: "JSON invalido." });
    }

    const entries = Array.isArray(payload.entry) ? payload.entry : [];
    const incomingTextMessages = [];
    for (const entry of entries) {
      const changes = Array.isArray(entry.changes) ? entry.changes : [];
      for (const change of changes) {
        const value = change?.value || {};
        const messages = Array.isArray(value.messages) ? value.messages : [];
        for (const msg of messages) {
          if (msg && msg.type === "text" && msg.from && msg.text?.body) {
            incomingTextMessages.push(msg);
          }
        }
      }
    }

    if (incomingTextMessages.length === 0) {
      return sendJson(res, 200, { ok: true, processed: 0 });
    }

    const { getFirebaseAdmin, getDb } = require("../lib/firebaseAdmin");
    const admin = getFirebaseAdmin();
    const db = getDb();

    for (const msg of incomingTextMessages) {
      await handleIncomingMessage(db, admin, msg).catch((err) => {
        console.error("[whatsapp-webhook] erro ao processar mensagem:", err?.message || err);
      });
    }

    return sendJson(res, 200, { ok: true, processed: incomingTextMessages.length });
  } catch (err) {
    console.error("[whatsapp-webhook] erro fatal:", err?.message || err);
    return sendJson(res, 500, { error: err.message || "Erro interno no webhook WhatsApp." });
  }
}

handler.config = {
  api: {
    bodyParser: false,
  },
};

module.exports = handler;
