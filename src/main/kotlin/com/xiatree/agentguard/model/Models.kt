package com.xiatree.agentguard.model

import java.time.Instant

enum class Severity { ERROR, WARNING, INFO }
enum class EntitlementTier { FREE, TRIAL, PRO;
    val allowsPro: Boolean get() = this != FREE
}
enum class AgentFileKind {
    AGENTS, CLAUDE, CURSOR, SKILL, MCP;
    companion object {
        fun fromPath(path: String): AgentFileKind? {
            val p = path.replace('\\', '/')
            return when (p.substringAfterLast('/')) {
                "AGENTS.md" -> AGENTS
                "CLAUDE.md" -> CLAUDE
                ".cursorrules" -> CURSOR
                "SKILL.md" -> SKILL
                "mcp.json", ".mcp.json", "claude_desktop_config.json" -> MCP
                else -> if (p.endsWith(".mdc") && ("/.cursor/rules/" in "/$p")) CURSOR else null
            }
        }
    }
}
data class AgentDocument(val path: String, val content: String)
data class Finding(
    val ruleId: String, val severity: Severity, val filePath: String,
    val line: Int, val column: Int, val message: String, val remediation: String,
    val startOffset: Int = 0, val endOffset: Int = 1, val secret: Boolean = false
)
data class TokenEstimate(
    val estimatedTokens: Int, val cjkCharacters: Int, val latinCharacters: Int,
    val codeCharacters: Int, val duplicateParagraphs: Int, val oversized: Boolean,
    val budgetExceeded: Boolean, val method: String = "weighted-unicode-v1 (estimate, not provider billing)"
)
data class AuditReport(
    val files: Map<String, TokenEstimate>, val findings: List<Finding>,
    val tier: EntitlementTier, val createdAt: Instant = Instant.now(),
    val complete: Boolean = true, val notes: List<String> = emptyList(),
    val scope: String = "project"
) {
    val totalTokens: Long get() = files.values.sumOf { it.estimatedTokens.toLong() }
}
