package com.gos.cademeucelular

import com.gos.cademeucelular.data.DeviceInfoCollector
import com.gos.cademeucelular.data.RemoteCommandType
import com.gos.cademeucelular.data.SubscriptionAccessState
import com.gos.cademeucelular.data.UserProfile
import com.gos.cademeucelular.data.WhatsAppConfigHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class CadeDomainTest {

    @Test
    fun evaluate_activeTrial_grantsProtectionAndCountsDays() {
        val now = 1_750_000_000_000L
        val profile = UserProfile(
            uid = "u1",
            email = "teste@exemplo.com",
            subscriptionStatus = "trial",
            planType = "trial",
            trialEndsAtMs = now + TimeUnit.DAYS.toMillis(5) + 1_000L,
            paidUntilMs = 0L,
        )
        val state = SubscriptionAccessState.evaluate(profile, nowMs = now)
        assertTrue(state.hasActiveProtection)
        assertTrue(state.hasFinderAccess)
        assertFalse(state.hasPremiumToolsAccess)
        assertTrue(state.isTrial)
        assertFalse(state.isPaidActive)
        assertFalse(state.isExpired)
        assertEquals(6, state.daysRemaining)
        assertTrue(state.formatValidityHeadline().contains("Encontrar Celular"))
    }

    @Test
    fun evaluate_activePaidSubscription_overridesExpiredTrial() {
        val now = 1_750_000_000_000L
        val profile = UserProfile(
            uid = "u1",
            email = "teste@exemplo.com",
            subscriptionStatus = "active",
            planType = "annual",
            trialEndsAtMs = now - TimeUnit.DAYS.toMillis(10),
            paidUntilMs = now + TimeUnit.DAYS.toMillis(365),
        )
        val state = SubscriptionAccessState.evaluate(profile, nowMs = now)
        assertTrue(state.hasActiveProtection)
        assertTrue(state.hasFinderAccess)
        assertTrue(state.hasPremiumToolsAccess)
        assertFalse(state.isTrial)
        assertTrue(state.isPaidActive)
        assertFalse(state.isExpired)
        assertEquals(365, state.daysRemaining)
    }

    @Test
    fun evaluate_expiredLicense_blocksProtection() {
        val now = 1_750_000_000_000L
        val profile = UserProfile(
            uid = "u1",
            email = "teste@exemplo.com",
            subscriptionStatus = "active",
            planType = "annual",
            trialEndsAtMs = now - TimeUnit.DAYS.toMillis(400),
            paidUntilMs = now - 1_000L,
        )
        val state = SubscriptionAccessState.evaluate(profile, nowMs = now)
        assertFalse(state.hasActiveProtection)
        assertFalse(state.hasFinderAccess)
        assertFalse(state.hasPremiumToolsAccess)
        assertFalse(state.isTrial)
        assertFalse(state.isPaidActive)
        assertTrue(state.isExpired)
        assertEquals(0, state.daysRemaining)
    }

    @Test
    fun remoteCommandType_parsesWireNamesCaseInsensitive() {
        assertEquals(RemoteCommandType.RING_ALARM, RemoteCommandType.fromWire("ring_alarm"))
        assertEquals(RemoteCommandType.START_LOST_MODE, RemoteCommandType.fromWire("START_LOST_MODE"))
        assertEquals(RemoteCommandType.LOCK_NOW, RemoteCommandType.fromWire("LOCK_NOW"))
        assertNull(RemoteCommandType.fromWire("UNKNOWN_CMD"))
        assertNull(RemoteCommandType.fromWire(null))
    }

    @Test
    fun sha256Short_isDeterministicAnd24HexChars() {
        val h1 = DeviceInfoCollector.sha256Short("aid:abc123")
        val h2 = DeviceInfoCollector.sha256Short("aid:abc123")
        assertEquals(h1, h2)
        assertEquals(24, h1.length)
        assertTrue(h1.matches(Regex("^[0-9a-f]{24}$")))
    }

    @Test
    fun whatsAppHelper_normalizesPhonesAndHashesPinConsistently() {
        assertEquals("5511999998888", WhatsAppConfigHelper.normalizePhone("(11) 99999-8888"))
        assertEquals("5511999998888", WhatsAppConfigHelper.normalizePhone("+55 11 99999-8888"))
        assertEquals("", WhatsAppConfigHelper.normalizePhone("12345"))

        assertTrue(WhatsAppConfigHelper.isValidPin("4829"))
        assertTrue(WhatsAppConfigHelper.isValidPin("12345678"))
        assertFalse(WhatsAppConfigHelper.isValidPin("123"))
        assertFalse(WhatsAppConfigHelper.isValidPin("12a4"))

        val h1 = WhatsAppConfigHelper.hashPin("uid_abc", "4829")
        val h2 = WhatsAppConfigHelper.hashPin("uid_abc", "4829")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertTrue(h1.matches(Regex("^[0-9a-f]{64}$")))
        assertEquals("https://wa.me/5511999998888?text=ajuda", WhatsAppConfigHelper.buildBotChatUrl("(11) 99999-8888"))
        assertNull(WhatsAppConfigHelper.buildBotChatUrl(""))
    }

    @Test
    fun localTriggerParser_parsesSmsAndWhatsAppCommandsAndRejectsNormalChat() {
        val bip = com.gos.cademeucelular.data.LocalTriggerParser.parse("CadeMeuCelular_bip_4829")
        assertEquals(RemoteCommandType.RING_ALARM, bip?.type)
        assertEquals("4829", bip?.pin)
        assertFalse(bip?.includeLocationReply ?: true)

        val gps = com.gos.cademeucelular.data.LocalTriggerParser.parse("CMC_gps_123456")
        assertEquals(RemoteCommandType.LOCATE_NOW, gps?.type)
        assertEquals("123456", gps?.pin)
        assertTrue(gps?.includeLocationReply ?: false)

        val msg = com.gos.cademeucelular.data.LocalTriggerParser.parse("CadeMeuCelular_msg_4829 Ligue para 11999998888!")
        assertEquals(RemoteCommandType.SHOW_MESSAGE, msg?.type)
        assertEquals("4829", msg?.pin)
        assertEquals("Ligue para 11999998888!", msg?.payloadMessage)

        // Notificacao agrupada do WhatsApp com varias linhas
        val grouped = com.gos.cademeucelular.data.LocalTriggerParser.parse(
            "Oi, tudo bem?\nJoao: CadeMeuCelular perdido 4829 Devolva por favor",
        )
        assertEquals(RemoteCommandType.START_LOST_MODE, grouped?.type)
        assertEquals("4829", grouped?.pin)
        assertEquals("Devolva por favor", grouped?.payloadMessage)

        // WhatsApp com marcadores Unicode invisiveis (LTR/RTL/NBSP), negrito ou dois-pontos colados
        val waUnicode = com.gos.cademeucelular.data.LocalTriggerParser.parse(
            "\u200E+55 35 99828-1406:\u00A0\u200ECadeMeuCelular_bip_2203\u200E",
        )
        assertEquals(RemoteCommandType.RING_ALARM, waUnicode?.type)
        assertEquals("2203", waUnicode?.pin)

        val waBold = com.gos.cademeucelular.data.LocalTriggerParser.parse("*CadeMeuCelular_bip_2203*")
        assertEquals(RemoteCommandType.RING_ALARM, waBold?.type)
        assertEquals("2203", waBold?.pin)

        // Conversas normais sem prefixo ou comandos invalidos devem ser ignorados
        assertNull(com.gos.cademeucelular.data.LocalTriggerParser.parse("Oi, cade meu celular?"))
        assertNull(com.gos.cademeucelular.data.LocalTriggerParser.parse("bip 4829"))
        assertNull(com.gos.cademeucelular.data.LocalTriggerParser.parse("CadeMeuCelular_bip_12"))
        assertNull(com.gos.cademeucelular.data.LocalTriggerParser.parse("CadeMeuCelular_msg_4829"))
    }

    @Test
    fun localTriggerParser_hashesAndVerifiesPinInConstantTime() {
        val salt = "abc123def456"
        val hash = com.gos.cademeucelular.data.LocalTriggerParser.hashPin(salt, "4829")
        assertEquals(64, hash.length)
        assertTrue(com.gos.cademeucelular.data.LocalTriggerParser.verifyPin(salt, "4829", hash))
        assertTrue(com.gos.cademeucelular.data.LocalTriggerParser.verifyPin(salt, "4829", hash.uppercase()))
        assertFalse(com.gos.cademeucelular.data.LocalTriggerParser.verifyPin(salt, "9999", hash))
        assertFalse(com.gos.cademeucelular.data.LocalTriggerParser.verifyPin("other_salt", "4829", hash))
    }

    @Test
    fun clapPatternDetector_triggersOnTwoClapsAndRejectsSustainedNoise() {
        val detector = com.gos.cademeucelular.data.ClapPatternDetector(requiredClaps = 2, sensitivityLevel = 1)
        // Ruido ambiente baixo
        assertFalse(detector.feedWindow(maxAbs = 700.0, rms = 400.0, nowMs = 100L))
        // Palma 1 (pico curto com crest factor alto)
        assertFalse(detector.feedWindow(maxAbs = 18000.0, rms = 5000.0, nowMs = 200L))
        assertFalse(detector.feedWindow(maxAbs = 800.0, rms = 400.0, nowMs = 260L))
        // Silencio curto (340ms entre palmas)
        assertFalse(detector.feedWindow(maxAbs = 750.0, rms = 380.0, nowMs = 400L))
        // Palma 2
        assertFalse(detector.feedWindow(maxAbs = 19500.0, rms = 5200.0, nowMs = 550L))
        assertTrue(detector.feedWindow(maxAbs = 700.0, rms = 350.0, nowMs = 610L))

        // Barulho continuo alto (>260ms) nao deve disparar
        detector.reset()
        assertFalse(detector.feedWindow(maxAbs = 20000.0, rms = 6000.0, nowMs = 1000L))
        assertFalse(detector.feedWindow(maxAbs = 20000.0, rms = 6000.0, nowMs = 1150L))
        assertFalse(detector.feedWindow(maxAbs = 20000.0, rms = 6000.0, nowMs = 1350L))
        assertFalse(detector.feedWindow(maxAbs = 700.0, rms = 400.0, nowMs = 1410L))
    }

    @Test
    fun evaluate_pass24hAndFamilyPlans_reportExplicitValidityAndHours() {
        val now = 1_750_000_000_000L
        val passProfile = UserProfile(
            uid = "u24",
            subscriptionStatus = "active",
            planType = "pass_24h",
            paidUntilMs = now + TimeUnit.HOURS.toMillis(18) + TimeUnit.MINUTES.toMillis(30),
        )
        val passState = SubscriptionAccessState.evaluate(passProfile, nowMs = now)
        assertTrue(passState.hasActiveProtection)
        assertTrue(passState.hasFinderAccess)
        assertTrue(passState.hasPremiumToolsAccess)
        assertTrue(passState.isPass24h)
        assertFalse(passState.isFamily)
        assertEquals(18L, passState.hoursRemaining)
        assertTrue(passState.planDisplayName.contains("24h"))

        val famProfile = UserProfile(
            uid = "ufam",
            subscriptionStatus = "active",
            planType = "family",
            paidUntilMs = now + TimeUnit.DAYS.toMillis(365),
        )
        val famState = SubscriptionAccessState.evaluate(famProfile, nowMs = now)
        assertTrue(famState.hasFinderAccess)
        assertTrue(famState.hasPremiumToolsAccess)
        assertTrue(famState.isFamily)
        assertFalse(famState.isPass24h)
        assertTrue(famState.planDisplayName.contains("3 contas"))
    }

    @Test
    fun pixBrCodeGenerator_buildsValidEmvPayloadWithCrc16() {
        val code = com.gos.cademeucelular.data.PixBrCodeGenerator.generate(
            pixKey = "eder.godoi@gmail.com",
            merchantName = "GOS Apps",
            merchantCity = "Passos",
            amountBrl = 20.0,
            txId = "CMC24H01",
        )
        assertTrue(code.startsWith("000201"))
        assertTrue(code.contains("br.gov.bcb.pix"))
        assertTrue(code.contains("540520.00"))
        assertTrue(code.contains("6304"))
        val body = code.dropLast(4)
        val crcHex = code.takeLast(4)
        val expected = "%04X".format(com.gos.cademeucelular.data.PixBrCodeGenerator.crc16Ccitt(body.toByteArray()))
        assertEquals(expected, crcHex)
    }

    @Test
    fun deviceHealthAnalyzer_computesAccurateScoreForHealthyAndDegradedPhones() {
        val healthy = com.gos.cademeucelular.data.DeviceHealthAnalyzer.computeScore(
            storageUsedPercent = 45,
            ramUsedPercent = 55,
            batteryTempC = 31.0,
            batteryHealthOk = true,
            securityPatchAgeMonths = 2,
            sdkInt = 35,
        )
        assertTrue(healthy.first >= 90)

        val degraded = com.gos.cademeucelular.data.DeviceHealthAnalyzer.computeScore(
            storageUsedPercent = 95,
            ramUsedPercent = 92,
            batteryTempC = 44.5,
            batteryHealthOk = false,
            securityPatchAgeMonths = 30,
            sdkInt = 28,
        )
        assertTrue(degraded.first <= 25)
    }

    @Test
    fun linkPhishingScanner_flagsScamsAndAllowsOfficialBankDomains() {
        val scam = com.gos.cademeucelular.data.LinkPhishingScanner.analyze(
            "Urgente! Sua encomenda foi taxada, pague o Pix em https://correios-taxa-pix.xyz/pagar",
        )
        assertEquals(com.gos.cademeucelular.data.LinkRiskLevel.DANGER, scam?.riskLevel)

        val apkLink = com.gos.cademeucelular.data.LinkPhishingScanner.analyze("http://192.168.1.10/atualizacao-banco.apk")
        assertEquals(com.gos.cademeucelular.data.LinkRiskLevel.DANGER, apkLink?.riskLevel)

        val safe = com.gos.cademeucelular.data.LinkPhishingScanner.analyze("https://nubank.com.br")
        assertEquals(com.gos.cademeucelular.data.LinkRiskLevel.SAFE, safe?.riskLevel)
    }

    @Test
    fun smsCleanerEngine_classifiesOtpSpamPhishingAndPreservesRecentMessages() {
        val now = 1_750_000_000_000L
        val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)
        val twoHoursAgo = now - TimeUnit.HOURS.toMillis(2)
        val twentyDaysAgo = now - TimeUnit.DAYS.toMillis(20)
        val hundredDaysAgo = now - TimeUnit.DAYS.toMillis(100)

        val oldOtp = com.gos.cademeucelular.data.SmsCleanerEngine.classifySms(
            address = "28041",
            body = "Seu código de verificação é 482910. Não compartilhe.",
            dateMs = twoDaysAgo,
            nowMs = now,
        )
        assertEquals(com.gos.cademeucelular.data.SmsJunkCategory.OTP_OLD, oldOtp.first)

        val recentOtp = com.gos.cademeucelular.data.SmsCleanerEngine.classifySms(
            address = "28041",
            body = "Seu código de verificação é 482910.",
            dateMs = twoHoursAgo,
            nowMs = now,
        )
        assertEquals(com.gos.cademeucelular.data.SmsJunkCategory.OTHER, recentOtp.first)

        val phishing = com.gos.cademeucelular.data.SmsCleanerEngine.classifySms(
            address = "5511999999999",
            body = "Correios: taxa pendente pague em https://correios-taxa-pix.xyz/pagar",
            dateMs = twoHoursAgo,
            nowMs = now,
        )
        assertEquals(com.gos.cademeucelular.data.SmsJunkCategory.PHISHING, phishing.first)

        val promo = com.gos.cademeucelular.data.SmsCleanerEngine.classifySms(
            address = "4004",
            body = "Promoção relâmpago! Aproveite 50% de desconto na recarga hoje.",
            dateMs = twoHoursAgo,
            nowMs = now,
        )
        assertEquals(com.gos.cademeucelular.data.SmsJunkCategory.PROMO_SPAM, promo.first)

        val oldShort = com.gos.cademeucelular.data.SmsCleanerEngine.classifySms(
            address = "30130",
            body = "Sua compra foi confirmada no estabelecimento.",
            dateMs = twentyDaysAgo,
            nowMs = now,
        )
        assertEquals(com.gos.cademeucelular.data.SmsJunkCategory.SHORTCODE_OLD, oldShort.first)

        val ancient = com.gos.cademeucelular.data.SmsCleanerEngine.classifySms(
            address = "+5535998281406",
            body = "Oi, tudo bem? Cheguei em casa.",
            dateMs = hundredDaysAgo,
            nowMs = now,
        )
        assertEquals(com.gos.cademeucelular.data.SmsJunkCategory.OLD_MESSAGES, ancient.first)
    }

    @Test
    fun imeiHelper_validatesLuhnAndExtractsDualSimImeisFromClipboardText() {
        assertTrue(com.gos.cademeucelular.data.ImeiHelper.isValidImeiLuhn("490154203237518"))
        assertFalse(com.gos.cademeucelular.data.ImeiHelper.isValidImeiLuhn("490154203237519"))
        assertFalse(com.gos.cademeucelular.data.ImeiHelper.isValidImeiLuhn("12345"))
        assertFalse(com.gos.cademeucelular.data.ImeiHelper.isValidImeiLuhn("000000000000000"))

        val messyClipboard = """
            IMEI (slot 1): 490154203237518
            IMEI (slot 2): 356938035643809
            S/N: R58N1234567
        """.trimIndent()
        val extracted = com.gos.cademeucelular.data.ImeiHelper.extractAllValidImeis(messyClipboard)
        assertEquals(listOf("490154203237518", "356938035643809"), extracted)

        val fieldCheck = com.gos.cademeucelular.data.ImeiHelper.validateFieldText("490154203237518 / 356938035643809")
        assertTrue(fieldCheck.first)
        assertTrue(fieldCheck.second.contains("2 IMEIs"))
    }

    @Test
    fun storageCleaner_classifiesAppsIntoSafeCautionAndDoNotUninstall() {
        val criticalSystem = com.gos.cademeucelular.data.StorageCleanerEngine.classifyAppForUninstall(
            packageName = "com.google.android.dialer",
            appName = "Telefone",
            isSystemApp = true,
            hasUsageStats = true,
            daysSinceLastUse = 90,
        )
        assertEquals(com.gos.cademeucelular.data.AppUninstallRecommendation.DO_NOT_UNINSTALL, criticalSystem.first)

        val auth2fa = com.gos.cademeucelular.data.StorageCleanerEngine.classifyAppForUninstall(
            packageName = "com.google.android.apps.authenticator2",
            appName = "Google Authenticator",
            isSystemApp = false,
            hasUsageStats = true,
            daysSinceLastUse = 120,
        )
        assertEquals(com.gos.cademeucelular.data.AppUninstallRecommendation.DO_NOT_UNINSTALL, auth2fa.first)

        val bankApp = com.gos.cademeucelular.data.StorageCleanerEngine.classifyAppForUninstall(
            packageName = "com.nu.production",
            appName = "Nubank",
            isSystemApp = false,
            hasUsageStats = true,
            daysSinceLastUse = 45,
        )
        assertEquals(com.gos.cademeucelular.data.AppUninstallRecommendation.CAUTION, bankApp.first)

        val recentUserApp = com.gos.cademeucelular.data.StorageCleanerEngine.classifyAppForUninstall(
            packageName = "com.example.jogolegal",
            appName = "Jogo Legal",
            isSystemApp = false,
            hasUsageStats = true,
            daysSinceLastUse = 3,
        )
        assertEquals(com.gos.cademeucelular.data.AppUninstallRecommendation.CAUTION, recentUserApp.first)

        val unusedGame = com.gos.cademeucelular.data.StorageCleanerEngine.classifyAppForUninstall(
            packageName = "com.example.jogovelho",
            appName = "Jogo Antigo",
            isSystemApp = false,
            hasUsageStats = true,
            daysSinceLastUse = 75,
        )
        assertEquals(com.gos.cademeucelular.data.AppUninstallRecommendation.SAFE, unusedGame.first)
    }

    @Test
    fun storageCleaner_buildsTailoredLauncherRealignmentGuides() {
        val samsung = com.gos.cademeucelular.data.StorageCleanerEngine.buildLauncherGuide(
            launcherPackage = "com.sec.android.app.launcher",
            launcherLabel = "One UI Home",
        )
        assertTrue(samsung.tipTitle.contains("Samsung"))
        assertTrue(samsung.steps.any { it.contains("Limpar páginas") })

        val xiaomi = com.gos.cademeucelular.data.StorageCleanerEngine.buildLauncherGuide(
            launcherPackage = "com.miui.home",
            launcherLabel = "",
        )
        assertTrue(xiaomi.tipTitle.contains("Xiaomi"))
        assertTrue(xiaomi.steps.any { it.contains("Preencher células") })

        val motorola = com.gos.cademeucelular.data.StorageCleanerEngine.buildLauncherGuide(
            launcherPackage = "com.motorola.launcher3",
            launcherLabel = "Moto App Launcher",
        )
        assertTrue(motorola.tipTitle.contains("Motorola"))

        val generic = com.gos.cademeucelular.data.StorageCleanerEngine.buildLauncherGuide(
            launcherPackage = "com.teslacoilsw.launcher",
            launcherLabel = "Nova Launcher",
        )
        assertEquals("Nova Launcher", generic.launcherName)
        assertTrue(generic.steps.isNotEmpty())
    }

    @Test
    fun sosEmergencyEngine_serializesContactsPreservesPrimaryAndFormatsMapsMessage() {
        val contacts = listOf(
            com.gos.cademeucelular.data.SosContact(
                id = "c1",
                name = "Filho | João",
                phone = "(11) 99999-1111",
                isPrimaryCall = false,
            ),
            com.gos.cademeucelular.data.SosContact(
                id = "c2",
                name = "Filha Maria",
                phone = "+55 35 98888-2222",
                isPrimaryCall = true,
            ),
        )
        val serialized = com.gos.cademeucelular.data.SosEmergencyEngine.serializeContacts(contacts)
        val restored = com.gos.cademeucelular.data.SosEmergencyEngine.deserializeContacts(serialized)
        assertEquals(2, restored.size)
        assertEquals("Filho | João", restored[0].name)
        assertEquals("Filha Maria", restored[1].name)
        assertEquals("c2", com.gos.cademeucelular.data.SosEmergencyEngine.primaryCallContact(restored)?.id)

        // Normalizacao de telefone brasileiro para wa.me
        assertEquals("5511999991111", com.gos.cademeucelular.data.SosEmergencyEngine.normalizeWhatsAppDigits("(11) 99999-1111"))
        assertEquals("5535988882222", com.gos.cademeucelular.data.SosEmergencyEngine.normalizeWhatsAppDigits("+55 35 98888-2222"))
        assertEquals("5511988887777", com.gos.cademeucelular.data.SosEmergencyEngine.normalizeWhatsAppDigits("011 98888-7777"))

        // Mensagem com GPS + endereco + bateria
        val msgWithGps = com.gos.cademeucelular.data.SosEmergencyEngine.buildEmergencyMessage(
            baseMessage = com.gos.cademeucelular.data.SosPresetMessage.HEALTH.template,
            senderName = "Dona Rosa",
            lat = -23.55052,
            lng = -46.633308,
            address = "Praça da Sé, São Paulo",
            batteryPercent = 64,
        )
        assertTrue(msgWithGps.contains("Dona Rosa"))
        assertTrue(msgWithGps.contains("https://maps.google.com/?q=-23.550520,-46.633308"))
        assertTrue(msgWithGps.contains("Praça da Sé"))
        assertTrue(msgWithGps.contains("64%"))

        // Mensagem sem GPS nao quebra e orienta ligar
        val msgWithoutGps = com.gos.cademeucelular.data.SosEmergencyEngine.buildEmergencyMessage(
            baseMessage = "",
            lat = 0.0,
            lng = 0.0,
            batteryPercent = -1,
        )
        assertTrue(msgWithoutGps.contains("SOCORRO"))
        assertFalse(msgWithoutGps.contains("https://maps.google.com"))
    }

    @Test
    fun clapGuardPolicy_requiresScreenOff60sStillnessAndVetoesTableImpact() {
        val guard = com.gos.cademeucelular.data.ClapGuardPolicy(
            inactivityDelayMs = 60_000L,
            impactVetoWindowMs = 1_500L,
        )
        // Comeca com tela ligada: nunca arma
        guard.initialize(isScreenInteractive = true, nowMs = 1_000L)
        assertFalse(guard.isArmed(1_000L))
        assertFalse(guard.isArmed(120_000L))

        // Tela apaga em t = 10_000ms
        guard.onScreenStateChanged(isInteractive = false, nowMs = 10_000L)
        assertFalse(guard.isArmed(40_000L)) // apenas 30s

        // Usuario pousa o celular no balcao em t = 45_000ms -> impacto fisico reinicia 60s e veta som
        guard.onPhysicalImpact(nowMs = 45_000L)
        assertTrue(guard.isImpactVetoActive(45_500L))
        assertFalse(guard.canTriggerClap(45_500L))
        assertFalse(guard.isArmed(100_000L)) // apenas 55s desde o pouso no balcao

        // Apos 60s completos imovel com tela apagada (t = 105_000ms): arma e aceita palmas!
        assertTrue(guard.isArmed(105_000L))
        assertFalse(guard.isImpactVetoActive(105_000L))
        assertTrue(guard.canTriggerClap(105_000L))

        // Se a tela acender novamente, desarma imediatamente
        guard.onScreenStateChanged(isInteractive = true, nowMs = 106_000L)
        assertFalse(guard.isArmed(106_000L))
        assertFalse(guard.canTriggerClap(106_000L))
    }

    @Test
    fun clapPatternDetector_rejectsMotorcycleLowFreqNoiseHighTrafficAndSupportsThreeClaps() {
        // 1) Moto / vento / batida no bolso (pico forte, mas grave: highFreqRatio e ZCR baixos)
        val motoDetector = com.gos.cademeucelular.data.ClapPatternDetector(requiredClaps = 2, sensitivityLevel = 1)
        assertFalse(motoDetector.feedWindow(maxAbs = 700.0, rms = 400.0, nowMs = 100L))
        assertFalse(motoDetector.feedWindow(maxAbs = 22000.0, rms = 5500.0, nowMs = 200L, highFreqRatio = 0.12, zeroCrossingRate = 0.04))
        assertFalse(motoDetector.feedWindow(maxAbs = 700.0, rms = 400.0, nowMs = 260L, highFreqRatio = 0.10, zeroCrossingRate = 0.04))
        assertFalse(motoDetector.feedWindow(maxAbs = 22000.0, rms = 5500.0, nowMs = 550L, highFreqRatio = 0.14, zeroCrossingRate = 0.05))
        assertFalse(motoDetector.feedWindow(maxAbs = 700.0, rms = 400.0, nowMs = 610L, highFreqRatio = 0.10, zeroCrossingRate = 0.04))

        // 2) Transito / ambiente muito barulhento (eleva noiseFloor acima de maxAmbientNoiseFloor)
        val trafficDetector = com.gos.cademeucelular.data.ClapPatternDetector(requiredClaps = 2, sensitivityLevel = 1)
        var t = 1_000L
        repeat(25) {
            assertFalse(trafficDetector.feedWindow(maxAbs = 6500.0, rms = 5200.0, nowMs = t, highFreqRatio = 0.40, zeroCrossingRate = 0.18))
            t += 50L
        }
        // Mesmo com 2 picos agudos no meio do transito intenso, nao dispara
        assertFalse(trafficDetector.feedWindow(maxAbs = 28000.0, rms = 6000.0, nowMs = t + 100L, highFreqRatio = 0.55, zeroCrossingRate = 0.24))
        assertFalse(trafficDetector.feedWindow(maxAbs = 6000.0, rms = 5000.0, nowMs = t + 160L))
        assertFalse(trafficDetector.feedWindow(maxAbs = 28000.0, rms = 6000.0, nowMs = t + 450L, highFreqRatio = 0.55, zeroCrossingRate = 0.24))
        assertFalse(trafficDetector.feedWindow(maxAbs = 6000.0, rms = 5000.0, nowMs = t + 510L))

        // 3) Modo 3 palmas: nao dispara com 2 palmas nitidas, dispara apenas na 3a palma
        val threeClapDetector = com.gos.cademeucelular.data.ClapPatternDetector(requiredClaps = 3, sensitivityLevel = 1)
        assertFalse(threeClapDetector.feedWindow(maxAbs = 700.0, rms = 400.0, nowMs = 100L))
        // Palma 1
        assertFalse(threeClapDetector.feedWindow(maxAbs = 18000.0, rms = 5000.0, nowMs = 200L, highFreqRatio = 0.55, zeroCrossingRate = 0.22))
        assertFalse(threeClapDetector.feedWindow(maxAbs = 700.0, rms = 380.0, nowMs = 260L))
        // Palma 2 (ainda nao dispara!)
        assertFalse(threeClapDetector.feedWindow(maxAbs = 18500.0, rms = 5100.0, nowMs = 550L, highFreqRatio = 0.52, zeroCrossingRate = 0.21))
        assertFalse(threeClapDetector.feedWindow(maxAbs = 700.0, rms = 380.0, nowMs = 610L))
        // Palma 3 (dispara!)
        assertFalse(threeClapDetector.feedWindow(maxAbs = 19000.0, rms = 5200.0, nowMs = 920L, highFreqRatio = 0.58, zeroCrossingRate = 0.24))
        assertTrue(threeClapDetector.feedWindow(maxAbs = 700.0, rms = 380.0, nowMs = 980L))
    }

    @Test
    fun clapGuardPolicy_blocksPocketStepsAndEnforcesMinimumMotionSilenceAtZeroDelay() {
        val guard = com.gos.cademeucelular.data.ClapGuardPolicy(
            inactivityDelayMs = 60_000L,
            impactVetoWindowMs = 2_000L,
            minMotionSilenceMs = 4_000L,
        )
        guard.initialize(isScreenInteractive = false, nowMs = 1_000L)
        assertTrue(guard.isArmed(70_000L))

        // Entrou no bolso -> desarma imediatamente
        guard.onProximityChanged(isNear = true, nowMs = 71_000L)
        assertFalse(guard.isArmed(71_000L))
        assertFalse(guard.isArmed(200_000L))
        assertFalse(guard.canTriggerClap(200_000L))

        // Tirou do bolso -> reinicia a carencia de 60s
        guard.onProximityChanged(isNear = false, nowMs = 201_000L)
        assertFalse(guard.isArmed(230_000L))
        assertTrue(guard.isArmed(261_000L))

        // Passo detectado (caminhada) -> reinicia repouso e ativa veto de impacto
        guard.onStepDetected(nowMs = 262_000L)
        assertTrue(guard.isImpactVetoActive(263_000L))
        assertFalse(guard.isArmed(290_000L))
        assertTrue(guard.isArmed(322_000L))

        // Mesmo com carencia configurada em 0s, exige minimo de 4s sem movimento apos passo/balanco
        guard.updateInactivityDelayMs(0L)
        guard.onStepDetected(nowMs = 330_000L)
        assertFalse(guard.isArmed(332_000L))
        assertTrue(guard.isArmed(334_500L))
    }

    @Test
    fun clapPowerSchedulePolicy_pausesOnChargerLowBatteryAndNightHours() {
        val policy = com.gos.cademeucelular.data.ClapPowerSchedulePolicy
        val reasonClass = com.gos.cademeucelular.data.ClapPowerPauseReason::class

        // Carregando -> pausa imediatamente
        assertEquals(
            com.gos.cademeucelular.data.ClapPowerPauseReason.CHARGING,
            policy.evaluatePauseReason(
                isCharging = true,
                batteryPercent = 85,
                hourOfDay = 14,
                pauseWhileCharging = true,
                nightPauseEnabled = true,
                lowBatteryThresholdPercent = 20,
            ),
        )

        // Bateria <= 20% -> pausa para preservar GPS/WhatsApp/SMS
        assertEquals(
            com.gos.cademeucelular.data.ClapPowerPauseReason.LOW_BATTERY,
            policy.evaluatePauseReason(
                isCharging = false,
                batteryPercent = 18,
                hourOfDay = 15,
                pauseWhileCharging = true,
                nightPauseEnabled = true,
                lowBatteryThresholdPercent = 20,
            ),
        )

        // Madrugada (23h e 03h) -> pausa noturna; 07h e 22h -> liberado
        assertEquals(
            com.gos.cademeucelular.data.ClapPowerPauseReason.NIGHT_HOURS,
            policy.evaluatePauseReason(
                isCharging = false,
                batteryPercent = 70,
                hourOfDay = 23,
                pauseWhileCharging = true,
                nightPauseEnabled = true,
                lowBatteryThresholdPercent = 20,
            ),
        )
        assertEquals(
            com.gos.cademeucelular.data.ClapPowerPauseReason.NIGHT_HOURS,
            policy.evaluatePauseReason(
                isCharging = false,
                batteryPercent = 70,
                hourOfDay = 3,
                pauseWhileCharging = true,
                nightPauseEnabled = true,
                lowBatteryThresholdPercent = 20,
            ),
        )
        assertEquals(
            com.gos.cademeucelular.data.ClapPowerPauseReason.NONE,
            policy.evaluatePauseReason(
                isCharging = false,
                batteryPercent = 70,
                hourOfDay = 7,
                pauseWhileCharging = true,
                nightPauseEnabled = true,
                lowBatteryThresholdPercent = 20,
            ),
        )
        assertEquals(
            com.gos.cademeucelular.data.ClapPowerPauseReason.NONE,
            policy.evaluatePauseReason(
                isCharging = false,
                batteryPercent = 70,
                hourOfDay = 22,
                pauseWhileCharging = true,
                nightPauseEnabled = true,
                lowBatteryThresholdPercent = 20,
            ),
        )

        // Se o usuario desativar a pausa noturna e o corte de bateria, fica liberado de madrugada
        assertEquals(
            com.gos.cademeucelular.data.ClapPowerPauseReason.NONE,
            policy.evaluatePauseReason(
                isCharging = false,
                batteryPercent = 15,
                hourOfDay = 2,
                pauseWhileCharging = true,
                nightPauseEnabled = false,
                lowBatteryThresholdPercent = 0,
            ),
        )

        // Calculo do tempo restante ate 07:00 (de 23:30 faltam 7h30 = 450 min)
        assertEquals(450L * 60_000L, policy.millisUntilNightWindowEnds(hourOfDay = 23, minuteOfHour = 30))
        // De 06:15 ate 07:00 faltam 45 min
        assertEquals(45L * 60_000L, policy.millisUntilNightWindowEnds(hourOfDay = 6, minuteOfHour = 15))
        assertTrue(reasonClass.simpleName == "ClapPowerPauseReason")
    }

    @Test
    fun directTriggerMessageFormatter_buildsReadyBackupCommandsWithRealPin() {
        val msg = com.gos.cademeucelular.data.DirectTriggerMessageFormatter.buildBackupCommandsText(
            pin = "2203",
            deviceLabel = "Galaxy S24",
            smsEnabled = true,
            whatsappEnabled = true,
            webPanelUrl = "https://cademeucelular.vercel.app/",
        )
        assertTrue(msg.contains("Galaxy S24"))
        assertTrue(msg.contains("CadeMeuCelular_bip_2203"))
        assertTrue(msg.contains("CadeMeuCelular_gps_2203"))
        assertTrue(msg.contains("CadeMeuCelular_parar_2203"))
        assertTrue(msg.contains("WhatsApp ou SMS"))
        assertTrue(msg.contains("https://cademeucelular.vercel.app"))
    }

    @Test
    fun alarmFlipDetector_silencesOnFaceFlipAfterGraceAndRejectsBriefVibration() {
        // Caso 1: comeca com tela para cima -> vira tela para baixo
        val flipDown = com.gos.cademeucelular.service.AlarmFlipDetector(startedAtMs = 1_000L)
        assertFalse(flipDown.onAccelerometerZ(z = 9.8f, nowMs = 1_100L))
        // Durante a carencia inicial (1.2s) nao desliga mesmo virado
        assertFalse(flipDown.onAccelerometerZ(z = -9.5f, nowMs = 1_800L))
        // Apos carencia, pulso curto (< 250ms) por vibracao nao desliga
        assertFalse(flipDown.onAccelerometerZ(z = -8.5f, nowMs = 2_300L))
        assertFalse(flipDown.onAccelerometerZ(z = 9.0f, nowMs = 2_400L))
        // Virada sustentada (>= 250ms) silencia o alarme!
        assertFalse(flipDown.onAccelerometerZ(z = -9.1f, nowMs = 2_500L))
        assertTrue(flipDown.onAccelerometerZ(z = -9.2f, nowMs = 2_760L))

        // Caso 2: comeca ja de tela para baixo -> virar de tela para cima tambem silencia!
        val flipUp = com.gos.cademeucelular.service.AlarmFlipDetector(startedAtMs = 5_000L)
        assertFalse(flipUp.onAccelerometerZ(z = -9.6f, nowMs = 5_100L))
        assertFalse(flipUp.onAccelerometerZ(z = 8.9f, nowMs = 6_400L))
        assertTrue(flipUp.onAccelerometerZ(z = 9.2f, nowMs = 6_700L))
    }
}
