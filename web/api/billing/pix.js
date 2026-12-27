const crypto = require("crypto");
const { getAdmin, getDb, getAuth } = require("../../lib/firebaseAdmin");
const {
  handleOptions,
  sendJson,
  parseBody,
  getBearerToken,
  PLAN_CATALOG,
  getPlanById,
  buildPixBrCode,
} = require("../../lib/security");

function getMpToken() {
  return String(process.env.MP_ACCESS_TOKEN || process.env.MERCADOPAGO_ACCESS_TOKEN || "").trim();
}

function getBaseUrl(req) {
  const host = String(req.headers["x-forwarded-host"] || req.headers.host || "cademeucelular.vercel.app").trim();
  const proto = String(req.headers["x-forwarded-proto"] || "https").trim();
  return `${proto}://${host}`;
}

async function activateUserPlan(db, admin, uid, planId, paymentRef) {
  const plan = getPlanById(planId);
  if (!plan) return null;

  const userRef = db.collection("users").doc(uid);
  const snap = await userRef.get();
  const nowMs = Date.now();
  const currentPaidMs = snap.exists && snap.data().paidUntil && typeof snap.data().paidUntil.toMillis === "function"
    ? snap.data().paidUntil.toMillis()
    : 0;

  const baseMs = Math.max(nowMs, currentPaidMs);
  const newPaidUntilMs = baseMs + plan.durationHours * 60 * 60 * 1000;

  await userRef.set(
    {
      subscriptionStatus: "active",
      planType: plan.id,
      maxAccounts: plan.maxAccounts,
      paidUntil: admin.firestore.Timestamp.fromMillis(newPaidUntilMs),
      lastPaymentId: String(paymentRef || ""),
      lastPaymentProvider: "pix",
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true },
  );

  return {
    planId: plan.id,
    paidUntilMs: newPaidUntilMs,
    validityLabel: plan.validityLabel,
  };
}

