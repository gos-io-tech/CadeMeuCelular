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
        assertTrue(state.isTrial)
        assertFalse(state.isPaidActive)
        assertFalse(state.isExpired)
        assertEquals(6, state.daysRemaining)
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
}
