package com.gos.cademeucelular.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Repositorio central de autenticacao (Firebase Auth), dados em tempo real (Cloud Firestore)
 * e validacao de assinatura Google Play via backend Vercel.
 */
class CadeRepository {
    private val auth: FirebaseAuth = Firebase.auth.apply {
        setLanguageCode("pt-BR")
    }
    private val db: FirebaseFirestore = Firebase.firestore
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    val currentUid: String?
        get() = auth.currentUser?.uid

    val currentEmail: String
        get() = auth.currentUser?.email.orEmpty()

    suspend fun fetchAppConfig(): AppConfig {
        return runCatching {
            val doc = db.collection("config").document("app").get().await()
            val releaseDoc = runCatching {
                db.collection("config").document("release").get().await()
            }.getOrNull()

            val latestCodeFromRelease = releaseDoc?.getLong("latestVersionCode")?.toInt()
                ?: releaseDoc?.getLong("versionCode")?.toInt()
                ?: 1
            val latestNameFromRelease = releaseDoc?.getString("latestVersionName")
                ?: releaseDoc?.getString("versionName")
                ?: doc.getString("latestVersionName").orEmpty().ifBlank { "1.0.0" }
            val webPanelUrl = doc.getString("webPanelUrl").orEmpty()
                .ifBlank { "https://cademeucelular.vercel.app" }
                .trimEnd('/')
            val apkUrlFromRelease = (
                releaseDoc?.getString("apkUrl")
                    ?: releaseDoc?.getString("downloadUrl")
                    ?: doc.getString("apkDownloadUrl")
                ).orEmpty().trim().ifBlank { "$webPanelUrl/baixar" }
            val releaseNotes = releaseDoc?.getString("releaseNotes")
                ?: releaseDoc?.getString("notes")
                ?: ""
            val mandatory = releaseDoc?.getBoolean("mandatory") ?: false

            AppConfig(
                pass24hPriceBrl = doc.getDouble("pass24hPriceBrl") ?: 20.0,
                annualPriceBrl = doc.getDouble("annualPriceBrl") ?: 50.0,
                familyPriceBrl = doc.getDouble("familyPriceBrl") ?: 70.0,
                familyMaxAccounts = (doc.getLong("familyMaxAccounts") ?: 3L).toInt(),
                trialDays = (doc.getLong("trialDays") ?: 7L).toInt(),
                pixKey = doc.getString("pixKey").orEmpty(),
                pixMerchantName = doc.getString("pixMerchantName").orEmpty().ifBlank { "GOS APPS" },
                pixMerchantCity = doc.getString("pixMerchantCity").orEmpty().ifBlank { "PASSOS" },
                playProductIdAnnual = doc.getString("playProductIdAnnual").orEmpty().ifBlank { "cmc_annual_5000" },
                playProductIdFamily = doc.getString("playProductIdFamily").orEmpty().ifBlank { "cmc_family_7000" },
                minVersionCode = (doc.getLong("minVersionCode") ?: 1L).toInt(),
                latestVersionCode = latestCodeFromRelease,
                latestVersionName = latestNameFromRelease,
                apkDownloadUrl = apkUrlFromRelease,
                releaseNotes = releaseNotes,
                mandatoryUpdate = mandatory,
                webPanelUrl = webPanelUrl,
                supportWhatsApp = doc.getString("supportWhatsApp").orEmpty(),
                botWhatsApp = doc.getString("botWhatsApp").orEmpty(),
            )
        }.getOrDefault(AppConfig())
    }