async function handleCreate(req, res) {
  const idToken = getBearerToken(req);
  if (!idToken) return sendJson(res, 401, { error: "Token de autenticacao ausente." });

  const decoded = await getAuth().verifyIdToken(idToken);
  const uid = decoded.uid;
  const email = String(decoded.email || `${uid}@cademeucelular.app`).trim().toLowerCase();

  const body = parseBody(req);
  const plan = getPlanById(body.planId || body.plan);
  if (!plan) {
    return sendJson(res, 400, {
      error: "Plano invalido. Escolha pass_24h (R$ 20), individual (R$ 50) ou family (R$ 70).",
    });
  }

  const admin = getAdmin();
  const db = getDb();

  // Permite override de precos ou chave Pix via Firestore `config/app`
  const cfgSnap = await db.collection("config").doc("app").get().catch(() => null);
  const cfg = cfgSnap && cfgSnap.exists ? cfgSnap.data() || {} : {};
  const amountBrl = Number(
    plan.id === "pass_24h"
      ? cfg.pass24hPriceBrl ?? plan.priceBrl
      : plan.id === "family"
        ? cfg.familyPriceBrl ?? plan.priceBrl
        : cfg.annualPriceBrl ?? plan.priceBrl,
  );

  const paymentId = `cmc_${Date.now()}_${crypto.randomBytes(4).toString("hex")}`;
  const mpToken = getMpToken();

  if (mpToken) {
    const idempotencyKey = crypto.randomUUID();
    const mpPayload = {
      transaction_amount: Number(amountBrl.toFixed(2)),
      description: `CadeMeuCelular — ${plan.title} (${plan.validityLabel})`,
      payment_method_id: "pix",
      external_reference: `${uid}|${plan.id}|${paymentId}`,
      notification_url: `${getBaseUrl(req)}/api/billing/pix?action=webhook`,
      payer: { email },
    };

    const mpResp = await fetch("https://api.mercadopago.com/v1/payments", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${mpToken}`,
        "Content-Type": "application/json",
        "X-Idempotency-Key": idempotencyKey,
      },
      body: JSON.stringify(mpPayload),
    });

    const mpData = await mpResp.json().catch(() => ({}));
    if (!mpResp.ok || !mpData.id) {
      return sendJson(res, 502, {
        error: mpData.message || "Falha ao gerar cobranca Pix no Mercado Pago.",
      });
    }

    const txData = mpData.point_of_interaction?.transaction_data || {};
    const qrCode = String(txData.qr_code || "");
    const ticketUrl = String(txData.ticket_url || "");
    const mpPaymentId = String(mpData.id);

    await db.collection("pix_payments").doc(mpPaymentId).set({
      paymentId: mpPaymentId,
      localRef: paymentId,
      uid,
      email,
      planId: plan.id,
      amountBrl,
      durationHours: plan.durationHours,
      provider: "mercadopago",
      status: String(mpData.status || "pending"),
      qrCode,
      ticketUrl,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return sendJson(res, 200, {
      ok: true,
      paymentId: mpPaymentId,
      planId: plan.id,
      amountBrl,
      validityLabel: plan.validityLabel,
      qrCode,
      ticketUrl,
      provider: "mercadopago",
      status: String(mpData.status || "pending"),
      message: "Pix gerado via Mercado Pago! Apos pagar, toque em Verificar Pagamento para liberar na hora.",
    });
  }

  // Fallback direto com chave Pix (EMVCo BR Code sem taxa de intermediario)
  const pixKey = String(process.env.PIX_KEY || cfg.pixKey || "").trim();
  const merchantName = String(process.env.PIX_MERCHANT_NAME || cfg.pixMerchantName || "GOS APPS").trim();
  const merchantCity = String(process.env.PIX_MERCHANT_CITY || cfg.pixMerchantCity || "PASSOS").trim();

  if (pixKey) {
    const txId = paymentId.replace(/[^A-Za-z0-9]/g, "").slice(0, 25).toUpperCase();
    const qrCode = buildPixBrCode({
      pixKey,
      merchantName,
      merchantCity,
      amountBrl,
      txId,
      description: `CadeMeuCelular ${plan.id}`,
    });

    await db.collection("pix_payments").doc(paymentId).set({
      paymentId,
      uid,
      email,
      planId: plan.id,
      amountBrl,
      durationHours: plan.durationHours,
      provider: "direct_pix",
      status: "pending",
      qrCode,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return sendJson(res, 200, {
      ok: true,
      paymentId,
      planId: plan.id,
      amountBrl,
      validityLabel: plan.validityLabel,
      qrCode,
      ticketUrl: "",
      provider: "direct_pix",
      status: "pending",
      message: "Pix Copia e Cola gerado! Apos pagar, envie o comprovante no Suporte ou aguarde confirmacao no Painel GOS.",
    });
  }

  return sendJson(res, 200, {
    ok: true,
    paymentId,
    planId: plan.id,
    amountBrl,
    validityLabel: plan.validityLabel,
    qrCode: "",
    ticketUrl: "",
    provider: "manual",
    status: "pending",
    message: "Configure MP_ACCESS_TOKEN ou PIX_KEY no painel GOS para gerar QR Code Pix automatico.",
  });
}

async function handleStatus(req, res) {
  const idToken = getBearerToken(req);
  if (!idToken) return sendJson(res, 401, { error: "Token ausente." });

  const decoded = await getAuth().verifyIdToken(idToken);
  const paymentId = String(req.query?.paymentId || "").trim();
  if (!paymentId) return sendJson(res, 400, { error: "paymentId obrigatorio." });

  const admin = getAdmin();
  const db = getDb();
  const payRef = db.collection("pix_payments").doc(paymentId);
  const paySnap = await payRef.get();
  if (!paySnap.exists) return sendJson(res, 404, { error: "Cobranca nao encontrada." });

  const payDoc = paySnap.data() || {};
  if (payDoc.uid !== decoded.uid) return sendJson(res, 403, { error: "Sem permissao para esta cobranca." });

  if (payDoc.status === "approved") {
    return sendJson(res, 200, {
      ok: true,
      paid: true,
      status: "approved",
      planId: payDoc.planId,
    });
  }

  const mpToken = getMpToken();
  if (payDoc.provider === "mercadopago" && mpToken) {
    const mpResp = await fetch(`https://api.mercadopago.com/v1/payments/${encodeURIComponent(paymentId)}`, {
      headers: { Authorization: `Bearer ${mpToken}` },
    });
    const mpData = await mpResp.json().catch(() => ({}));
    const newStatus = String(mpData.status || payDoc.status || "pending");
    if (newStatus === "approved") {
      const activation = await activateUserPlan(db, admin, payDoc.uid, payDoc.planId, paymentId);
      await payRef.set(
        {
          status: "approved",
          approvedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true },
      );
      return sendJson(res, 200, {
        ok: true,
        paid: true,
        status: "approved",
        planId: payDoc.planId,
        paidUntilMs: activation?.paidUntilMs || 0,
      });
    }
    return sendJson(res, 200, { ok: true, paid: false, status: newStatus, planId: payDoc.planId });
  }

  return sendJson(res, 200, {
    ok: true,
    paid: false,
    status: String(payDoc.status || "pending"),
    planId: payDoc.planId,
  });
}

