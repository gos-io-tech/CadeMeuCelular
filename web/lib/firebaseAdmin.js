const admin = require("firebase-admin");

let cachedApp = null;

function parseServiceAccount(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return null;
  try {
    if (trimmed.startsWith("{")) {
      return JSON.parse(trimmed);
    }
    const decoded = Buffer.from(trimmed, "base64").toString("utf8");
    return JSON.parse(decoded);
  } catch (err) {
    throw new Error(`FIREBASE_SERVICE_ACCOUNT_JSON invalido: ${err.message}`);
  }
}

function getFirebaseAdmin() {
  if (cachedApp) return admin;
  if (admin.apps.length > 0) {
    cachedApp = admin.apps[0];
    return admin;
  }

  const sa = parseServiceAccount(process.env.FIREBASE_SERVICE_ACCOUNT_JSON);
  if (!sa) {
    throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON nao configurado nas variaveis do Vercel.");
  }

  cachedApp = admin.initializeApp({
    credential: admin.credential.cert(sa),
    projectId: sa.project_id || "cademeucelular-gos",
  });
  return admin;
}

function getDb() {
  return getFirebaseAdmin().firestore();
}

async function verifyFirebaseIdToken(idToken) {
  if (!idToken) throw new Error("Token de autenticacao ausente.");
  return getFirebaseAdmin().auth().verifyIdToken(idToken);
}

/** Envia push FCM High-Priority (data-only) para acordar o Android imediatamente em modo Doze. */
async function sendHighPriorityCommandPush(fcmToken, dataPayload) {
  if (!fcmToken) return { sent: false, reason: "no_fcm_token" };
  try {
    const stringData = {};
    for (const [k, v] of Object.entries(dataPayload || {})) {
      stringData[k] = String(v ?? "");
    }
    const messageId = await getFirebaseAdmin().messaging().send({
      token: fcmToken,
      data: stringData,
      android: {
        priority: "high",
        ttl: 60 * 1000,
      },
    });
    return { sent: true, messageId };
  } catch (err) {
    return { sent: false, reason: err.message || "fcm_error" };
  }
}

function getAuth() {
  return getFirebaseAdmin().auth();
}

module.exports = {
  getFirebaseAdmin,
  getAdmin: getFirebaseAdmin,
  getDb,
  getAuth,
  verifyFirebaseIdToken,
  sendHighPriorityCommandPush,
};
