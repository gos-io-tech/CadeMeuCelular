const test = require("node:test");
const assert = require("node:assert/strict");

process.env.HUB_ADMIN_SECRET = "test-secret-key-for-unit-tests-123456";

const {
  ALLOWED_COMMANDS,
  issueHubToken,
  verifyHubToken,
  evaluateSubscription,
  timingSafeEqualStr,
} = require("../lib/security");

test("ALLOWED_COMMANDS contains all 7 Play-safe remote commands and excludes audio/wipe", () => {
  const expected = [
    "RING_ALARM",
    "STOP_ALARM",
    "LOCATE_NOW",
    "START_LOST_MODE",
    "STOP_LOST_MODE",
    "SHOW_MESSAGE",
    "LOCK_NOW",
  ];
  for (const cmd of expected) {
    assert.equal(ALLOWED_COMMANDS.has(cmd), true, `missing ${cmd}`);
  }
  assert.equal(ALLOWED_COMMANDS.has("RECORD_AUDIO"), false);
  assert.equal(ALLOWED_COMMANDS.has("FACTORY_RESET"), false);
});

test("issueHubToken and verifyHubToken validate signature and reject tampering", () => {
  const token = issueHubToken("Eder.Godoi@gmail.com");
  const decoded = verifyHubToken(token);
  assert.ok(decoded);
  assert.equal(decoded.email, "eder.godoi@gmail.com");

  const tampered = `${token.slice(0, -2)}xx`;
  assert.equal(verifyHubToken(tampered), null);
});

test("evaluateSubscription handles trial, active paid, and expired states consistently", () => {
  const now = 1_750_000_000_000;
  const dayMs = 24 * 60 * 60 * 1000;

  const trial = evaluateSubscription(
    { subscriptionStatus: "trial", trialEndsAt: now + 5 * dayMs, paidUntil: 0 },
    now,
  );
  assert.equal(trial.hasActiveProtection, true);
  assert.equal(trial.isTrial, true);
  assert.equal(trial.daysRemaining, 5);

  const paid = evaluateSubscription(
    { subscriptionStatus: "active", trialEndsAt: now - 10 * dayMs, paidUntil: now + 365 * dayMs },
    now,
  );
  assert.equal(paid.hasActiveProtection, true);
  assert.equal(paid.isPaidActive, true);
  assert.equal(paid.daysRemaining, 365);

  const expired = evaluateSubscription(
    { subscriptionStatus: "active", trialEndsAt: now - 400 * dayMs, paidUntil: now - 1000 },
    now,
  );
  assert.equal(expired.hasActiveProtection, false);
  assert.equal(expired.isExpired, true);
  assert.equal(expired.daysRemaining, 0);
});

test("timingSafeEqualStr compares strings accurately", () => {
  assert.equal(timingSafeEqualStr("abc123", "abc123"), true);
  assert.equal(timingSafeEqualStr("abc123", "abc124"), false);
  assert.equal(timingSafeEqualStr("abc", "abcd"), false);
});

const crypto = require("crypto");
const {
  normalizeWhatsAppPhone,
  expandBrazilPhoneVariants,
  isValidPinFormat,
  hashWhatsAppPin,
  verifyWhatsAppPin,
  verifyMetaSignature,
  parseWhatsAppCommand,
} = require("../lib/whatsapp");
const whatsappWebhook = require("../api/whatsapp-webhook");

test("normalizeWhatsAppPhone normalizes Brazilian and international numbers", () => {
  assert.equal(normalizeWhatsAppPhone("(11) 99999-8888"), "5511999998888");
  assert.equal(normalizeWhatsAppPhone("+55 11 99999-8888"), "5511999998888");
  assert.equal(normalizeWhatsAppPhone("11 3333-4444"), "551133334444");
  assert.equal(normalizeWhatsAppPhone("123"), "");
});

