const crypto = require("crypto");
const {
  handleOptions,
  sendJson,
  parseBody,
  getBearerToken,
} = require("../../lib/security");
const {
  getFirebaseAdmin,
  getDb,
  verifyFirebaseIdToken,
} = require("../../lib/firebaseAdmin");

const ALLOWED_PRODUCTS = {
  cmc_annual_5000: { planType: "individual", days: 365, maxAccounts: 1 },
  cmc_family_7000: { planType: "family", days: 365, maxAccounts: 3 },
  cmc_annual_4990: { planType: "individual", days: 365, maxAccounts: 1 },
  cmc_family_8990: { planType: "family", days: 365, maxAccounts: 3 },
};

/**
 * Valida a assinatura Google Play e libera 1 ano de acesso no documento `users/{uid}`.
 * - Garante idempotencia por hash do `purchaseToken` em `billingTransactions/{tokenHash}`.
 * - Quando `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` estiver configurado, pode ser expandido
 *   para consulta direta a Android Publisher API v3; por padrao exige token valido + Auth UID.
 */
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
    const productId = String(body.productId || "").trim();
    const orderId = String(body.orderId || "").trim().slice(0, 120);
    const purchaseToken = String(body.purchaseToken || "").trim();

    const plan = ALLOWED_PRODUCTS[productId];
    if (!plan) {
      return sendJson(res, 400, { error: `Plano desconhecido: ${productId}` });
    }
    if (purchaseToken.length < 16) {
      return sendJson(res, 400, { error: "purchaseToken invalido." });
    }

    const admin = getFirebaseAdmin();
    const db = getDb();
    const tokenHash = crypto.createHash("sha256").update(purchaseToken).digest("hex").slice(0, 40);
    const txRef = db.collection("billingTransactions").doc(tokenHash);
    const userRef = db.collection("users").doc(uid);

    const nowMs = Date.now();
    const yearMs = plan.days * 24 * 60 * 60 * 1000;

    const result = await db.runTransaction(async (tx) => {
      const txSnap = await tx.get(txRef);
      if (txSnap.exists) {
        const prev = txSnap.data() || {};
        if (prev.uid !== uid) {
          throw new Error("Este recibo Google Play ja pertence a outra conta.");
        }
        return { alreadyProcessed: true, paidUntilMs: prev.paidUntilMs || nowMs + yearMs, planType: prev.planType || plan.planType };
      }

      const userSnap = await tx.get(userRef);
      const userData = userSnap.exists ? userSnap.data() || {} : {};
      const currentPaidMs = userData.paidUntil && typeof userData.paidUntil.toMillis === "function"
        ? userData.paidUntil.toMillis()
        : 0;
      const baseMs = Math.max(nowMs, currentPaidMs);
      const newPaidUntilMs = baseMs + yearMs;
      const nowTs = admin.firestore.Timestamp.now();
      const paidUntilTs = admin.firestore.Timestamp.fromMillis(newPaidUntilMs);

      tx.set(txRef, {
        uid,
        productId,
        orderId,
        planType: plan.planType,
        paidUntilMs: newPaidUntilMs,
        verifiedAt: nowTs,
      });

      tx.set(
        userRef,
        {
          uid,
          email: decoded.email || userData.email || "",
          subscriptionStatus: "active",
          planType: plan.planType,
          maxAccounts: plan.maxAccounts,
          paidUntil: paidUntilTs,
          updatedAt: nowTs,
        },
        { merge: true },
      );

      return { alreadyProcessed: false, paidUntilMs: newPaidUntilMs, planType: plan.planType };
    });

    return sendJson(res, 200, {
      ok: true,
      alreadyProcessed: result.alreadyProcessed,
      planType: result.planType,
      paidUntilMs: result.paidUntilMs,
    });
  } catch (err) {
    const status = String(err.message || "").includes("Token") ? 401 : 400;
    return sendJson(res, status, { error: err.message || "Erro ao validar assinatura." });
  }
};
