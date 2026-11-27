package com.xiatree.agentguard.licensing

import com.xiatree.agentguard.engine.*
import com.xiatree.agentguard.model.EntitlementTier
import java.io.ByteArrayInputStream
import java.security.Signature
import java.security.cert.*
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Base64
import java.util.Date

internal data class LicenseSnapshot(val initialized: Boolean, val stamp: String?, val expiration: Long?, val installationId: String?)
internal fun interface LicenseSource { fun read(): LicenseSnapshot }

/** Reflect only public Marketplace APIs. No system-property switches, local trial timers or development exemptions. */
internal class ReflectionLicenseSource : LicenseSource {
    override fun read(): LicenseSnapshot {
        val api = Class.forName("com.intellij.ui.LicensingFacade")
        val facade = api.getMethod("getInstance").invoke(null) ?: return LicenseSnapshot(false, null, null, null)
        val stamp = api.getMethod("getConfirmationStamp", String::class.java).invoke(facade, MarketplaceLicenseChecker.PRODUCT_CODE) as? String
        val expiry = (api.getMethod("getExpirationDate", String::class.java).invoke(facade, MarketplaceLicenseChecker.PRODUCT_CODE) as? Date)?.time
        val machine = try {
            Class.forName("com.intellij.openapi.application.PermanentInstallationID").getMethod("get").invoke(null) as? String
        } catch (_: ReflectiveOperationException) { null }
        return LicenseSnapshot(true, stamp, expiry, machine)
    }
}

class MarketplaceLicenseChecker internal constructor(
    private val source: LicenseSource = ReflectionLicenseSource(), private val clock: Clock = Clock.systemUTC()
) {
    /** Check at feature boundaries, not on a hot editor polling loop. The IDE owns license refresh and trial activation. */
    fun tier(): EntitlementTier = try {
        val snapshot = source.read()
        val stamp = snapshot.stamp
        val now = clock.millis()
        if (!snapshot.initialized || stamp.isNullOrBlank()) EntitlementTier.FREE
        else if (snapshot.expiration != null && now >= snapshot.expiration + 86_400_000L) EntitlementTier.FREE
        else when {
            // 242's official facade supplies this legacy evaluation marker; 243+ trials use signed keys.
            stamp.startsWith("eval:") -> if ((stamp.removePrefix("eval:").toLongOrNull() ?: 0) > now) EntitlementTier.TRIAL else EntitlementTier.FREE
            stamp.startsWith("key:") -> keyTier(stamp.removePrefix("key:"), now)
            stamp.startsWith("stamp:") -> if (validTicket(stamp.removePrefix("stamp:"), now, snapshot.installationId)) EntitlementTier.PRO else EntitlementTier.FREE
            else -> EntitlementTier.FREE
        }
    } catch (_: Exception) { EntitlementTier.FREE } catch (_: LinkageError) { EntitlementTier.FREE }

    private fun keyTier(key: String, now: Long): EntitlementTier {
        val parts = key.split('-')
        if (parts.size != 4) return EntitlementTier.FREE
        val payload = decode(parts[1]); val signature = decode(parts[2]); val cert = trustedCertificate(decode(parts[3]), emptyList(), false)
        val verifier = Signature.getInstance("SHA1withRSA") // JetBrains activation-key protocol, not an application-selected algorithm.
        verifier.initVerify(cert); verifier.update(payload)
        if (!verifier.verify(signature)) return EntitlementTier.FREE
        val data = StrictJson.parse(payload.toString(Charsets.UTF_8)) as? JsonObject ?: return EntitlementTier.FREE
        if (data.string("licenseId") != parts[0]) return EntitlementTier.FREE
        val product = (data["products"] as? JsonArray)?.values?.filterIsInstance<JsonObject>()?.firstOrNull { it.string("code") == PRODUCT_CODE } ?: return EntitlementTier.FREE
        val until = product.string("paidUpTo") ?: return EntitlementTier.FREE
        val end = LocalDate.parse(until).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        if (now >= end) return EntitlementTier.FREE
        val trial = (data["isEvaluation"] as? JsonLiteral)?.value == "true" || (product["trial"] as? JsonLiteral)?.value == "true"
        return if (trial) EntitlementTier.TRIAL else EntitlementTier.PRO
    }
    private fun validTicket(ticket: String, now: Long, installationId: String?): Boolean {
        val parts = ticket.split(':')
        if (parts.size < 6 || installationId == null) return false
        val issued = parts[1].toLongOrNull() ?: return false
        if (issued < now-3_600_000L || issued > now+60_000L || parts[0] != parts[2] || parts[2] != installationId) return false
        if (parts[3] !in setOf("SHA1withRSA", "SHA256withRSA", "SHA384withRSA", "SHA512withRSA")) return false
        val certificate = trustedCertificate(decode(parts[5]), parts.drop(6).map { decode(it) }, true)
        val verifier = Signature.getInstance(parts[3]); verifier.initVerify(certificate)
        verifier.update("${parts[1]}:${parts[2]}".toByteArray(Charsets.UTF_8))
        return verifier.verify(decode(parts[4]))
    }
    private fun decode(value: String): ByteArray = Base64.getDecoder().decode(value)
    private fun trustedCertificate(bytes: ByteArray, intermediates: List<ByteArray>, current: Boolean): X509Certificate {
        val factory = CertificateFactory.getInstance("X.509")
        val leaf = factory.generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate
        val roots = checkNotNull(javaClass.getResourceAsStream("/licensing/jetbrains-roots.pem")).use { stream -> factory.generateCertificates(stream) }
        val anchors = roots.map { TrustAnchor(it as X509Certificate, null) }.toSet()
        val selector = X509CertSelector().apply { certificate = leaf }
        val parameters = PKIXBuilderParameters(anchors, selector).apply {
            isRevocationEnabled = false // Same offline chain policy as JetBrains' licensing sample; the IDE refreshes entitlement.
            date = if (current) Date(clock.millis()) else leaf.notBefore
            addCertStore(CertStore.getInstance("Collection", CollectionCertStoreParameters(listOf(leaf) + intermediates.map { factory.generateCertificate(ByteArrayInputStream(it)) })))
        }
        val path = CertPathBuilder.getInstance("PKIX").build(parameters).certPath
        CertPathValidator.getInstance("PKIX").validate(path, parameters)
        return leaf
    }
    companion object {
        // Requested stable code. JetBrains must approve this code before a commercial submission; see marketplace/RELEASE_CHECKLIST.md.
        const val PRODUCT_CODE = "AGUARD"
        val instance: MarketplaceLicenseChecker = MarketplaceLicenseChecker()
    }
}