test("expandBrazilPhoneVariants handles 12-digit and 13-digit BR mobile numbers", () => {
  const from13 = expandBrazilPhoneVariants("5511999998888");
  assert.deepEqual(from13.sort(), ["551199998888", "5511999998888"].sort());

  const from12 = expandBrazilPhoneVariants("551199998888");
  assert.deepEqual(from12.sort(), ["551199998888", "5511999998888"].sort());
});

test("hashWhatsAppPin and verifyWhatsAppPin use salted SHA-256 and reject bad PINs", () => {
  assert.equal(isValidPinFormat("1234"), true);
  assert.equal(isValidPinFormat("12345678"), true);
  assert.equal(isValidPinFormat("123"), false);
  assert.equal(isValidPinFormat("12ab"), false);

  const hash = hashWhatsAppPin("uid_abc", "4829");
  assert.equal(hash.length, 64);
  assert.equal(verifyWhatsAppPin("uid_abc", "4829", hash), true);
  assert.equal(verifyWhatsAppPin("uid_abc", "9999", hash), false);
  assert.equal(verifyWhatsAppPin("uid_other", "4829", hash), false);
});

test("verifyMetaSignature validates X-Hub-Signature-256 HMAC", () => {
  const secret = "meta-app-secret-xyz";
  const body = Buffer.from('{"object":"whatsapp_business_account"}', "utf8");
  const sig = "sha256=" + crypto.createHmac("sha256", secret).update(body).digest("hex");

  assert.equal(verifyMetaSignature(body, sig, secret), true);
  assert.equal(verifyMetaSignature(body, sig, "wrong-secret"), false);
  assert.equal(verifyMetaSignature(body, "sha256=deadbeef", secret), false);
});

test("parseWhatsAppCommand parses PT-BR commands, aliases, email+PIN, compact keywords and message payloads", () => {
  assert.deepEqual(parseWhatsAppCommand("Ajuda"), { kind: "HELP" });
  assert.deepEqual(parseWhatsAppCommand("olá"), { kind: "HELP" });

  assert.deepEqual(parseWhatsAppCommand("localizar 4829"), {
    kind: "REMOTE",
    type: "LOCATE_NOW",
    pin: "4829",
    deviceIndex: 1,
    targetEmail: "",
    payloadMessage: "",
  });

  assert.deepEqual(parseWhatsAppCommand("/tocar 4829 #2"), {
    kind: "REMOTE",
    type: "RING_ALARM",
    pin: "4829",
    deviceIndex: 2,
    targetEmail: "",
    payloadMessage: "",
  });

  assert.deepEqual(parseWhatsAppCommand("bip Eder.Godoi@gmail.com 4829 #2"), {
    kind: "REMOTE",
    type: "RING_ALARM",
    pin: "4829",
    deviceIndex: 2,
    targetEmail: "eder.godoi@gmail.com",
    payloadMessage: "",
  });

  assert.deepEqual(parseWhatsAppCommand("bipar 4829"), {
    kind: "REMOTE",
    type: "RING_ALARM",
    pin: "4829",
    deviceIndex: 1,
    targetEmail: "",
    payloadMessage: "",
  });

  assert.deepEqual(parseWhatsAppCommand("CadeMeuCelular_bip_4829"), {
    kind: "REMOTE",
    type: "RING_ALARM",
    pin: "4829",
    deviceIndex: 1,
    targetEmail: "",
    payloadMessage: "",
  });

  assert.deepEqual(parseWhatsAppCommand("CadeMeuCelular_bip_user_test@gmail.com_4829"), {
    kind: "REMOTE",
    type: "RING_ALARM",
    pin: "4829",
    deviceIndex: 1,
    targetEmail: "user_test@gmail.com",
    payloadMessage: "",
  });

  assert.deepEqual(parseWhatsAppCommand("mensagem user@gmail.com 4829 Por favor ligue para devolver!"), {
    kind: "REMOTE",
    type: "SHOW_MESSAGE",
    pin: "4829",
    deviceIndex: 1,
    targetEmail: "user@gmail.com",
    payloadMessage: "Por favor ligue para devolver!",
  });

  assert.deepEqual(parseWhatsAppCommand("status #3 4829"), {
    kind: "STATUS",
    type: null,
    pin: "4829",
    deviceIndex: 3,
    targetEmail: "",
    payloadMessage: "",
  });

  assert.equal(parseWhatsAppCommand("tocar").reason, "MISSING_OR_INVALID_PIN");
  assert.equal(parseWhatsAppCommand("mensagem 4829").reason, "MISSING_MESSAGE");
  assert.equal(parseWhatsAppCommand("batata 4829").reason, "UNKNOWN_COMMAND");
});

