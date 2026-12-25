const {
  ALLOWED_COMMANDS,
  handleOptions,
  sendJson,
  parseBody,
  getBearerToken,
  evaluateSubscription,
} = require("../lib/security");
const {
  getFirebaseAdmin,
  getDb,
  verifyFirebaseIdToken,
  sendHighPriorityCommandPush,
} = require("../lib/firebaseAdmin");

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;
  if (req.method !== "POST") {
    return sendJson(res, 405, { error: "Metodo nao permitido." });
  }

  try {
    const idToken = getBearerToken(req);
    const decoded = await verifyFirebaseIdToken(idToken);
    const uid = decoded.uid;

    const body = parseBody(req);
    const deviceId = String(body.deviceId || "").trim();
    const type = String(body.type || "").trim().toUpperCase();
    const payloadMessage = String(body.payloadMessage || "").trim().slice(0, 300);
    const payloadPhone = String(body.payloadPhone || "").trim().slice(0, 30);

    if (!deviceId) return sendJson(res, 400, { error: "deviceId obrigatorio." });
    if (!ALLOWED_COMMANDS.has(type)) {
      return sendJson(res, 400, { error: `Comando invalido: ${type}` });
    }

    const admin = getFirebaseAdmin();
    const db = getDb();
    const userRef = db.collection("users").document ? db.collection("users").doc(uid) : db.collection("users").doc(uid);
    const userSnap = await userRef.get();
    if (!userSnap.exists) {
      return sendJson(res, 404, { error: "Conta de usuario nao encontrada." });
    }

    const access = evaluateSubscription(userSnap.data());
    const allowWhenExpired = type === "STOP_ALARM" || type === "STOP_LOST_MODE";
    if (!access.hasActiveProtection && !allowWhenExpired) {
      return sendJson(res, 403, {
        error: "Sua assinatura anual expirou. Renove pelo app CadeMeuCelular para enviar comandos remotos.",
        code: "SUBSCRIPTION_EXPIRED",
      });
    }

    const deviceRef = userRef.collection("devices").doc(deviceId);
    const deviceSnap = await deviceRef.get();
    if (!deviceSnap.exists) {
      return sendJson(res, 404, { error: "Dispositivo nao encontrado nesta conta." });
    }
    const deviceData = deviceSnap.data() || {};

    const now = admin.firestore.Timestamp.now();
    const cmdRef = deviceRef.collection("commands").doc();
    await cmdRef.set({
      uid,
      type,
      payloadMessage,
      payloadPhone,
      status: "PENDING",
      resultNote: "",
      createdAt: now,
      executedAt: null,
    });

    const pushResult = await sendHighPriorityCommandPush(deviceData.fcmToken, {
      commandId: cmdRef.id,
      uid,
      type,
      payloadMessage,
      payloadPhone,
    });

    return sendJson(res, 200, {
      ok: true,
      commandId: cmdRef.id,
      type,
      pushSent: pushResult.sent,
      pushNote: pushResult.reason || "ok",
    });
  } catch (err) {
    const code = String(err.message || "").includes("Token") ? 401 : 500;
    return sendJson(res, code, { error: err.message || "Falha ao enviar comando." });
  }
};
