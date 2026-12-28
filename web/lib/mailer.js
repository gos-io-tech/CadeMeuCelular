/**
 * Gerador e enviador do E-mail "Kit de Resgate" do CadeMeuCelular.
 * Suporta automaticamente:
 *   1. Resend (RESEND_API_KEY)
 *   2. Gmail SMTP / SMTP generico (SMTP_USER + SMTP_PASS ou GMAIL_USER + GMAIL_APP_PASSWORD)
 *
 * Por seguranca anti-roubo, NUNCA envia a senha em texto puro no corpo do e-mail;
 * inclui o link direto do painel de resgate, o e-mail cadastrado, os comandos de emergencia
 * (Web, SMS offline e WhatsApp) e o atalho de 1 clique para redefinir a senha.
 */

function escapeHtml(raw) {
  return String(raw || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function buildRescueKitEmail({ displayName, email, panelUrl = "https://cademeucelular.vercel.app" }) {
  const cleanPanel = String(panelUrl || "https://cademeucelular.vercel.app").trim().replace(/\/+$/, "");
  const cleanEmail = String(email || "").trim().toLowerCase();
  const safeName = escapeHtml(String(displayName || "").trim() || cleanEmail.split("@")[0] || "Cliente");
  const safeEmail = escapeHtml(cleanEmail);
  const loginLink = `${cleanPanel}/?email=${encodeURIComponent(cleanEmail)}`;
  const resetLink = `${cleanPanel}/?email=${encodeURIComponent(cleanEmail)}#recuperar`;

  const subject = "Kit de Resgate — Cadê Meu Celular? (Guarde este e-mail)";

  const text = [
    `Olá, ${String(displayName || "").trim() || "cliente"}!`,
    "",
    "Sua proteção no Cadê Meu Celular? está ativa. Guarde este e-mail — ele facilita encontrar ou bloquear seu celular a partir de qualquer computador ou celular de um amigo.",
    "",
    `Painel de Resgate Web: ${loginLink}`,
    `Seu e-mail de acesso: ${cleanEmail}`,
    "",
    "Esqueceu a senha na hora do desespero?",
    `Recupere o acesso em 1 clique: ${resetLink}`,
    "(Por segurança anti-roubo, nunca enviamos sua senha em texto puro por e-mail.)",
    "",
    "Como resgatar seu celular rapidamente:",
    `1. Pela internet (PC ou celular de um amigo): acesse ${cleanPanel} com seu e-mail para tocar a sirene no máximo (mesmo no silencioso), localizar no Google Maps, exibir mensagem ou bloquear a tela.`,
    "2. Sem internet (SMS offline): peça a um amigo enviar SMS com CadeMeuCelular_bip_SEUPIN (toca sirene) ou localizar SEUPIN (responde GPS).",
    "3. Pelo WhatsApp: com o gatilho local ativado no app, qualquer amigo pode mandar o comando com seu PIN direto para o seu WhatsApp.",
    "",
    "Planos Pix disponíveis no app após os 7 dias grátis:",
    "- Ação Única (validade de 24 horas): R$ 20,00",
    "- Individual (1 ano / 1 conta): R$ 50,00",
    "- Familiar (1 ano / até 3 contas): R$ 70,00",
    "",
    "Equipe GOS Apps — Cadê Meu Celular?",
  ].join("\n");

  const html = `<!doctype html>
<html lang="pt-BR">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${escapeHtml(subject)}</title>
</head>
<body style="margin:0;padding:0;background:#0b1120;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;color:#e2e8f0;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:#0b1120;padding:24px 12px;">
    <tr>
      <td align="center">
        <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="max-width:560px;background:#111c33;border:1px solid #1e293b;border-radius:16px;overflow:hidden;">
          <tr>
            <td style="padding:24px 24px 16px;background:linear-gradient(135deg,#081224,#0f2a3d);border-bottom:1px solid #1e293b;">
              <table role="presentation" cellspacing="0" cellpadding="0">
                <tr>
                  <td style="vertical-align:middle;padding-right:12px;">
                    <img src="${escapeHtml(cleanPanel)}/icon.svg" width="46" height="46" alt="Cad&ecirc;MeuCelular" style="display:block;border-radius:12px;border:1px solid #10b981;" />
                  </td>
                  <td style="vertical-align:middle;">
                    <div style="font-size:11px;letter-spacing:1.2px;text-transform:uppercase;color:#34d399;font-weight:700;">Kit de Resgate &bull; GOS Apps</div>
                    <h1 style="margin:4px 0 2px;font-size:21px;line-height:1.25;color:#ffffff;">Cad&ecirc; Meu Celular?</h1>
                    <p style="margin:0;font-size:13px;color:#cbd5e1;">Guarde este e-mail para localizar ou fazer seu aparelho tocar em segundos.</p>
                  </td>
                </tr>
              </table>
            </td>
          </tr>
          <tr>
            <td style="padding:24px;">
              <p style="margin:0 0 14px;font-size:15px;line-height:1.5;color:#f1f5f9;">Ol&aacute;, <strong>${safeName}</strong>!</p>
              <p style="margin:0 0 18px;font-size:14px;line-height:1.6;color:#cbd5e1;">
                Seu cadastro foi conclu&iacute;do com sucesso. Se voc&ecirc; perder o celular em casa ou na rua, basta abrir o painel abaixo em qualquer navegador (computador ou celular de um amigo):
              </p>

              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:#0f172a;border:1px solid #334155;border-radius:12px;margin-bottom:18px;">
                <tr>
                  <td style="padding:16px;">
                    <div style="font-size:12px;color:#94a3b8;text-transform:uppercase;letter-spacing:0.6px;">Seus dados de acesso</div>
                    <div style="margin-top:8px;font-size:14px;color:#f8fafc;"><strong>E-mail cadastrado:</strong> ${safeEmail}</div>
                    <div style="margin-top:6px;font-size:13px;color:#94a3b8;">
                      Por seguran&ccedil;a anti-roubo, n&atilde;o exibimos sua senha aqui (assim quem pegar seu aparelho com o e-mail aberto n&atilde;o consegue desativar a prote&ccedil;&atilde;o).
                    </div>
                  </td>
                </tr>
              </table>

              <div style="text-align:center;margin:20px 0 12px;">
                <a href="${escapeHtml(loginLink)}" style="display:inline-block;background:#2563eb;color:#ffffff;text-decoration:none;font-weight:700;font-size:15px;padding:14px 24px;border-radius:10px;">
                  Abrir Painel de Resgate
                </a>
              </div>
              <div style="text-align:center;margin-bottom:22px;">
                <a href="${escapeHtml(resetLink)}" style="display:inline-block;color:#93c5fd;text-decoration:underline;font-size:13px;">
                  Esqueci minha senha &mdash; recuperar acesso em 1 clique
                </a>
              </div>

              <div style="border-top:1px solid #1e293b;padding-top:18px;margin-top:6px;">
                <div style="font-size:14px;font-weight:700;color:#f8fafc;margin-bottom:10px;">3 formas r&aacute;pidas de resgatar seu celular:</div>
                <ol style="margin:0;padding-left:18px;font-size:13px;line-height:1.65;color:#cbd5e1;">
                  <li><strong>Painel Web:</strong> entre em <a href="${escapeHtml(loginLink)}" style="color:#60a5fa;">${escapeHtml(cleanPanel)}</a> para tocar a sirene no volume m&aacute;ximo (mesmo no silencioso), ver o GPS no Maps ou ativar o Modo Perdido.</li>
                  <li><strong>SMS sem internet:</strong> qualquer amigo pode enviar <code style="background:#1e293b;padding:2px 5px;border-radius:4px;color:#f8fafc;">CadeMeuCelular_bip_SEUPIN</code> ou <code style="background:#1e293b;padding:2px 5px;border-radius:4px;color:#f8fafc;">localizar SEUPIN</code>.</li>
                  <li><strong>WhatsApp e Palmas:</strong> configure seu PIN na aba <em>Gatilhos</em> do app para acionar por mensagem no pr&oacute;prio WhatsApp ou batendo palmas em casa.</li>
                </ol>
              </div>

              <div style="margin-top:20px;padding:12px 14px;background:#0f172a;border-radius:10px;border:1px solid #1e293b;font-size:12px;line-height:1.5;color:#94a3b8;">
                <strong style="color:#e2e8f0;">Planos Pix diretos (ap&oacute;s os 7 dias gr&aacute;tis):</strong><br/>
                A&ccedil;&atilde;o &Uacute;nica (validade 24h): R$ 20 &bull; Individual (1 ano): R$ 50 &bull; Familiar (3 contas / 1 ano): R$ 70.
              </div>
            </td>
          </tr>
          <tr>
            <td style="padding:14px 24px;background:#0f172a;border-top:1px solid #1e293b;font-size:11px;color:#64748b;text-align:center;">
              GOS Apps &bull; Cade Meu Celular? &bull; E-mail autom&aacute;tico de cadastro
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>`;

  return { subject, text, html, loginLink, resetLink };
}

function resolveEmailProvider(env = process.env) {
  const resendKey = String(env.RESEND_API_KEY || "").trim();
  if (resendKey) {
    return {
      type: "resend",
      apiKey: resendKey,
      from: String(env.EMAIL_FROM || "CadeMeuCelular <onboarding@resend.dev>").trim(),
    };
  }

  const smtpUser = String(env.SMTP_USER || env.GMAIL_USER || "").trim();
  const smtpPass = String(env.SMTP_PASS || env.GMAIL_APP_PASSWORD || "").trim();
  if (smtpUser && smtpPass) {
    return {
      type: "smtp",
      host: String(env.SMTP_HOST || "smtp.gmail.com").trim(),
      port: Number(env.SMTP_PORT || 465),
      secure: String(env.SMTP_SECURE || "true").toLowerCase() !== "false",
      user: smtpUser,
      pass: smtpPass,
      from: String(env.EMAIL_FROM || `CadeMeuCelular <${smtpUser}>`).trim(),
    };
  }

  return { type: "none" };
}

async function sendEmail({ to, subject, text, html }, env = process.env) {
  const provider = resolveEmailProvider(env);
  if (provider.type === "none") {
    return {
      sent: false,
      provider: "none",
      reason: "email_provider_not_configured",
    };
  }

  if (provider.type === "resend") {
    const resp = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${provider.apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        from: provider.from,
        to: [to],
        subject,
        text,
        html,
        headers: { "Content-Language": "pt-BR" },
      }),
    });
    const data = await resp.json().catch(() => ({}));
    if (!resp.ok) {
      throw new Error(data.message || `Resend HTTP ${resp.status}`);
    }
    return { sent: true, provider: "resend", id: String(data.id || "") };
  }

  const nodemailer = require("nodemailer");
  const transporter = nodemailer.createTransport({
    host: provider.host,
    port: provider.port,
    secure: provider.secure,
    auth: {
      user: provider.user,
      pass: provider.pass,
    },
  });

  const info = await transporter.sendMail({
    from: provider.from,
    to,
    subject,
    text,
    html,
    headers: { "Content-Language": "pt-BR" },
  });

  return { sent: true, provider: "smtp", id: String(info.messageId || "") };
}

module.exports = {
  escapeHtml,
  buildRescueKitEmail,
  resolveEmailProvider,
  sendEmail,
};
