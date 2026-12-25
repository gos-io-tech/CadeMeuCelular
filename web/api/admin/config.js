const {
  handleOptions,
  sendJson,
  parseBody,
  requireHubAdmin,
} = require("../../lib/security");
const { getFirebaseAdmin, getDb } = require("../../lib/firebaseAdmin");

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;
  if (req.method !== "POST") return sendJson(res, 405, { error: "Metodo nao permitido." });

  const session = requireHubAdmin(req);
  if (!session) return sendJson(res, 401, { error: "Sessao de administrador invalida." });

  try {
    const admin = getFirebaseAdmin();
    const db = getDb();
    const body = parseBody(req);
    const action = String(body.action || "update_app_config");
    const now = admin.firestore.Timestamp.now();

    if (action === "update_app_config") {
      const annualPriceBrl = Number(body.annualPriceBrl);
      const familyPriceBrl = Number(body.familyPriceBrl);
      const trialDays = Math.round(Number(body.trialDays));

      if (!Number.isFinite(annualPriceBrl) || annualPriceBrl < 1 || annualPriceBrl > 9999) {
        return sendJson(res, 400, { error: "Preco anual invalido." });
      }
      if (!Number.isFinite(familyPriceBrl) || familyPriceBrl < 1 || familyPriceBrl > 9999) {
        return sendJson(res, 400, { error: "Preco familia invalido." });
      }
      if (!Number.isFinite(trialDays) || trialDays < 0 || trialDays > 30) {
        return sendJson(res, 400, { error: "Dias de teste devem ficar entre 0 e 30." });
      }

      const payload = {
        annualPriceBrl: Number(annualPriceBrl.toFixed(2)),
        familyPriceBrl: Number(familyPriceBrl.toFixed(2)),
        trialDays,
        playProductIdAnnual: String(body.playProductIdAnnual || "cmc_annual_4990").trim().slice(0, 80),
        playProductIdFamily: String(body.playProductIdFamily || "cmc_family_8990").trim().slice(0, 80),
        minVersionCode: Math.max(1, Math.round(Number(body.minVersionCode || 1))),
        latestVersionName: String(body.latestVersionName || "1.0.0").trim().slice(0, 30),
        webPanelUrl: String(body.webPanelUrl || "https://cademeucelular.vercel.app").trim().replace(/\/+$/, ""),
        supportWhatsApp: String(body.supportWhatsApp || "").trim().slice(0, 30),
        botWhatsApp: String(body.botWhatsApp || "").replace(/\D+/g, "").slice(0, 20),
        updatedAt: now,
        updatedBy: session.email,
      };

      await db.collection("config").doc("app").set(payload, { merge: true });
      return sendJson(res, 200, { ok: true, config: payload });
    }

    if (action === "grant_year" || action === "expire_user") {
      const targetUid = String(body.uid || "").trim();
      if (!targetUid) return sendJson(res, 400, { error: "uid obrigatorio." });

      const userRef = db.collection("users").doc(targetUid);
      const snap = await userRef.get();
      if (!snap.exists) return sendJson(res, 404, { error: "Usuario nao encontrado." });

      if (action === "grant_year") {
        const planType = body.planType === "family" ? "family" : "annual";
        const newPaidUntil = admin.firestore.Timestamp.fromMillis(Date.now() + 365 * 24 * 60 * 60 * 1000);
        await userRef.set(
          {
            subscriptionStatus: "active",
            planType,
            paidUntil: newPaidUntil,
            updatedAt: now,
          },
          { merge: true },
        );
        return sendJson(res, 200, { ok: true, message: "Licenca anual liberada por 365 dias." });
      } else {
        const past = admin.firestore.Timestamp.fromMillis(Date.now() - 60 * 1000);
        await userRef.set(
          {
            subscriptionStatus: "expired",
            paidUntil: past,
            trialEndsAt: past,
            updatedAt: now,
          },
          { merge: true },
        );
        return sendJson(res, 200, { ok: true, message: "Licenca marcada como expirada." });
      }
    }

    if (action === "save_project") {
      const id = String(body.id || "")
        .trim()
        .toLowerCase()
        .replace(/[^a-z0-9_-]/g, "");
      const name = String(body.name || "").trim().slice(0, 80);
      if (!id || !name) return sendJson(res, 400, { error: "ID e nome do projeto obrigatorios." });

      const projectData = {
        id,
        name,
        category: String(body.category || "").trim().slice(0, 80),
        status: String(body.status || "Ativo").trim().slice(0, 40),
        packageId: String(body.packageId || "").trim().slice(0, 100),
        monetization: String(body.monetization || "").trim().slice(0, 120),
        webUrl: String(body.webUrl || "").trim().slice(0, 200),
        adminUrl: String(body.adminUrl || "").trim().slice(0, 200),
        firebaseProject: String(body.firebaseProject || "").trim().slice(0, 80),
        updatedAt: now,
      };
      await db.collection("hubProjects").doc(id).set(projectData, { merge: true });
      return sendJson(res, 200, { ok: true, project: projectData });
    }

    return sendJson(res, 400, { error: `Acao desconhecida: ${action}` });
  } catch (err) {
    return sendJson(res, 500, { error: err.message || "Falha ao salvar configuracao." });
  }
};