test("whatsappWebhook GET verifies Meta challenge token and rejects invalid tokens", async () => {
  process.env.WHATSAPP_VERIFY_TOKEN = "verify-secret-123";

  let statusCode = 0;
  let endedBody = "";
  const mockResOk = {
    setHeader() {},
    status(c) {
      statusCode = c;
      return this;
    },
    end(txt) {
      endedBody = txt;
    },
    json(obj) {
      endedBody = JSON.stringify(obj);
    },
  };

  await whatsappWebhook(
    {
      method: "GET",
      query: {
        "hub.mode": "subscribe",
        "hub.verify_token": "verify-secret-123",
        "hub.challenge": "987654321",
      },
    },
    mockResOk,
  );
  assert.equal(statusCode, 200);
  assert.equal(endedBody, "987654321");

  let errStatus = 0;
  const mockResFail = {
    setHeader() {},
    status(c) {
      errStatus = c;
      return this;
    },
    json() {},
  };
  await whatsappWebhook(
    {
      method: "GET",
      query: {
        "hub.mode": "subscribe",
        "hub.verify_token": "wrong-token",
        "hub.challenge": "987654321",
      },
    },
    mockResFail,
  );
  assert.equal(errStatus, 403);
});

const {
  normalizeAppId,
  generateProtocol,
  generateAccessSecret,
  hashAccessSecret,
  verifyTicketAccess,
  validateNewTicketInput,
  sanitizeTicketForPublic,
} = require("../lib/support");

test("support normalizeAppId resolves aliases for all GOS projects", () => {
  assert.equal(normalizeAppId("CaronaPay"), "caronapaga");
  assert.equal(normalizeAppId("caronaspu"), "caronapaga");
  assert.equal(normalizeAppId("CMC"), "cademeucelular");
  assert.equal(normalizeAppId("NaArea"), "lovepay");
  assert.equal(normalizeAppId("desconhecido"), "outro");
});

test("support ticket creation validation, protocol generation, and access verification", () => {
  const proto = generateProtocol();
  assert.match(proto, /^GOS-\d{6}$/);

  const secret = generateAccessSecret();
  const hash = hashAccessSecret(proto, secret);
  assert.equal(hash.length, 64);

  const badSpam = validateNewTicketInput({
    requesterName: "Bot",
    requesterContact: "bot@spam.com",
    subject: "Spam",
    message: "Spam message",
    website: "https://spam.example",
  });
  assert.equal(badSpam.ok, false);

  const valid = validateNewTicketInput({
    app: "caronapay",
    category: "pagamento",
    requesterName: "Joao Silva",
    requesterContact: "(35) 99999-8888",
    requesterCity: "Passos - MG",
    subject: "Taxa pendente",
    message: "Paguei o Pix e quero confirmar a liberacao.",
  });
  assert.equal(valid.ok, true);
  assert.equal(valid.data.appId, "caronapaga");
  assert.equal(valid.data.contactLast4, "8888");

  const doc = {
    protocol: proto,
    accessSecretHash: hash,
    requesterContact: valid.data.requesterContact,
    appId: valid.data.appId,
    appName: valid.data.appName,
    subject: valid.data.subject,
    status: "OPEN",
  };
  assert.equal(verifyTicketAccess(doc, { secret }), true);
  assert.equal(verifyTicketAccess(doc, { contact: "5535999998888" }), true);
  assert.equal(verifyTicketAccess(doc, { contact: "35999998888" }), true);
  assert.equal(verifyTicketAccess(doc, { contact: "11911112222" }), false);
  assert.equal(verifyTicketAccess(doc, { secret: "wrong" }), false);

  const pub = sanitizeTicketForPublic(doc);
  assert.equal("accessSecretHash" in pub, false);
  assert.equal("requesterContact" in pub, false);
});

