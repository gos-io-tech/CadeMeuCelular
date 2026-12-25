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
}
