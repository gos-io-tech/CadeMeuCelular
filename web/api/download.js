/**
 * Endpoint permanente de download da versao mais recente do APK CadeMeuCelular.
 *
 * URLs publicas (via vercel.json):
 *   - https://cademeucelular.vercel.app/baixar
 *   - https://cademeucelular.vercel.app/download
 *   - https://cademeucelular.vercel.app/api/download?format=json (metadados da release)
 *
 * Retorna sempre `Cache-Control: no-store` para garantir que links antigos
 * compartilhados no WhatsApp ou no site entreguem sempre o APK mais recente.
 */
const { getDb } = require("../lib/firebaseAdmin");
const { resolveLatestApkRelease } = require("../lib/releaseResolver");

async function readFirestoreReleaseDocs() {
  if (!process.env.FIREBASE_SERVICE_ACCOUNT_JSON) return null;
  const db = getDb();
  const [releaseSnap, appSnap] = await Promise.all([
    db.collection("config").doc("release").get(),
    db.collection("config").doc("app").get(),
  ]);
  return {
    releaseDoc: releaseSnap.exists ? releaseSnap.data() : null,
    appDoc: appSnap.exists ? appSnap.data() : null,
  };
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
  res.setHeader("Pragma", "no-cache");
  res.setHeader("Expires", "0");

  if (req.method !== "GET" && req.method !== "HEAD") {
    return res.status(405).json({ error: "Metodo nao permitido." });
  }

  try {
    const requestHost = req.headers?.["x-forwarded-host"] || req.headers?.host || "";
    const resolved = await resolveLatestApkRelease({
      readFirestoreDocs: readFirestoreReleaseDocs,
      requestHost,
    });

    const format = String(req.query?.format || "").toLowerCase();
    if (format === "json") {
      return res.status(200).json({
        ok: true,
        downloadPath: "/baixar",
        apkUrl: resolved.url,
        versionName: resolved.versionName,
        versionCode: resolved.versionCode,
        source: resolved.source,
        releaseNotes: resolved.releaseNotes || "",
      });
    }

    res.setHeader("Location", resolved.url);
    return res.status(302).end();
  } catch (err) {
    return res.status(500).json({
      ok: false,
      error: "Nao foi possivel localizar a versao mais recente do aplicativo.",
      detail: err?.message || "unknown_error",
    });
  }
};
