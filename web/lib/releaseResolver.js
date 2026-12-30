/**
 * Resolvedor dinamico da release mais recente do APK CadeMeuCelular.
 *
 * Ordem de prioridade (sempre entrega a versao mais recente sem risco de loop):
 *   1. Firestore `config/release` (campo `apkUrl` / `downloadUrl`) ou fallback `config/app.apkDownloadUrl`
 *   2. GitHub Releases API (`/repos/gos-io-tech/CadeMeuCelular/releases/latest`) -> primeiro asset `.apk`
 *   3. Fallback permanente do branch `main` no GitHub (`releases/CadeMeuCelular-latest.apk`)
 */

const GITHUB_OWNER = "gos-io-tech";
const GITHUB_REPO = "CadeMeuCelular";
const DEFAULT_VERSION_NAME = "1.0.0";
const DEFAULT_GITHUB_RAW_APK_URL =
  `https://github.com/${GITHUB_OWNER}/${GITHUB_REPO}/raw/main/releases/CadeMeuCelular-latest.apk`;
const GITHUB_LATEST_RELEASE_API =
  `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases/latest`;

const SELF_DOWNLOAD_PATHS = new Set([
  "/baixar",
  "/baixar/",
  "/download",
  "/download/",
  "/baixar.apk",
  "/api/download",
]);

function normalizeHost(rawHost) {
  return String(rawHost || "").trim().toLowerCase().replace(/:\d+$/, "");
}

function isSafeDownloadUrl(rawUrl, requestHost = "") {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed || trimmed.length > 500) return false;
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return false;
  }
  if (parsed.protocol !== "https:") return false;

  const targetHost = normalizeHost(parsed.hostname);
  const reqHost = normalizeHost(requestHost);
  const targetPath = parsed.pathname.toLowerCase();
  const isKnownSelfHost =
    targetHost === "cademeucelular.vercel.app" ||
    (reqHost && targetHost === reqHost);

  if (isKnownSelfHost && SELF_DOWNLOAD_PATHS.has(targetPath)) {
    return false;
  }
  return true;
}

function extractApkFromGithubRelease(releaseJson) {
  if (!releaseJson || typeof releaseJson !== "object") return null;
  const assets = Array.isArray(releaseJson.assets) ? releaseJson.assets : [];
  const apkAsset = assets.find((asset) => {
    const name = String(asset?.name || "").toLowerCase();
    const url = String(asset?.browser_download_url || "").trim();
    return name.endsWith(".apk") && url.startsWith("https://");
  });
  if (!apkAsset) return null;

  const rawTag = String(releaseJson.tag_name || releaseJson.name || "").trim();
  const cleanVersion = rawTag.replace(/^v/i, "") || DEFAULT_VERSION_NAME;
  return {
    url: String(apkAsset.browser_download_url).trim(),
    versionName: cleanVersion,
    fileName: String(apkAsset.name || "CadeMeuCelular-latest.apk"),
    sizeBytes: Number(apkAsset.size || 0) || 0,
    releaseNotes: String(releaseJson.body || "").trim().slice(0, 500),
  };
}

async function defaultFetchGithubLatest(env = process.env) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 3500);
  try {
    const headers = {
      Accept: "application/vnd.github+json",
      "User-Agent": "CadeMeuCelular-ReleaseResolver/1.0",
    };
    const token = String(env?.GITHUB_TOKEN || "").trim();
    if (token) headers.Authorization = `Bearer ${token}`;

    const resp = await fetch(GITHUB_LATEST_RELEASE_API, {
      method: "GET",
      headers,
      signal: controller.signal,
    });
    if (!resp.ok) return null;
    return await resp.json();
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

async function defaultVerifyUrlReachable(url) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 2500);
  try {
    const resp = await fetch(url, {
      method: "HEAD",
      redirect: "follow",
      headers: { "User-Agent": "CadeMeuCelular-ReleaseResolver/1.0" },
      signal: controller.signal,
    });
    if (resp.ok) return true;
    // Alguns CDNs bloqueiam HEAD (405), mas 404/410/403 significa link morto
    return resp.status === 405;
  } catch {
    return false;
  } finally {
    clearTimeout(timer);
  }
}

