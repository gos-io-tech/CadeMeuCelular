const crypto = require("crypto");
const {
  handleOptions,
  sendJson,
  parseBody,
  requireHubAdmin,
} = require("../../lib/security");
const {
  TICKET_STATUSES,
  MAX_MESSAGES_PER_TICKET,
  normalizeAppId,
  sanitizeTicketForAdmin,
  toMillis,
} = require("../../lib/support");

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

  const session = requireHubAdmin(req);
  if (!session) return sendJson(res, 401, { error: "Sessao de administrador invalida." });

  try {
    const { getFirebaseAdmin, getDb } = require("../../lib/firebaseAdmin");
    const admin = getFirebaseAdmin();
    const db = getDb();

    if (req.method === "GET") {
      const filterApp = getQueryParam(req, "app").trim().toLowerCase();
      const filterStatus = getQueryParam(req, "status").trim().toUpperCase();

      const snap = await db.collection("supportTickets").limit(200).get();
      let tickets = snap.docs
        .map((d) => sanitizeTicketForAdmin({ protocol: d.id, ...d.data() }))
        .filter(Boolean)
        .sort((a, b) => (b.updatedAtMs || b.createdAtMs) - (a.updatedAtMs || a.createdAtMs));

      const counts = {
        total: tickets.length,
        open: tickets.filter((t) => t.status === "OPEN").length,
        inProgress: tickets.filter((t) => t.status === "IN_PROGRESS").length,
        resolved: tickets.filter((t) => t.status === "RESOLVED").length,
        unread: tickets.filter((t) => t.unreadByAdmin).length,
      };

      if (filterApp && filterApp !== "all") {
        const normApp = normalizeAppId(filterApp);
        tickets = tickets.filter((t) => t.appId === normApp);
      }
      if (filterStatus && filterStatus !== "ALL" && TICKET_STATUSES.has(filterStatus)) {
        tickets = tickets.filter((t) => t.status === filterStatus);
      }

      return sendJson(res, 200, { ok: true, counts, tickets });
    }

    if (req.method !== "POST") {
      return sendJson(res, 405, { error: "Metodo nao permitido." });
    }

    const body = parseBody(req);
    const action = String(body.action || "reply").trim().toLowerCase();
    const protocol = String(body.protocol || "").trim().toUpperCase();

    if (!/^GOS-\d{6}$/.test(protocol)) {
      return sendJson(res, 400, { error: "Protocolo invalido." });
    }

    const ref = db.collection("supportTickets").doc(protocol);
    const snap = await ref.get();
    if (!snap.exists) {
      return sendJson(res, 404, { error: "Chamado nao encontrado." });
    }

    const ticket = snap.data() || {};
    const now = admin.firestore.Timestamp.now();
    const nowMs = Date.now();

    if (action === "reply") {
      const text = String(body.message || "").trim().slice(0, 1500);
      if (text.length < 1) {
        return sendJson(res, 400, { error: "Digite uma resposta." });
      }
      const prevMsgs = Array.isArray(ticket.messages) ? ticket.messages : [];
      if (prevMsgs.length >= MAX_MESSAGES_PER_TICKET) {
        return sendJson(res, 400, { error: "Limite de mensagens do chamado atingido." });
      }

      const requestedStatus = String(body.status || "").trim().toUpperCase();
      const nextStatus = TICKET_STATUSES.has(requestedStatus)
        ? requestedStatus
        : ticket.status === "OPEN"
          ? "IN_PROGRESS"
          : ticket.status || "IN_PROGRESS";

      const newMsg = {
        id: crypto.randomBytes(6).toString("hex"),
        sender: "admin",
        senderName: "Suporte GOS",
        text,
        createdAtMs: nowMs,
      };
      const updatedMsgs = [...prevMsgs, newMsg];

      await ref.set(
        {
          messages: updatedMsgs,
          status: nextStatus,
          unreadByAdmin: false,
          unreadByUser: true,
          updatedAt: now,
          resolvedAt: nextStatus === "RESOLVED" ? now : null,
        },
        { merge: true },
      );

      return sendJson(res, 200, {
        ok: true,
        ticket: sanitizeTicketForAdmin({
          ...ticket,
          messages: updatedMsgs,
          status: nextStatus,
          unreadByAdmin: false,
          unreadByUser: true,
          updatedAt: nowMs,
          resolvedAt: nextStatus === "RESOLVED" ? nowMs : 0,
        }),
      });
    }

    if (action === "set_status") {
      const nextStatus = String(body.status || "").trim().toUpperCase();
      if (!TICKET_STATUSES.has(nextStatus)) {
        return sendJson(res, 400, { error: `Status invalido: ${nextStatus}` });
      }
      await ref.set(
        {
          status: nextStatus,
          unreadByAdmin: false,
          updatedAt: now,
          resolvedAt: nextStatus === "RESOLVED" ? now : null,
        },
        { merge: true },
      );
      return sendJson(res, 200, {
        ok: true,
        status: nextStatus,
        updatedAtMs: toMillis(now),
      });
    }

    if (action === "mark_read") {
      await ref.set({ unreadByAdmin: false }, { merge: true });
      return sendJson(res, 200, { ok: true });
    }

    if (action === "delete") {
      await ref.delete();
      return sendJson(res, 200, { ok: true, deleted: protocol });
    }

    return sendJson(res, 400, { error: `Acao desconhecida: ${action}` });
  } catch (err) {
    return sendJson(res, 500, { error: err.message || "Falha na API administrativa de suporte." });
  }
};