async function handleWebhook(req, res) {
  const mpToken = getMpToken();
  if (!mpToken) return sendJson(res, 200, { ok: true, ignored: "no_mp_token" });

  const body = parseBody(req);
  const mpPaymentId = String(body?.data?.id || req.query?.["data.id"] || req.query?.id || "").trim();
  if (!mpPaymentId) return sendJson(res, 200, { ok: true, ignored: "no_payment_id" });

  const mpResp = await fetch(`https://api.mercadopago.com/v1/payments/${encodeURIComponent(mpPaymentId)}`, {
    headers: { Authorization: `Bearer ${mpToken}` },
  });
  const mpData = await mpResp.json().catch(() => ({}));
  if (!mpResp.ok || mpData.status !== "approved") {
    return sendJson(res, 200, { ok: true, status: mpData.status || "not_approved" });
  }

  const admin = getAdmin();
  const db = getDb();
  const payRef = db.collection("pix_payments").doc(mpPaymentId);
  const paySnap = await payRef.get();

  let uid = "";
  let planId = "";
  if (paySnap.exists) {
    const d = paySnap.data() || {};
    if (d.status === "approved") return sendJson(res, 200, { ok: true, duplicate: true });
    uid = String(d.uid || "");
    planId = String(d.planId || "");
  } else if (typeof mpData.external_reference === "string") {
    const parts = mpData.external_reference.split("|");
    uid = parts[0] || "";
    planId = parts[1] || "";
  }

  if (!uid || !planId) return sendJson(res, 200, { ok: true, ignored: "missing_ref" });

  await activateUserPlan(db, admin, uid, planId, mpPaymentId);
  await payRef.set(
    {
      paymentId: mpPaymentId,
      uid,
      planId,
      status: "approved",
      approvedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true },
  );

  return sendJson(res, 200, { ok: true, activated: true, planId });
}

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;

  try {
    const action = String(req.query?.action || (req.method === "GET" ? "status" : "create")).toLowerCase();
    if (action === "plans" && req.method === "GET") {
      return sendJson(res, 200, { ok: true, plans: PLAN_CATALOG });
    }
    if (action === "create" && req.method === "POST") {
      return await handleCreate(req, res);
    }
    if (action === "status" && req.method === "GET") {
      return await handleStatus(req, res);
    }
    if (action === "webhook" && req.method === "POST") {
      return await handleWebhook(req, res);
    }
    return sendJson(res, 405, { error: "Acao ou metodo nao suportado." });
  } catch (err) {
    console.error("[api/billing/pix]", err);
    return sendJson(res, 500, { error: err.message || "Erro interno na cobranca Pix." });
  }
};