async function resolveLatestApkRelease({
  readFirestoreDocs = null,
  fetchGithubLatest = defaultFetchGithubLatest,
  verifyUrlReachable = defaultVerifyUrlReachable,
  requestHost = "",
  env = process.env,
} = {}) {
  let firestoreVersionName = "";
  let firestoreVersionCode = 0;
  let firestoreReleaseNotes = "";

  // 1. Prioridade maxima: Firestore config/release (com fallback config/app)
  //    Valida via HEAD se o link realmente existe (2xx) para nunca redirecionar para 404!
  if (typeof readFirestoreDocs === "function") {
    try {
      const { releaseDoc, appDoc } = (await readFirestoreDocs()) || {};
      const release = releaseDoc && typeof releaseDoc === "object" ? releaseDoc : {};
      const app = appDoc && typeof appDoc === "object" ? appDoc : {};

      firestoreVersionName = String(
        release.latestVersionName || release.versionName || app.latestVersionName || "",
      ).trim();
      firestoreVersionCode = Number(
        release.latestVersionCode || release.versionCode || 0,
      ) || 0;
      firestoreReleaseNotes = String(release.releaseNotes || "").trim();

      const candidateUrl = String(
        release.apkUrl || release.downloadUrl || app.apkDownloadUrl || "",
      ).trim();

      if (isSafeDownloadUrl(candidateUrl, requestHost)) {
        const reachable =
          typeof verifyUrlReachable === "function"
            ? await verifyUrlReachable(candidateUrl)
            : true;
        if (reachable) {
          return {
            url: candidateUrl,
            versionName: firestoreVersionName || DEFAULT_VERSION_NAME,
            versionCode: firestoreVersionCode || 1,
            releaseNotes: firestoreReleaseNotes,
            source: "firestore",
          };
        }
      }
    } catch {
      // Segue para GitHub Releases se Firestore estiver indisponivel
    }
  }

  // 2. Prioridade secundaria: GitHub Releases (latest tag com asset .apk)
  if (typeof fetchGithubLatest === "function") {
    try {
      const ghRelease = await fetchGithubLatest(env);
      const parsed = extractApkFromGithubRelease(ghRelease);
      if (parsed && isSafeDownloadUrl(parsed.url, requestHost)) {
        return {
          url: parsed.url,
          versionName: parsed.versionName || firestoreVersionName || DEFAULT_VERSION_NAME,
          versionCode: firestoreVersionCode || 1,
          fileName: parsed.fileName,
          sizeBytes: parsed.sizeBytes,
          releaseNotes: parsed.releaseNotes || firestoreReleaseNotes,
          source: "github_release",
        };
      }
    } catch {
      // Segue para o APK canonico do branch main
    }
  }

  // 3. Fallback garantido: APK canonico sempre atualizado no repositorio publico
  const fallbackUrl = String(env?.LATEST_APK_FALLBACK_URL || "").trim();
  const finalUrl = isSafeDownloadUrl(fallbackUrl, requestHost)
    ? fallbackUrl
    : DEFAULT_GITHUB_RAW_APK_URL;

  return {
    url: finalUrl,
    versionName: firestoreVersionName || DEFAULT_VERSION_NAME,
    versionCode: firestoreVersionCode || 1,
    releaseNotes: firestoreReleaseNotes,
    source: "github_main",
  };
}

module.exports = {
  GITHUB_OWNER,
  GITHUB_REPO,
  DEFAULT_VERSION_NAME,
  DEFAULT_GITHUB_RAW_APK_URL,
  GITHUB_LATEST_RELEASE_API,
  isSafeDownloadUrl,
  extractApkFromGithubRelease,
  defaultVerifyUrlReachable,
  resolveLatestApkRelease,
};
