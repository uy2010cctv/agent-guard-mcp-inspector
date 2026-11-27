package com.xiatree.agentguard

import com.xiatree.agentguard.engine.*
import com.xiatree.agentguard.model.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.time.Instant

class ReportExporterTest {
    @Test fun structureAndRedaction() {
        val secret = "sk-proj-" + "a".repeat(32)
        val finding = Finding("SECRET_OPENAI", Severity.ERROR, "config/$secret.json", 1, 1, "Bearer " + "b".repeat(32), "password=\"private-value\"")
        val report = AuditReport(mapOf("AGENTS.md" to TokenBudgetAnalyzer().estimate("Hello")), listOf(finding), EntitlementTier.PRO, Instant.EPOCH, notes=listOf(secret))
        val exporter = ReportExporter()
        val json = exporter.json(report)
        val markdown = exporter.markdown(report)
        assertTrue(StrictJson.parse(json) is JsonObject)
        for (output in listOf(json, markdown)) {
            assertFalse(output.contains(secret)); assertFalse(output.contains("private-value")); assertFalse(output.contains("b".repeat(32)))
            assertTrue(output.contains("[REDACTED]"))
        }
    }
    @Test fun escapesJsonAndMarkdown() {
        val report = AuditReport(emptyMap(), listOf(Finding("RULE", Severity.WARNING, "a|b\n.json", 1, 1, "quote \" slash \\ tab\t", "fix")), EntitlementTier.FREE)
        val exporter = ReportExporter()
        assertTrue(StrictJson.parse(exporter.json(report)) is JsonObject)
        assertTrue(exporter.markdown(report).contains("a\\|b"))
    }
    @Test fun noSourceContentIsSerialized() {
        val source = "password=\"short\""
        val report = AuditReport(emptyMap(), SecretAndMcpScanner().scan("AGENTS.md", source), EntitlementTier.PRO)
        assertFalse(ReportExporter().json(report).contains("short"))
    }
}
