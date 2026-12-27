const { getAdmin, getDb, getAuth } = require("../lib/firebaseAdmin");
const { handleOptions, sendJson, parseBody, getBearerToken } = require("../lib/security");
const { buildRescueKitEmail, sendEmail } = require("../lib/mailer");

const COOLDOWN_MS = 10 * 60 * 1000; // 10 minutos entre reenvios por conta

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;
  if (req.method !== "POST") {
    return sendJson(res, 405, { error: "Metodo nao permitido. Use POST." });
  }

  try {
    const idToken = getBearerToken(req);
    if (!idToken) {
      return sendJson(res, 401, { error: "Token de autenticacao ausente." });
    }

    const decoded = await getAuth().verifyIdToken(idToken);
    const uid = decoded.uid;
    const email = String(decoded.email || "").trim().toLowerCase();
    if (!email || !email.includes("@")) {
      return sendJson(res, 400, { error: "Conta sem e-mail valido." });
    }

    const body = parseBody(req);
    const admin = getAdmin();
    const db = getDb();

    // Cooldown por usuario em colecao server-only (nao polui schema de users/{uid})
    const logRef = db.collection("email_logs").doc(uid);
    const logSnap = await logRef.get().catch(() => null);
    const lastSentMs =
      logSnap && logSnap.exists && typeof logSnap.data().lastWelcomeSentAtMs === "number"
        ? logSnap.data().lastWelcomeSentAtMs
        : 0;

    if (Date.now() - lastSentMs < COOLDOWN_MS) {
      return sendJson(res, 200, {
        ok: true,
        sent: false,
        alreadySent: true,
        message: "E-mail Kit de Resgate ja foi enviado recentemente para esta conta.",
      });
    }

    const cfgSnap = await db.collection("config").doc("app").get().catch(() => null);
    const panelUrl =
      (cfgSnap && cfgSnap.exists && cfgSnap.data().webPanelUrl) ||
      "https://cademeucelular.vercel.app";

    const displayName = String(body.displayName || decoded.name || "").trim().slice(0, 80);
    const mail = buildRescueKitEmail({ displayName, email, panelUrl });

    const delivery = await sendEmail({
      to: email,
      subject: mail.subject,
      text: mail.text,
      html: mail.html,
    });

    await logRef.set(
      {
        uid,
        email,
        lastWelcomeSentAtMs: delivery.sent ? Date.now() : lastSentMs,
        lastProvider: delivery.provider,
        lastStatus: delivery.sent ? "sent" : delivery.reason || "skipped",
        lastMessageId: delivery.id || "",
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true },
    );

    return sendJson(res, 200, {
      ok: true,
      sent: delivery.sent,
      provider: delivery.provider,
      reason: delivery.reason || "",
    });
  } catch (err) {
    console.error("[welcome-email]", err);
    return sendJson(res, 500, { error: err.message || "Falha ao enviar e-mail de boas-vindas." });
  }
};
