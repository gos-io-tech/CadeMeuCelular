const {
  handleOptions,
  sendJson,
  requireHubAdmin,
  evaluateSubscription,
} = require("../../lib/security");
const { getDb } = require("../../lib/firebaseAdmin");

const DEFAULT_CONFIG = {
  annualPriceBrl: 49.9,
  familyPriceBrl: 89.9,
  trialDays: 7,
  playProductIdAnnual: "cmc_annual_4990",
  playProductIdFamily: "cmc_family_8990",
  minVersionCode: 1,
  latestVersionName: "1.0.0",
  webPanelUrl: "https://cademeucelular.vercel.app",
  supportWhatsApp: "",
  botWhatsApp: "",
};

const DEFAULT_PROJECTS = [
  {
    id: "cademeucelular",
    name: "CadeMeuCelular",
    category: "Seguranca & Rastreio",
    status: "MVP Ativo",
    packageId: "com.gos.cademeucelular",
    monetization: "Assinatura Anual (R$ 49,90 / R$ 89,90)",
    webUrl: "https://cademeucelular.vercel.app",
    adminUrl: "/admin",
    firebaseProject: "cademeucelular-gos",
  },
  {
    id: "lovepay",
    name: "LovePay / NaArea",
    category: "Social & Mensagens BLE",
    status: "Em Producao",
    packageId: "com.gos.lovepay",
    monetization: "Pacotes Google Play + Pix",
    webUrl: process.env.LOVEPAY_API_BASE || "https://lovepay-pix.vercel.app",
    adminUrl: process.env.LOVEPAY_ADMIN_URL || "https://lovepay-pix.vercel.app/admin",
    firebaseProject: "lovepay-7746f",
  },
  {
    id: "sextamobile",
    name: "SextaMobile",
    category: "Assistente IA / Automacao PC",
    status: "Uso Interno / Beta",
    packageId: "com.gos.sextamobile",
    monetization: "Produtividade",
    webUrl: "",
    adminUrl: "",
    firebaseProject: "",
  },
  {
    id: "vendapay",
    name: "VendaPay",
    category: "Comercio & Pagamentos",
    status: "Em Portfolio",
    packageId: "com.gos.vendapay",
    monetization: "SaaS / Taxas",
    webUrl: "",
    adminUrl: "",
    firebaseProject: "vendapay-33987",
  },
  {
    id: "premiacity",
    name: "PremiaCity",
    category: "Fidelidade & Premios",
    status: "Em Portfolio",
    packageId: "com.gos.premiacity",
    monetization: "Parceiros Locais",
    webUrl: "",
    adminUrl: "",
    firebaseProject: "premiacity-3bbfd",
  },
  {
    id: "caronapaga",
    name: "CaronaPaga / CaronaPay",
    category: "Mobilidade & Caronas",
    status: "Em Producao",
    packageId: "com.gos.caronaspu",
    monetization: "Taxa de Servico por Carona",
    webUrl: "/suporte?app=caronapaga",
    adminUrl: "/admin",
    firebaseProject: "caronapay-71ef1",
  },
];

async function pingLovePay() {
  const base = String(process.env.LOVEPAY_API_BASE || "https://lovepay-pix.vercel.app").replace(/\/+$/, "");
  const start = Date.now();
  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 4000);
    const res = await fetch(`${base}/api/helloworld`, { signal: controller.signal });
    clearTimeout(timer);
    return {
      online: res.ok,
      statusCode: res.status,
      latencyMs: Date.now() - start,
      baseUrl: base,
      adminUrl: process.env.LOVEPAY_ADMIN_URL || `${base}/admin`,
    };
  } catch (err) {
    return {
      online: false,
      statusCode: 0,
      latencyMs: Date.now() - start,
      baseUrl: base,
      adminUrl: process.env.LOVEPAY_ADMIN_URL || `${base}/admin`,
      error: err.message || "unreachable",
    };
  }
}

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;
  if (req.method !== "GET") return sendJson(res, 405, { error: "Metodo nao permitido." });

  const session = requireHubAdmin(req);
  if (!session) return sendJson(res, 401, { error: "Sessao de administrador invalida ou expirada." });

  try {
    const db = getDb();
    const [configSnap, usersSnap, projectsSnap, ticketsSnap, lovePayHealth] = await Promise.all([
      db.collection("config").doc("app").get(),
      db.collection("users").limit(200).get(),
      db.collection("hubProjects").get(),
      db.collection("supportTickets").limit(200).get(),
      pingLovePay(),
    ]);

    const config = {
      ...DEFAULT_CONFIG,
      ...(configSnap.exists ? configSnap.data() : {}),
    };

    let activePaid = 0;
    let activeTrial = 0;
    let expiredCount = 0;
    let totalDevices = 0;

    const users = [];
    for (const doc of usersSnap.docs) {
      const data = doc.data() || {};
      const access = evaluateSubscription(data);
      if (access.isPaidActive) activePaid += 1;
      else if (access.isTrial) activeTrial += 1;
      else expiredCount += 1;

      const devSnap = await doc.ref.collection("devices").get();
      totalDevices += devSnap.size;

      users.push({
        uid: doc.id,
        email: data.email || "",
        displayName: data.displayName || "",
        planType: data.planType || "trial",
        subscriptionStatus: data.subscriptionStatus || "trial",
        accessState: access.isPaidActive ? "active" : access.isTrial ? "trial" : "expired",
        daysRemaining: access.daysRemaining,
        expiresAtMs: access.expiresAtMs || 0,
        deviceCount: devSnap.size,
      });
    }

    const customProjects = projectsSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
    const mergedProjectsMap = new Map(DEFAULT_PROJECTS.map((p) => [p.id, p]));
    customProjects.forEach((p) => mergedProjectsMap.set(p.id, { ...(mergedProjectsMap.get(p.id) || {}), ...p }));

    let openTickets = 0;
    let inProgressTickets = 0;
    let resolvedTickets = 0;
    let unreadTickets = 0;
    ticketsSnap.docs.forEach((d) => {
      const t = d.data() || {};
      if (t.status === "RESOLVED") resolvedTickets += 1;
      else if (t.status === "IN_PROGRESS") inProgressTickets += 1;
      else openTickets += 1;
      if (t.unreadByAdmin) unreadTickets += 1;
    });

    const estimatedAnnualRevenueBrl = Number((activePaid * Number(config.annualPriceBrl || 49.9)).toFixed(2));

    return sendJson(res, 200, {
      ok: true,
      adminEmail: session.email,
      config,
      metrics: {
        totalUsers: users.length,
        activePaid,
        activeTrial,
        expiredCount,
        totalDevices,
        estimatedAnnualRevenueBrl,
        openSupportTickets: openTickets + inProgressTickets,
        unreadSupportTickets: unreadTickets,
      },
      supportCounts: {
        total: ticketsSnap.size,
        open: openTickets,
        inProgress: inProgressTickets,
        resolved: resolvedTickets,
        unread: unreadTickets,
      },
      users: users.sort((a, b) => (b.expiresAtMs || 0) - (a.expiresAtMs || 0)).slice(0, 100),
      lovePay: lovePayHealth,
      projects: Array.from(mergedProjectsMap.values()),
    });
  } catch (err) {
    return sendJson(res, 500, { error: err.message || "Falha ao carregar visao geral do Hub." });
  }
};
