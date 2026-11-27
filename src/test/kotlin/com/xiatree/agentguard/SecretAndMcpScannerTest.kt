package com.xiatree.agentguard

import com.xiatree.agentguard.engine.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

class SecretAndMcpScannerTest {
    @TestFactory
    fun sharedVectors(): List<DynamicTest> {
        val text = checkNotNull(javaClass.getResourceAsStream("/security-vectors.json")).bufferedReader().use { it.readText() }
        return (StrictJson.parse(text) as JsonArray).values.map { value ->
            val v = value as JsonObject
            DynamicTest.dynamicTest(v.string("name")!!) {
                val sampleText = v.string("text") ?: (v["parts"] as JsonArray).values.joinToString("") { (it as JsonString).value }
                val findings = SecretAndMcpScanner().scan(v.string("path")!!, sampleText)
                val ids = findings.map { it.ruleId }.toSet()
                (v["expected"] as JsonArray).values.forEach { assertTrue((it as JsonString).value in ids, ids.toString()) }
                (v["absent"] as JsonArray).values.forEach { assertFalse((it as JsonString).value in ids, ids.toString()) }
                findings.forEach { assertTrue(it.line >= 1); assertTrue(it.column >= 1); assertTrue(it.endOffset > it.startOffset) }
            }
        }
    }
    @Test fun customTermsAreLiteralAndSafe() {
        val findings = SecretAndMcpScanner().scan("AGENTS.md", "release internal.corp", listOf("internal.corp"))
        assertEquals(1, findings.count { it.ruleId == "CUSTOM_TERM" })
        assertFalse(findings.toString().contains("internal.corp"))
    }
    @Test fun fileClassificationAndLineOffsets() {
        assertEquals(com.xiatree.agentguard.model.AgentFileKind.CURSOR, com.xiatree.agentguard.model.AgentFileKind.fromPath("nested/.cursor/rules/safety.mdc"))
        assertNull(com.xiatree.agentguard.model.AgentFileKind.fromPath("README.md"))
        val finding = SecretAndMcpScanner().scan("AGENTS.md", "line one\r\npassword=\"private-value\"").first()
        assertEquals(2, finding.line); assertEquals(11, finding.column)
    }
    @Test fun configurableRuleSetIsUnique() {
        val ids = SecretAndMcpScanner.configurableRuleIds()
        assertEquals(ids.size, ids.toSet().size)
        assertTrue("SECRET_OPENAI" in ids); assertTrue("TOKEN_BUDGET" in ids)
    }
    @Test fun limitsAreExplicit() {
        assertEquals("INPUT_LIMIT", SecretAndMcpScanner().scan("mcp.json", "x".repeat(2_000_001)).single().ruleId)
    }
    @Test fun findingLimitsAreVisible() {
        val input = ("password=\"private-value\"\n").repeat(1200)
        val findings = SecretAndMcpScanner().scan("AGENTS.md", input)
        assertTrue(findings.size <= SecretAndMcpScanner.MAX_FINDINGS+1)
        assertTrue(findings.any { it.ruleId == "FINDING_LIMIT" })
    }
    @Test fun nestedAndInvalidUnicodeAreRejected() {
        assertThrows(JsonParseException::class.java) { StrictJson.parse("[".repeat(130)+"]".repeat(130)) }
        assertThrows(JsonParseException::class.java) { StrictJson.parse("\"\\uD800\"") }
        assertThrows(JsonParseException::class.java) { StrictJson.parse("\"\\q\"") }
    }
}
