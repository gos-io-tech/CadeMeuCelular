const crypto = require("crypto");
const { handleOptions, sendJson, parseBody } = require("../lib/security");
const {
  MAX_MESSAGES_PER_TICKET,
  generateProtocol,
  generateAccessSecret,
  hashAccessSecret,
  verifyTicketAccess,
  validateNewTicketInput,
  sanitizeTicketForPublic,
} = require("../lib/support");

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

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;

  try {
    const { getFirebaseAdmin, getDb } = require("../lib/firebaseAdmin");
    const admin = getFirebaseAdmin();
    const db = getDb();

    if (req.method === "GET") {
      const protocol = getQueryParam(req, "protocol").trim().toUpperCase();
      const secret = getQueryParam(req, "secret").trim();
      const contact = getQueryParam(req, "contact").trim();

      if (!/^GOS-\d{6}$/.test(protocol)) {
        return sendJson(res, 400, { error: "Protocolo invalido. Use o formato GOS-123456." });
      }

      const ref = db.collection("supportTickets").doc(protocol);
      const snap = await ref.get();
      if (!snap.exists) {
        return sendJson(res, 404, { error: "Chamado nao encontrado." });
      }

      const ticket = snap.data() || {};
      if (!verifyTicketAccess(ticket, { secret, contact })) {
        return sendJson(res, 403, { error: "Telefone/e-mail ou chave do chamado nao confere." });
      }

      if (ticket.unreadByUser) {
        await ref.set({ unreadByUser: false }, { merge: true }).catch(() => {});
        ticket.unreadByUser = false;
      }

      return sendJson(res, 200, { ok: true, ticket: sanitizeTicketForPublic(ticket) });
    }

    if (req.method !== "POST") {
      return sendJson(res, 405, { error: "Metodo nao permitido." });
    }

    const body = parseBody(req);
    const action = String(body.action || "create").trim().toLowerCase();
    const now = admin.firestore.Timestamp.now();
    const nowMs = Date.now();

    if (action === "create") {
      const validation = validateNewTicketInput(body);
      if (!validation.ok) {
        return sendJson(res, 400, { error: validation.error });
      }
      const d = validation.data;

      // Gera protocolo unico
      let protocol = generateProtocol();
      for (let tries = 0; tries < 5; tries += 1) {
        const exists = (await db.collection("supportTickets").doc(protocol).get()).exists;
        if (!exists) break;
        protocol = generateProtocol();
      }

      const accessSecret = generateAccessSecret();
      const accessSecretHash = hashAccessSecret(protocol, accessSecret);

      const initialMessage = {
        id: crypto.randomBytes(6).toString("hex"),
        sender: "user",
        senderName: d.requesterName,
        text: d.message,
        createdAtMs: nowMs,
      };

      const ticketDoc = {
        protocol,
        appId: d.appId,
        appName: d.appName,
        category: d.category,
        subject: d.subject,
        status: "OPEN",
        requesterName: d.requesterName,
        requesterContact: d.requesterContact,
        requesterCity: d.requesterCity,
        requesterMeta: d.requesterMeta,
        contactLast4: d.contactLast4,
        accessSecretHash,
        unreadByAdmin: true,
        unreadByUser: false,
        messages: [initialMessage],
        createdAt: now,
        updatedAt: now,
        resolvedAt: null,
      };

      await db.collection("supportTickets").doc(protocol).set(ticketDoc);
      return sendJson(res, 201, {
        ok: true,
        protocol,
        accessSecret,
        ticket: sanitizeTicketForPublic(ticketDoc),
      });
    }

    if (action === "reply") {
      const protocol = String(body.protocol || "").trim().toUpperCase();
      const secret = String(body.secret || "").trim();
      const contact = String(body.contact || "").trim();
      const text = String(body.message || "").trim().slice(0, 1500);

      if (!/^GOS-\d{6}$/.test(protocol)) {
        return sendJson(res, 400, { error: "Protocolo invalido." });
      }
      if (text.length < 2) {
        return sendJson(res, 400, { error: "Digite uma mensagem para enviar." });
      }

      const ref = db.collection("supportTickets").doc(protocol);
      const snap = await ref.get();
      if (!snap.exists) {
        return sendJson(res, 404, { error: "Chamado nao encontrado." });
      }
      const ticket = snap.data() || {};
      if (!verifyTicketAccess(ticket, { secret, contact })) {
        return sendJson(res, 403, { error: "Sem permissao para responder este chamado." });
      }

      const prevMsgs = Array.isArray(ticket.messages) ? ticket.messages : [];
      if (prevMsgs.length >= MAX_MESSAGES_PER_TICKET) {
        return sendJson(res, 400, {
          error: "Limite de mensagens deste protocolo atingido. Abra um novo chamado se precisar de mais ajuda.",
        });
      }

      const newMsg = {
        id: crypto.randomBytes(6).toString("hex"),
        sender: "user",
        senderName: ticket.requesterName || "Usuario",
        text,
        createdAtMs: nowMs,
      };
      const updatedMsgs = [...prevMsgs, newMsg];
      const nextStatus = ticket.status === "RESOLVED" ? "OPEN" : ticket.status || "OPEN";

      await ref.set(
        {
          messages: updatedMsgs,
          status: nextStatus,
          unreadByAdmin: true,
          unreadByUser: false,
          updatedAt: now,
          resolvedAt: nextStatus === "RESOLVED" ? ticket.resolvedAt || now : null,
        },
        { merge: true },
      );

      return sendJson(res, 200, {
        ok: true,
        ticket: sanitizeTicketForPublic({
          ...ticket,
          messages: updatedMsgs,
          status: nextStatus,
          unreadByUser: false,
          updatedAt: nowMs,
        }),
      });
    }

    return sendJson(res, 400, { error: `Acao invalida: ${action}` });
  } catch (err) {
    return sendJson(res, 500, { error: err.message || "Falha ao processar suporte." });
  }
};