const { buildRescueKitEmail, buildTriggerCommandsEmail, resolveEmailProvider } = require("../lib/mailer");

test("buildRescueKitEmail includes rescue panel URL, email, #recuperar shortcut, and escapes HTML", () => {
  const mail = buildRescueKitEmail({
    displayName: "Eder <script>alert(1)</script>",
    email: "Usuario@Exemplo.com",
    panelUrl: "https://cademeucelular.vercel.app/",
  });

  assert.match(mail.subject, /Kit de Resgate/);
  assert.equal(mail.loginLink, "https://cademeucelular.vercel.app/?email=usuario%40exemplo.com");
  assert.equal(mail.resetLink, "https://cademeucelular.vercel.app/?email=usuario%40exemplo.com#recuperar");
  assert.ok(mail.html.includes("https://cademeucelular.vercel.app/?email=usuario%40exemplo.com"));
  assert.ok(mail.html.includes("#recuperar"));
  assert.ok(mail.html.includes("&lt;script&gt;"));
  assert.equal(mail.html.includes("<script>"), false);
  assert.ok(mail.text.includes("usuario@exemplo.com"));
});

test("buildTriggerCommandsEmail includes real PIN commands for WhatsApp and SMS and escapes HTML", () => {
  const mail = buildTriggerCommandsEmail({
    displayName: "Eder <b>Test</b>",
    email: "eder@exemplo.com",
    pin: "2203",
    smsEnabled: true,
    whatsappEnabled: true,
    panelUrl: "https://cademeucelular.vercel.app",
  });

  assert.match(mail.subject, /comandos/i);
  assert.equal(mail.bipCmd, "CadeMeuCelular_bip_2203");
  assert.equal(mail.gpsCmd, "CadeMeuCelular_gps_2203");
  assert.ok(mail.text.includes("CadeMeuCelular_bip_2203"));
  assert.ok(mail.text.includes("WhatsApp Pessoal + SMS Offline"));
  assert.ok(mail.html.includes("CadeMeuCelular_bip_2203"));
  assert.ok(mail.html.includes("&lt;b&gt;Test&lt;/b&gt;"));
  assert.equal(mail.html.includes("<b>Test</b>"), false);
});

test("resolveEmailProvider prefers Resend, falls back to Gmail/SMTP, or returns none", () => {
  assert.equal(resolveEmailProvider({}).type, "none");
  assert.equal(resolveEmailProvider({ RESEND_API_KEY: "re_123" }).type, "resend");
  const smtp = resolveEmailProvider({ SMTP_USER: "a@gmail.com", SMTP_PASS: "app-pass" });
  assert.equal(smtp.type, "smtp");
  assert.equal(smtp.host, "smtp.gmail.com");
  assert.equal(smtp.port, 465);
});

const { isAllowedAdminEmail } = require("../lib/security");

test("isAllowedAdminEmail and issueHubToken preserve Google profile metadata", () => {
  process.env.HUB_ADMIN_EMAILS = "eder.godoi@gmail.com, contatocaronapaga@gmail.com";
  assert.equal(isAllowedAdminEmail("Eder.Godoi@gmail.com"), true);
  assert.equal(isAllowedAdminEmail("contatocaronapaga@gmail.com"), true);
  assert.equal(isAllowedAdminEmail("intruder@gmail.com"), false);

  const token = issueHubToken("eder.godoi@gmail.com", {
    name: "Eder Godoi",
    picture: "https://lh3.googleusercontent.com/avatar.jpg",
    provider: "google.com",
  });
  const decoded = verifyHubToken(token);
  assert.equal(decoded.email, "eder.godoi@gmail.com");
  assert.equal(decoded.name, "Eder Godoi");
  assert.equal(decoded.provider, "google.com");
});

const { PLAN_CATALOG, getPlanById, buildPixBrCode } = require("../lib/security");