    /** Gera cobranca Pix / Mercado Pago direta (sem taxa da Play Store) para os 3 planos. */
    suspend fun createPixCharge(
        webPanelUrl: String,
        planTier: PlanTier,
        config: AppConfig,
    ): PixChargeResult = withContext(Dispatchers.IO) {
        val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
            ?: error("Sessao expirada. Faca login novamente.")

        val base = webPanelUrl.trim().trimEnd('/').ifBlank { "https://cademeucelular.vercel.app" }
        val payload = JSONObject().put("planId", planTier.wireId).toString()
        val req = Request.Builder()
            .url("$base/api/billing/pix?action=create")
            .addHeader("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(jsonType))
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (!resp.isSuccessful || json == null) {
                    error(json?.optString("error").orEmpty().ifBlank { "Erro HTTP ${resp.code} ao gerar Pix." })
                }
                PixChargeResult(
                    paymentId = json.optString("paymentId"),
                    planTier = planTier,
                    amountBrl = json.optDouble("amountBrl", planTier.defaultPriceBrl),
                    validityLabel = json.optString("validityLabel", planTier.validityBadge),
                    qrCode = json.optString("qrCode"),
                    ticketUrl = json.optString("ticketUrl"),
                    provider = json.optString("provider", "mercadopago"),
                    status = json.optString("status", "pending"),
                    message = json.optString("message"),
                )
            }
        }.getOrElse { err ->
            // Fallback offline caso o servidor esteja inacessivel mas haja chave Pix no config/app
            if (config.pixKey.isNotBlank()) {
                val amount = when (planTier) {
                    PlanTier.PASS_24H -> config.pass24hPriceBrl
                    PlanTier.INDIVIDUAL -> config.annualPriceBrl
                    PlanTier.FAMILY -> config.familyPriceBrl
                }
                val code = PixBrCodeGenerator.generate(
                    pixKey = config.pixKey,
                    merchantName = config.pixMerchantName,
                    merchantCity = config.pixMerchantCity,
                    amountBrl = amount,
                    txId = "CMC${System.currentTimeMillis() % 1_000_000}",
                    description = "CadeMeuCelular ${planTier.shortTitle}",
                )
                PixChargeResult(
                    paymentId = "local_${System.currentTimeMillis()}",
                    planTier = planTier,
                    amountBrl = amount,
                    validityLabel = planTier.validityBadge,
                    qrCode = code,
                    provider = "direct_pix",
                    status = "pending",
                    message = "Pix Copia e Cola gerado localmente. Apos pagar, envie o comprovante no Suporte GOS.",
                )
            } else {
                throw err
            }
        }
    }

    /** Consulta no backend se o Pix foi aprovado (ativa a licenca na hora se pago via Mercado Pago). */
    suspend fun checkPixChargeStatus(
        webPanelUrl: String,
        paymentId: String,
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
            ?: error("Sessao expirada.")
        val base = webPanelUrl.trim().trimEnd('/').ifBlank { "https://cademeucelular.vercel.app" }
        val encodedId = android.net.Uri.encode(paymentId.trim())
        val req = Request.Builder()
            .url("$base/api/billing/pix?action=status&paymentId=$encodedId")
            .addHeader("Authorization", "Bearer $idToken")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (!resp.isSuccessful || json == null) {
                error(json?.optString("error").orEmpty().ifBlank { "Falha ao consultar pagamento." })
            }
            val paid = json.optBoolean("paid", false)
            val status = json.optString("status", "pending")
            paid to status
        }
    }

    /**
     * Dispara o e-mail automatico "Kit de Resgate" (link do painel web + instrucoes +
     * atalho de recuperacao de senha, sem jamais trafegar ou expor a senha em texto puro).
     */
    suspend fun sendWelcomeRescueEmail(
        webPanelUrl: String,
        displayName: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val idToken = auth.currentUser?.getIdToken(false)?.await()?.token ?: return@withContext false
        val base = webPanelUrl.trim().trimEnd('/').ifBlank { "https://cademeucelular.vercel.app" }
        val payload = JSONObject()
            .put("displayName", displayName.trim().take(80))
            .toString()
        val req = Request.Builder()
            .url("$base/api/welcome-email")
            .addHeader("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(jsonType))
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
                json?.optBoolean("sent", false) ?: false
            }
        }.getOrDefault(false)
    }

    /**
     * Envia para o e-mail verificado do proprio usuario uma copia atualizada das frases reais
     * de gatilho (ex.: CadeMeuCelular_bip_<PIN>) sempre que o usuario salvar/alterar os gatilhos.
     */
    suspend fun sendDirectTriggersEmail(
        webPanelUrl: String,
        displayName: String,
        pin: String,
        smsEnabled: Boolean,
        whatsappEnabled: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val idToken = auth.currentUser?.getIdToken(false)?.await()?.token ?: return@withContext false
        val base = webPanelUrl.trim().trimEnd('/').ifBlank { "https://cademeucelular.vercel.app" }
        val payload = JSONObject()
            .put("type", "trigger_commands")
            .put("displayName", displayName.trim().take(80))
            .put("pin", pin.trim())
            .put("smsEnabled", smsEnabled)
            .put("whatsappEnabled", whatsappEnabled)
            .toString()
        val req = Request.Builder()
            .url("$base/api/welcome-email")
            .addHeader("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(jsonType))
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
                json?.optBoolean("sent", false) ?: false
            }
        }.getOrDefault(false)
    }

    /** Cria nova conta com e-mail/senha validos e provisiona 7 dias de teste gratis no Firestore. */
    suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
        trustedName: String = "",
        trustedPhone: String = "",
        trialDays: Int = 7,
    ): UserProfile {
        val cleanEmail = email.trim().lowercase()
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore('@') }.take(80)
        val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
        val user = result.user ?: error("Falha ao criar usuario no Firebase Auth.")
        val now = Timestamp.now()
        val clampedTrialDays = trialDays.coerceIn(1, 7)
        val trialEnds = Timestamp(Date(now.toDate().time + TimeUnit.DAYS.toMillis(clampedTrialDays.toLong())))

        val userDoc = mapOf(
            "uid" to user.uid,
            "email" to cleanEmail,
            "displayName" to cleanName,
            "trustedContactName" to trustedName.trim().take(80),
            "trustedContactPhone" to trustedPhone.trim().take(30),
            "subscriptionStatus" to "trial",
            "planType" to "trial",
            "trialEndsAt" to trialEnds,
            "paidUntil" to null,
            "createdAt" to now,
            "updatedAt" to now,
        )
        db.collection("users").document(user.uid).set(userDoc).await()
        return UserProfile(
            uid = user.uid,
            email = cleanEmail,
            displayName = cleanName,
            trustedContactName = trustedName.trim().take(80),
            trustedContactPhone = trustedPhone.trim().take(30),
            subscriptionStatus = "trial",
            planType = "trial",
            trialEndsAtMs = trialEnds.toDate().time,
            paidUntilMs = 0L,
            createdAtMs = now.toDate().time,
        )
    }

    /** Realiza login com e-mail e senha e carrega (ou cria, se ausente) o documento de perfil. */
    suspend fun signIn(email: String, password: String): UserProfile {
        val cleanEmail = email.trim().lowercase()
        val result = auth.signInWithEmailAndPassword(cleanEmail, password).await()
        val user = result.user ?: error("Falha ao autenticar no Firebase Auth.")
        return loadOrBootstrapUserProfile(user.uid, user.email ?: cleanEmail)
    }

    suspend fun sendPasswordReset(email: String) {
        auth.setLanguageCode("pt-BR")
        auth.sendPasswordResetEmail(email.trim().lowercase()).await()
    }

    fun signOut() {
        auth.signOut()
    }

    suspend fun loadOrBootstrapUserProfile(uid: String, emailFallback: String): UserProfile {
        val docRef = db.collection("users").document(uid)
        val snap = docRef.get().await()
        if (snap.exists()) {
            return snap.toUserProfile()
        }
        val now = Timestamp.now()
        val trialEnds = Timestamp(Date(now.toDate().time + TimeUnit.DAYS.toMillis(7L)))
        val cleanEmail = emailFallback.trim().lowercase()
        val cleanName = cleanEmail.substringBefore('@').ifBlank { "Usuario" }.take(80)
        val userDoc = mapOf(
            "uid" to uid,
            "email" to cleanEmail,
            "displayName" to cleanName,
            "trustedContactName" to "",
            "trustedContactPhone" to "",
            "subscriptionStatus" to "trial",
            "planType" to "trial",
            "trialEndsAt" to trialEnds,
            "paidUntil" to null,
            "createdAt" to now,
            "updatedAt" to now,
        )
        docRef.set(userDoc).await()
        return docRef.get().await().toUserProfile()
    }

    /** Atualiza dados editaveis pelo dono (nome e contato de confianca "Anjo"), preservando assinatura e WhatsApp. */
    suspend fun updateTrustedContact(
        uid: String,
        displayName: String,
        trustedName: String,
        trustedPhone: String,
    ) {
        val ref = db.collection("users").document(uid)
        val prev = ref.get().await()
        if (!prev.exists()) return
        val existingPhones = prev.extractWhatsAppPhones()
        val existingPinHash = prev.getString("whatsappPinHash").orEmpty()
        val existingWaEnabled = (prev.getBoolean("whatsappEnabled") ?: false) &&
            existingPhones.isNotEmpty() && existingPinHash.length == 64
        val fullDoc = mapOf(
            "uid" to (prev.getString("uid") ?: uid),
            "email" to (prev.getString("email") ?: currentEmail),
            "displayName" to displayName.trim().ifBlank { prev.getString("displayName") ?: "Usuario" }.take(80),
            "trustedContactName" to trustedName.trim().take(80),
            "trustedContactPhone" to trustedPhone.trim().take(30),
            "whatsappEnabled" to existingWaEnabled,
            "whatsappPhones" to existingPhones,
            "whatsappPinHash" to existingPinHash,
            "subscriptionStatus" to (prev.getString("subscriptionStatus") ?: "trial"),
            "planType" to (prev.getString("planType") ?: "trial"),
            "trialEndsAt" to (prev.getTimestamp("trialEndsAt") ?: Timestamp.now()),
            "paidUntil" to prev.getTimestamp("paidUntil"),
            "createdAt" to (prev.getTimestamp("createdAt") ?: Timestamp.now()),
            "updatedAt" to Timestamp.now(),
        )
        ref.set(fullDoc).await()
    }

    /** Atualiza numeros autorizados e PIN (armazenado como hash SHA-256) para comandos via WhatsApp Cloud API. */
    suspend fun updateWhatsAppSettings(
        uid: String,
        enabled: Boolean,
        rawPhones: List<String>,
        newPin: String,
    ) {
        val ref = db.collection("users").document(uid)
        val prev = ref.get().await()
        if (!prev.exists()) error("Perfil de usuario nao encontrado.")

        val cleanPhones = rawPhones
            .map { WhatsAppConfigHelper.normalizePhone(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)

        val trimmedPin = newPin.trim()
        val pinHash = if (trimmedPin.isNotEmpty()) {
            require(WhatsAppConfigHelper.isValidPin(trimmedPin)) {
                "O PIN deve ter entre 4 e 8 digitos numericos."
            }
            WhatsAppConfigHelper.hashPin(uid, trimmedPin)
        } else {
            prev.getString("whatsappPinHash").orEmpty()
        }

        if (enabled) {
            require(cleanPhones.isNotEmpty()) {
                "Informe pelo menos um numero de WhatsApp valido com DDD."
            }
            require(pinHash.length == 64) {
                "Defina um PIN numerico (4 a 8 digitos) para ativar os comandos por WhatsApp."
            }
        }

        val fullDoc = mapOf(
            "uid" to (prev.getString("uid") ?: uid),
            "email" to (prev.getString("email") ?: currentEmail),
            "displayName" to (prev.getString("displayName") ?: "Usuario").take(80),
            "trustedContactName" to (prev.getString("trustedContactName") ?: "").take(80),
            "trustedContactPhone" to (prev.getString("trustedContactPhone") ?: "").take(30),
            "whatsappEnabled" to enabled,
            "whatsappPhones" to cleanPhones,
            "whatsappPinHash" to pinHash,
            "subscriptionStatus" to (prev.getString("subscriptionStatus") ?: "trial"),
            "planType" to (prev.getString("planType") ?: "trial"),
            "trialEndsAt" to (prev.getTimestamp("trialEndsAt") ?: Timestamp.now()),
            "paidUntil" to prev.getTimestamp("paidUntil"),
            "createdAt" to (prev.getTimestamp("createdAt") ?: Timestamp.now()),
            "updatedAt" to Timestamp.now(),
        )
        ref.set(fullDoc).await()
    }

    /** Sincroniza (cria ou atualiza) o documento completo do smartphone respeitando o schema estrito de seguranca. */
    suspend fun syncDeviceRecord(
        uid: String,
        snapshot: DeviceSnapshot,
        deviceAdminEnabled: Boolean,
        imeiManualOverride: String? = null,
        invoiceNoteOverride: String? = null,
        aliasOverride: String? = null,
        fcmTokenOverride: String? = null,
        isLostModeOverride: Boolean? = null,
        isAlarmActiveOverride: Boolean? = null,
        lostMessageOverride: String? = null,
        lostCallbackPhoneOverride: String? = null,
        lastLatOverride: Double? = null,
        lastLngOverride: Double? = null,
        lastAccuracyOverride: Double? = null,
        lastAddressOverride: String? = null,
        lastLocationAtOverride: Timestamp? = null,
    ): DeviceRecord {
        val ref = db.collection("users").document(uid).collection("devices").document(snapshot.deviceId)
        val existing = runCatching { ref.get().await() }.getOrNull()
        val now = Timestamp.now()

        val fcmToken = fcmTokenOverride
            ?: runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
            ?: existing?.getString("fcmToken").orEmpty()

        val createdAt = existing?.getTimestamp("createdAt") ?: now
        val alias = (aliasOverride ?: existing?.getString("alias").orEmpty().ifBlank { snapshot.alias }).take(60)
        val imeiManual = (imeiManualOverride ?: existing?.getString("imeiManual").orEmpty()).take(40)
        val invoiceNote = (invoiceNoteOverride ?: existing?.getString("invoiceNote").orEmpty()).take(200)
        val isLostMode = isLostModeOverride ?: (existing?.getBoolean("isLostMode") ?: false)
        val isAlarmActive = isAlarmActiveOverride ?: (existing?.getBoolean("isAlarmActive") ?: false)
        val lostMessage = (lostMessageOverride ?: existing?.getString("lostMessage").orEmpty()).take(300)
        val lostCallbackPhone = (lostCallbackPhoneOverride ?: existing?.getString("lostCallbackPhone").orEmpty()).take(30)
        val lastLat = (lastLatOverride ?: (existing?.getDouble("lastLat") ?: 0.0)).coerceIn(-90.0, 90.0)
        val lastLng = (lastLngOverride ?: (existing?.getDouble("lastLng") ?: 0.0)).coerceIn(-180.0, 180.0)
        val lastAccuracy = (lastAccuracyOverride ?: (existing?.getDouble("lastAccuracy") ?: 0.0)).coerceIn(0.0, 100000.0)
        val lastAddress = (lastAddressOverride ?: existing?.getString("lastAddress").orEmpty()).take(200)
        val lastLocationAt = lastLocationAtOverride ?: existing?.getTimestamp("lastLocationAt")

        val payload = mapOf(
            "deviceId" to snapshot.deviceId,
            "uid" to uid,
            "alias" to alias,
            "manufacturer" to snapshot.manufacturer,
            "model" to snapshot.model,
            "androidVersion" to snapshot.androidVersion,
            "sdkInt" to snapshot.sdkInt,
            "appVersion" to snapshot.appVersion,
            "carrierName" to snapshot.carrierName,
            "simHash" to snapshot.simHash,
            "imeiManual" to imeiManual,
            "invoiceNote" to invoiceNote,
            "fcmToken" to fcmToken.take(300),
            "batteryLevel" to snapshot.batteryLevel,
            "isCharging" to snapshot.isCharging,
            "isLostMode" to isLostMode,
            "isAlarmActive" to isAlarmActive,
            "lostMessage" to lostMessage,
            "lostCallbackPhone" to lostCallbackPhone,
            "lastLat" to lastLat,
            "lastLng" to lastLng,
            "lastAccuracy" to lastAccuracy,
            "lastAddress" to lastAddress,
            "lastLocationAt" to lastLocationAt,
            "lastSeenAt" to now,
            "deviceAdminEnabled" to deviceAdminEnabled,
            "createdAt" to createdAt,
            "updatedAt" to now,
        )
        ref.set(payload).await()
        return DeviceRecord(
            deviceId = snapshot.deviceId,
            uid = uid,
            alias = alias,
            manufacturer = snapshot.manufacturer,
            model = snapshot.model,
            androidVersion = snapshot.androidVersion,
            sdkInt = snapshot.sdkInt,
            appVersion = snapshot.appVersion,
            carrierName = snapshot.carrierName,
            simHash = snapshot.simHash,
            imeiManual = imeiManual,
            invoiceNote = invoiceNote,
            fcmToken = fcmToken.take(300),
            batteryLevel = snapshot.batteryLevel,
            isCharging = snapshot.isCharging,
            isLostMode = isLostMode,
            isAlarmActive = isAlarmActive,
            lostMessage = lostMessage,
            lostCallbackPhone = lostCallbackPhone,
            lastLat = lastLat,
            lastLng = lastLng,
            lastAccuracy = lastAccuracy,
            lastAddress = lastAddress,
            lastLocationAtMs = lastLocationAt?.toDate()?.time ?: 0L,
            lastSeenAtMs = now.toDate().time,
            deviceAdminEnabled = deviceAdminEnabled,
            createdAtMs = createdAt.toDate().time,
        )
    }

    /** Registra um ponto na trilha de localizacao do aparelho (`locations`). */
    suspend fun appendLocationPoint(
        uid: String,
        deviceId: String,
        lat: Double,
        lng: Double,
        accuracy: Double,
        speed: Double,
        batteryLevel: Int,
        source: String,
    ) {
        val allowedSource = if (source in setOf("lost_mode", "manual", "low_battery", "sim_change", "startup")) {
            source
        } else {
            "manual"
        }
        val data = mapOf(
            "uid" to uid,
            "lat" to lat.coerceIn(-90.0, 90.0),
            "lng" to lng.coerceIn(-180.0, 180.0),
            "accuracy" to accuracy.coerceIn(0.0, 100000.0),
            "speed" to speed.coerceIn(0.0, 500.0),
            "batteryLevel" to batteryLevel.coerceIn(-1, 100),
            "source" to allowedSource,
            "recordedAt" to Timestamp.now(),
        )
        db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .collection("locations")
            .add(data)
            .await()
    }

    /** Grava um evento de auditoria/seguranca imutavel em `alerts`. */
    suspend fun recordSecurityAlert(
        uid: String,
        deviceId: String,
        type: String,
        title: String,
        detail: String,
        lat: Double = 0.0,
        lng: Double = 0.0,
        batteryLevel: Int = -1,
    ) {
        val data = mapOf(
            "uid" to uid,
            "type" to type,
            "title" to title.trim().ifBlank { type }.take(100),
            "detail" to detail.trim().take(300),
            "lat" to lat.coerceIn(-90.0, 90.0),
            "lng" to lng.coerceIn(-180.0, 180.0),
            "batteryLevel" to batteryLevel.coerceIn(-1, 100),
            "createdAt" to Timestamp.now(),
        )
        db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .collection("alerts")
            .add(data)
            .await()
    }

    /** Atualiza o status de um comando remoto (`PENDING` -> `ACK`/`DONE`/`FAILED`). */
    suspend fun updateCommandStatus(
        uid: String,
        deviceId: String,
        commandId: String,
        newStatus: String,
        resultNote: String = "",
    ) {
        val ref = db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .collection("commands").document(commandId)
        val prev = ref.get().await()
        if (!prev.exists()) return
        val full = mapOf(
            "uid" to (prev.getString("uid") ?: uid),
            "type" to (prev.getString("type") ?: "LOCATE_NOW"),
            "payloadMessage" to (prev.getString("payloadMessage") ?: ""),
            "payloadPhone" to (prev.getString("payloadPhone") ?: ""),
            "status" to newStatus,
            "resultNote" to resultNote.take(200),
            "createdAt" to (prev.getTimestamp("createdAt") ?: Timestamp.now()),
            "executedAt" to if (newStatus == "DONE" || newStatus == "FAILED") Timestamp.now() else prev.getTimestamp("executedAt"),
        )
        ref.set(full).await()
    }

    /** Envia o token de assinatura Google Play ao backend Vercel para validacao e liberacao de 1 ano no Firestore. */
    suspend fun verifyPlaySubscriptionOnServer(
        webPanelUrl: String,
        productId: String,
        orderId: String,
        purchaseToken: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val idToken = auth.currentUser?.getIdToken(true)?.await()?.token
            ?: error("Usuario nao autenticado para validar assinatura.")
        val base = webPanelUrl.trim().trimEnd('/')
        val body = JSONObject()
            .put("productId", productId)
            .put("orderId", orderId)
            .put("purchaseToken", purchaseToken)
            .toString()
            .toRequestBody(jsonType)
        val req = Request.Builder()
            .url("$base/api/billing/verify")
            .header("Authorization", "Bearer $idToken")
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val raw = res.body.string()
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull().orEmpty()
                error(msg.ifBlank { "Erro HTTP ${res.code} ao validar assinatura no servidor." })
            }
            true
        }
    }

    /** Observa o perfil do usuario em tempo real (reflete renovacoes imediatamente). */
    fun observeUserProfile(uid: String, onUpdate: (UserProfile) -> Unit): ListenerRegistration {
        return db.collection("users").document(uid).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                onUpdate(snap.toUserProfile())
            }
        }
    }

    /** Observa o dispositivo atual em tempo real. */
    fun observeDevice(uid: String, deviceId: String, onUpdate: (DeviceRecord) -> Unit): ListenerRegistration {
        return db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .addSnapshotListener { snap, _ ->
                if (snap != null && snap.exists()) {
                    onUpdate(snap.toDeviceRecord())
                }
            }
    }

    /** Observa os 10 alertas de seguranca mais recentes do aparelho. */
    fun observeRecentAlerts(uid: String, deviceId: String, onUpdate: (List<SecurityAlert>) -> Unit): ListenerRegistration {
        return db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .collection("alerts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(10)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val items = snap.documents.map { doc ->
                    SecurityAlert(
                        id = doc.id,
                        type = doc.getString("type").orEmpty(),
                        title = doc.getString("title").orEmpty(),
                        detail = doc.getString("detail").orEmpty(),
                        lat = doc.getDouble("lat") ?: 0.0,
                        lng = doc.getDouble("lng") ?: 0.0,
                        batteryLevel = (doc.getLong("batteryLevel") ?: -1L).toInt(),
                        createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                    )
                }
                onUpdate(items)
            }
    }

    /** Escuta comandos `PENDING` em tempo real enviados pela pagina Web PWA. */
    fun observePendingCommands(
        uid: String,
        deviceId: String,
        onCommands: (List<RemoteCommand>) -> Unit,
    ): ListenerRegistration {
        return db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .collection("commands")
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    val cmdType = RemoteCommandType.fromWire(doc.getString("type")) ?: return@mapNotNull null
                    RemoteCommand(
                        id = doc.id,
                        uid = doc.getString("uid").orEmpty(),
                        type = cmdType,
                        payloadMessage = doc.getString("payloadMessage").orEmpty(),
                        payloadPhone = doc.getString("payloadPhone").orEmpty(),
                        status = doc.getString("status").orEmpty(),
                        resultNote = doc.getString("resultNote").orEmpty(),
                        createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                    )
                }.sortedBy { it.createdAtMs }
                if (list.isNotEmpty()) onCommands(list)
            }
    }

    private fun DocumentSnapshot.extractWhatsAppPhones(): List<String> {
        val rawList = get("whatsappPhones") as? List<*> ?: return emptyList()
        return rawList.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }.take(3)
    }

    private fun DocumentSnapshot.toUserProfile(): UserProfile = UserProfile(
        uid = getString("uid").orEmpty().ifBlank { id },
        email = getString("email").orEmpty(),
        displayName = getString("displayName").orEmpty(),
        trustedContactName = getString("trustedContactName").orEmpty(),
        trustedContactPhone = getString("trustedContactPhone").orEmpty(),
        whatsappEnabled = getBoolean("whatsappEnabled") ?: false,
        whatsappPhones = extractWhatsAppPhones(),
        whatsappPinConfigured = getString("whatsappPinHash").orEmpty().length == 64,
        subscriptionStatus = getString("subscriptionStatus").orEmpty().ifBlank { "trial" },
        planType = getString("planType").orEmpty().ifBlank { "trial" },
        trialEndsAtMs = getTimestamp("trialEndsAt")?.toDate()?.time ?: 0L,
        paidUntilMs = getTimestamp("paidUntil")?.toDate()?.time ?: 0L,
        createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
    )

    private fun DocumentSnapshot.toDeviceRecord(): DeviceRecord = DeviceRecord(
        deviceId = getString("deviceId").orEmpty().ifBlank { id },
        uid = getString("uid").orEmpty(),
        alias = getString("alias").orEmpty(),
        manufacturer = getString("manufacturer").orEmpty(),
        model = getString("model").orEmpty(),
        androidVersion = getString("androidVersion").orEmpty(),
        sdkInt = (getLong("sdkInt") ?: 26L).toInt(),
        appVersion = getString("appVersion").orEmpty(),
        carrierName = getString("carrierName").orEmpty(),
        simHash = getString("simHash").orEmpty(),
        imeiManual = getString("imeiManual").orEmpty(),
        invoiceNote = getString("invoiceNote").orEmpty(),
        fcmToken = getString("fcmToken").orEmpty(),
        batteryLevel = (getLong("batteryLevel") ?: -1L).toInt(),
        isCharging = getBoolean("isCharging") ?: false,
        isLostMode = getBoolean("isLostMode") ?: false,
        isAlarmActive = getBoolean("isAlarmActive") ?: false,
        lostMessage = getString("lostMessage").orEmpty(),
        lostCallbackPhone = getString("lostCallbackPhone").orEmpty(),
        lastLat = getDouble("lastLat") ?: 0.0,
        lastLng = getDouble("lastLng") ?: 0.0,
        lastAccuracy = getDouble("lastAccuracy") ?: 0.0,
        lastAddress = getString("lastAddress").orEmpty(),
        lastLocationAtMs = getTimestamp("lastLocationAt")?.toDate()?.time ?: 0L,
        lastSeenAtMs = getTimestamp("lastSeenAt")?.toDate()?.time ?: 0L,
        deviceAdminEnabled = getBoolean("deviceAdminEnabled") ?: false,
        createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
    )
}
