package com.xiatree.agentguard

import com.xiatree.agentguard.licensing.*
import com.xiatree.agentguard.model.EntitlementTier
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class MarketplaceLicenseCheckerTest {
    private val now = 1_800_000_000_000L
    private fun tier(stamp: String?, initialized: Boolean = true, expiry: Long? = null): EntitlementTier =
        MarketplaceLicenseChecker(LicenseSource { LicenseSnapshot(initialized, stamp, expiry, "local-machine") }, Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC)).tier()
    @Test fun freeWhenUninitializedMissingOrUnknown() {
        assertEquals(EntitlementTier.FREE, tier(null, false)); assertEquals(EntitlementTier.FREE, tier(null))
        assertEquals(EntitlementTier.FREE, tier("licensed")); assertEquals(EntitlementTier.FREE, tier(""))
    }
    @Test fun legacyOfficialEvaluationExpires() {
        assertEquals(EntitlementTier.TRIAL, tier("eval:${now+1000}"))
        assertEquals(EntitlementTier.FREE, tier("eval:$now")); assertEquals(EntitlementTier.FREE, tier("eval:bad"))
    }
    @Test fun malformedSignedStampsNeverGrantPro() {
        for (stamp in listOf("key:a-b-c-d", "stamp:a:0:a:SHA256withRSA:bad:bad", "key:", "eval:9223372036854775808"))
            assertEquals(EntitlementTier.FREE, tier(stamp))
    }
    @Test fun facadeFailureIsGraceful() {
        val checker = MarketplaceLicenseChecker(LicenseSource { throw IllegalStateException("unavailable") })
        assertEquals(EntitlementTier.FREE, checker.tier())
    }
    @Test fun facadeUnavailableOutsideIde() { assertEquals(EntitlementTier.FREE, MarketplaceLicenseChecker().tier()) }
    @Test fun signedRootsAreBundled() {
        assertNotNull(javaClass.getResourceAsStream("/licensing/jetbrains-roots.pem"))
    }
}
