const { getAdmin, getDb, getAuth } = require("../lib/firebaseAdmin");
const { handleOptions, sendJson, parseBody, getBearerToken } = require("../lib/security");
const { buildRescueKitEmail, buildTriggerCommandsEmail, sendEmail } = require("../lib/mailer");

const WELCOME_COOLDOWN_MS = 10 * 60 * 1000; // 10 minutos entre reenvios do Kit de Resgate
const TRIGGERS_COOLDOWN_MS = 20 * 1000; // 20 segundos anti-spam ao salvar gatilhos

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
    const mailType = String(body.type || "welcome").trim().toLowerCase();
    const isTriggersMail = mailType === "trigger_commands";

    const admin = getAdmin();
    const db = getDb();

    // Cooldown por usuario em colecao server-only (nao polui schema de users/{uid})
    const logRef = db.collection("email_logs").doc(uid);
    const logSnap = await logRef.get().catch(() => null);
    const logData = logSnap && logSnap.exists ? logSnap.data() : {};

    if (isTriggersMail) {
      const cleanPin = String(body.pin || "").replace(/\D/g, "");
      if (cleanPin.length < 4 || cleanPin.length > 8) {
        return sendJson(res, 400, { error: "PIN invalido para envio de comandos." });
      }
      const lastTriggersMs = typeof logData.lastTriggersSentAtMs === "number" ? logData.lastTriggersSentAtMs : 0;
      if (Date.now() - lastTriggersMs < TRIGGERS_COOLDOWN_MS) {
        return sendJson(res, 200, {
          ok: true,
          sent: false,
          alreadySent: true,
          message: "Comandos ja enviados por e-mail ha poucos segundos.",
        });
      }
    } else {
      const lastWelcomeMs = typeof logData.lastWelcomeSentAtMs === "number" ? logData.lastWelcomeSentAtMs : 0;
      if (Date.now() - lastWelcomeMs < WELCOME_COOLDOWN_MS) {
        return sendJson(res, 200, {
          ok: true,
          sent: false,
          alreadySent: true,
          message: "E-mail Kit de Resgate ja foi enviado recentemente para esta conta.",
        });
      }
    }

    const cfgSnap = await db.collection("config").doc("app").get().catch(() => null);
    const panelUrl =
      (cfgSnap && cfgSnap.exists && cfgSnap.data().webPanelUrl) ||
      "https://cademeucelular.vercel.app";

    const displayName = String(body.displayName || decoded.name || "").trim().slice(0, 80);
    const mail = isTriggersMail
      ? buildTriggerCommandsEmail({
          displayName,
          email,
          pin: String(body.pin || ""),
          smsEnabled: Boolean(body.smsEnabled),
          whatsappEnabled: Boolean(body.whatsappEnabled),
          panelUrl,
        })
      : buildRescueKitEmail({ displayName, email, panelUrl });

    const delivery = await sendEmail({
      to: email,
      subject: mail.subject,
      text: mail.text,
      html: mail.html,
    });

    const patch = {
      uid,
      email,
      lastProvider: delivery.provider,
      lastStatus: delivery.sent ? "sent" : delivery.reason || "skipped",
      lastMessageId: delivery.id || "",
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    };
    if (isTriggersMail) {
      if (delivery.sent) patch.lastTriggersSentAtMs = Date.now();
    } else if (delivery.sent) {
      patch.lastWelcomeSentAtMs = Date.now();
    }

    await logRef.set(patch, { merge: true });

    return sendJson(res, 200, {
      ok: true,
      sent: delivery.sent,
      provider: delivery.provider,
      reason: delivery.reason || "",
    });
  } catch (err) {
    console.error("[welcome-email]", err);
    return sendJson(res, 500, { error: err.message || "Falha ao enviar e-mail." });
  }
};
