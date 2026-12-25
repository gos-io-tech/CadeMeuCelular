const {
  handleOptions,
  sendJson,
  parseBody,
  timingSafeEqualStr,
  issueHubToken,
  requireHubAdmin,
} = require("../../lib/security");
const { verifyFirebaseIdToken } = require("../../lib/firebaseAdmin");

module.exports = async function handler(req, res) {
  if (handleOptions(req, res)) return;

  if (req.method === "GET") {
    const session = requireHubAdmin(req);
    if (!session) return sendJson(res, 401, { ok: false, error: "Nao autenticado." });
    return sendJson(res, 200, { ok: true, email: session.email, exp: session.exp });
  }

  if (req.method !== "POST") {
    return sendJson(res, 405, { error: "Metodo nao permitido." });
  }

  const expectedEmail = String(process.env.HUB_ADMIN_EMAIL || "eder.godoi@gmail.com").trim().toLowerCase();
  const body = parseBody(req);

  // Opcao 1: Login via Firebase Auth ID Token (usa a propria conta eder.godoi@gmail.com cadastrada no CadeMeuCelular)
  const firebaseIdToken = String(body.firebaseIdToken || "").trim();
  if (firebaseIdToken) {
    try {
      const decoded = await verifyFirebaseIdToken(firebaseIdToken);
      const tokenEmail = String(decoded.email || "").trim().toLowerCase();
      if (!timingSafeEqualStr(tokenEmail, expectedEmail)) {
        return sendJson(res, 403, { error: "Esta conta Firebase nao tem permissao de administrador do Hub." });
      }
      const token = issueHubToken(expectedEmail);
      return sendJson(res, 200, { ok: true, token, email: expectedEmail, mode: "firebase" });
    } catch (err) {
      return sendJson(res, 401, { error: err.message || "Falha ao validar token Firebase." });
    }
  }

  // Opcao 2: Login via senha mestre configurada em HUB_ADMIN_PASSWORD no Vercel
  const expectedPass = String(process.env.HUB_ADMIN_PASSWORD || "").trim();
  if (!expectedPass) {
    return sendJson(res, 400, {
      error: "Use o botao 'Entrar com Conta Firebase' (ou configure HUB_ADMIN_PASSWORD no Vercel).",
    });
  }

  const email = String(body.email || "").trim().toLowerCase();
  const password = String(body.password || "");

  if (!timingSafeEqualStr(email, expectedEmail) || !timingSafeEqualStr(password, expectedPass)) {
    return sendJson(res, 401, { error: "Credenciais de administrador invalidas." });
  }

  const token = issueHubToken(expectedEmail);
  return sendJson(res, 200, {
    ok: true,
    token,
    email: expectedEmail,
    mode: "password",
  });
};