test("PLAN_CATALOG exposes 24h (R$20), Individual (R$50), and Familiar 3 contas (R$70)", () => {
  assert.equal(PLAN_CATALOG.length, 3);
  const p24 = getPlanById("pass_24h");
  assert.equal(p24.priceBrl, 20);
  assert.equal(p24.durationHours, 24);
  const ind = getPlanById("individual");
  assert.equal(ind.priceBrl, 50);
  assert.equal(ind.maxAccounts, 1);
  const fam = getPlanById("family");
  assert.equal(fam.priceBrl, 70);
  assert.equal(fam.maxAccounts, 3);

  const now = 1_750_000_000_000;
  const ev = evaluateSubscription(
    { subscriptionStatus: "active", planType: "pass_24h", paidUntil: now + 12 * 3600 * 1000 },
    now,
  );
  assert.equal(ev.hasActiveProtection, true);
  assert.equal(ev.isPass24h, true);
  assert.equal(ev.hoursRemaining, 12);

  const brCode = buildPixBrCode({
    pixKey: "eder.godoi@gmail.com",
    merchantName: "GOS Apps",
    merchantCity: "Passos",
    amountBrl: 70,
    txId: "CMCFAM01",
  });
  assert.equal(brCode.startsWith("000201"), true);
  assert.equal(brCode.includes("540570.00"), true);
  assert.equal(brCode.includes("br.gov.bcb.pix"), true);
});

const {
  DEFAULT_GITHUB_RAW_APK_URL,
  isSafeDownloadUrl,
  extractApkFromGithubRelease,
  resolveLatestApkRelease,
} = require("../lib/releaseResolver");

test("releaseResolver prioritizes Firestore, prevents self-redirect loops, and falls back to GitHub Release then main latest APK", async () => {
  assert.equal(isSafeDownloadUrl("https://cademeucelular.vercel.app/baixar", "cademeucelular.vercel.app"), false);
  assert.equal(isSafeDownloadUrl("https://cademeucelular.vercel.app/download", "cademeucelular.vercel.app"), false);
  assert.equal(isSafeDownloadUrl("http://insecure.example.com/app.apk"), false);
  assert.equal(isSafeDownloadUrl(DEFAULT_GITHUB_RAW_APK_URL, "cademeucelular.vercel.app"), true);

  // 1. Firestore valid reachable URL wins
  const fromFs = await resolveLatestApkRelease({
    readFirestoreDocs: async () => ({
      releaseDoc: {
        apkUrl: "https://github.com/gos-io-tech/CadeMeuCelular/releases/download/v1.2.0/CadeMeuCelular-v1.2.0.apk",
        latestVersionName: "1.2.0",
        latestVersionCode: 3,
      },
      appDoc: null,
    }),
    verifyUrlReachable: async () => true,
    fetchGithubLatest: async () => {
      throw new Error("should not call github when firestore has valid apkUrl");
    },
    requestHost: "cademeucelular.vercel.app",
  });
  assert.equal(fromFs.source, "firestore");
  assert.equal(fromFs.versionName, "1.2.0");
  assert.equal(fromFs.versionCode, 3);

  // 1b. Dead/404 Firestore URL automatically falls back to canonical main APK
  const fromDeadFs = await resolveLatestApkRelease({
    readFirestoreDocs: async () => ({
      releaseDoc: {
        apkUrl: "https://github.com/edergodoi/CadeMeuCelular/releases/latest/download/CadeMeuCelular.apk",
        latestVersionName: "1.0.0",
        latestVersionCode: 1,
      },
      appDoc: null,
    }),
    verifyUrlReachable: async () => false,
    fetchGithubLatest: async () => null,
    requestHost: "cademeucelular.vercel.app",
  });
  assert.equal(fromDeadFs.source, "github_main");
  assert.equal(fromDeadFs.url, DEFAULT_GITHUB_RAW_APK_URL);

  // 2. Self-redirect loop in Firestore skips safely to GitHub Release
  const fromGhRelease = await resolveLatestApkRelease({
    readFirestoreDocs: async () => ({
      releaseDoc: {
        apkUrl: "https://cademeucelular.vercel.app/baixar",
        latestVersionName: "1.3.0",
      },
      appDoc: null,
    }),
    verifyUrlReachable: async () => true,
    fetchGithubLatest: async () => ({
      tag_name: "v1.3.0",
      body: "Novidades SOS",
      assets: [
        { name: "checksums.txt", browser_download_url: "https://example.com/checksums.txt" },
        {
          name: "CadeMeuCelular-v1.3.0-release.apk",
          size: 12345678,
          browser_download_url: "https://github.com/gos-io-tech/CadeMeuCelular/releases/download/v1.3.0/CadeMeuCelular-v1.3.0-release.apk",
        },
      ],
    }),
    requestHost: "cademeucelular.vercel.app",
  });
  assert.equal(fromGhRelease.source, "github_release");
  assert.equal(fromGhRelease.versionName, "1.3.0");
  assert.match(fromGhRelease.url, /v1\.3\.0-release\.apk$/);

  // 3. When Firestore & GitHub Releases are empty, falls back to canonical latest APK in main
  const fromMain = await resolveLatestApkRelease({
    readFirestoreDocs: async () => ({ releaseDoc: null, appDoc: null }),
    verifyUrlReachable: async () => false,
    fetchGithubLatest: async () => null,
    requestHost: "cademeucelular.vercel.app",
  });
  assert.equal(fromMain.source, "github_main");
  assert.equal(fromMain.url, DEFAULT_GITHUB_RAW_APK_URL);

  assert.equal(extractApkFromGithubRelease({ assets: [] }), null);
});

