package com.xiatree.agentguard

import com.xiatree.agentguard.engine.RuleDriftDetector
import com.xiatree.agentguard.model.AgentDocument
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RuleDriftDetectorTest {
    private fun detect(a: String, b: String) = RuleDriftDetector().detect(listOf(AgentDocument("AGENTS.md", a), AgentDocument("CLAUDE.md", b)))
    @Test fun managerAndTestsConflict() {
        val ids = detect("Use pnpm install.\nRun pnpm test", "Use npm install.\nRun npm run check").map { it.ruleId }
        assertTrue("PACKAGE_MANAGER_DRIFT" in ids); assertTrue("TEST_COMMAND_DRIFT" in ids)
    }
    @Test fun prohibitionMissing() { assertTrue(detect("Never commit secrets.", "Use pnpm.").any { it.ruleId == "MISSING_PROHIBITION" }) }
    @Test fun chineseProhibitionMissing() { assertTrue(detect("禁止提交密钥", "使用 pnpm").any { it.ruleId == "MISSING_PROHIBITION" }) }
    @Test fun negatedManagersAreNotRecommendations() { assertFalse(detect("Do not use npm. Use pnpm.", "Use pnpm.").any { it.ruleId == "PACKAGE_MANAGER_DRIFT" }) }
    @Test fun consistentAndSingleFiles() {
        assertTrue(detect("Use pnpm. Run pnpm test", "Use pnpm. Run pnpm test").isEmpty())
        assertTrue(RuleDriftDetector().detect(listOf(AgentDocument("AGENTS.md", "Use pnpm"))).isEmpty())
    }
    @Test fun unrelatedNestedScopesAreNotConflated() {
        assertTrue(RuleDriftDetector().detect(listOf(AgentDocument("frontend/AGENTS.md", "Use pnpm"), AgentDocument("backend/CLAUDE.md", "Use npm"))).isEmpty())
    }
    @Test fun jsonIsExcluded() { assertTrue(RuleDriftDetector().detect(listOf(AgentDocument("mcp.json", "npm"), AgentDocument("AGENTS.md", "pnpm"))).isEmpty()) }
}