const firebaseAdminLib = require("../lib/firebaseAdmin");
const pixHandler = require("../api/billing/pix");

test("firebaseAdmin exports getAdmin/getAuth and approvePixPaymentAtomically is idempotent", async () => {
  assert.equal(typeof firebaseAdminLib.getFirebaseAdmin, "function");
  assert.equal(typeof firebaseAdminLib.getAdmin, "function");
  assert.equal(typeof firebaseAdminLib.getAuth, "function");
  assert.equal(typeof firebaseAdminLib.getDb, "function");
  assert.equal(typeof firebaseAdminLib.verifyFirebaseIdToken, "function");

  // Fake in-memory Firestore transactional store
  const store = new Map();
  store.set("pix_payments/mp_999", {
    paymentId: "mp_999",
    uid: "user_1",
    planId: "individual",
    status: "pending",
  });
  store.set("users/user_1", { subscriptionStatus: "trial" });

  const makeRef = (key) => ({ key });
  const fakeDb = {
    collection: (col) => ({ doc: (id) => makeRef(`${col}/${id}`) }),
    runTransaction: async (fn) => {
      const tx = {
        get: async (ref) => ({
          exists: store.has(ref.key),
          data: () => store.get(ref.key),
        }),
        set: (ref, data, opts) => {
          const prev = opts?.merge && store.has(ref.key) ? store.get(ref.key) : {};
          store.set(ref.key, { ...prev, ...data });
        },
      };
      return await fn(tx);
    },
  };
  const fakeAdmin = {
    firestore: {
      FieldValue: { serverTimestamp: () => "SERVER_TS" },
      Timestamp: { fromMillis: (ms) => ({ toMillis: () => ms }) },
    },
  };

  const first = await pixHandler.approvePixPaymentAtomically(fakeDb, fakeAdmin, { paymentId: "mp_999" });
  assert.equal(first.alreadyApproved, false);
  assert.equal(first.planId, "individual");
  assert.ok(first.paidUntilMs > Date.now());

  const second = await pixHandler.approvePixPaymentAtomically(fakeDb, fakeAdmin, { paymentId: "mp_999" });
  assert.equal(second.alreadyApproved, true);
  assert.equal(second.paidUntilMs, first.paidUntilMs);
  assert.equal(store.get("users/user_1").paidUntil.toMillis(), first.paidUntilMs);
});







