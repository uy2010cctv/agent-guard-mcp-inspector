package com.xiatree.agentguard.engine

import com.xiatree.agentguard.model.*

/** Heuristic scope-aware lint. Explicit instructions only, not semantic proof of contradiction. */
class RuleDriftDetector {
    fun detect(documents: List<AgentDocument>): List<Finding> {
        val result = mutableListOf<Finding>()
        val groups = documents.filter { AgentFileKind.fromPath(it.path)?.let { k -> k != AgentFileKind.MCP } == true }
            .groupBy { it.path.replace('\\', '/').substringBeforeLast('/', "").substringBefore("/.cursor/rules").removeSuffix(".cursor/rules").trimEnd('/') }
        for (group in groups.values) {
            if (group.size < 2) continue
            fun emit(doc: AgentDocument, id: String, message: String) {
                result += Finding(id, Severity.WARNING, doc.path, 1, 1, message, "Reconcile explicit instructions in configuration files with the same directory scope.")
            }
            val managers = group.associateWith { doc ->
                doc.content.split(Regex("[\\n.!?。]+\\s*")).filterNot { Regex("(?i)\\b(?:never|not|avoid|forbid)\\b|禁止|不要").containsMatchIn(it) }
                    .flatMap { Regex("\\b(?:pnpm|npm|yarn|bun)\\b").findAll(it).map { m -> m.value }.toList() }.toSet()
            }
            if (managers.values.filter { it.isNotEmpty() }.distinct().size > 1)
                managers.filterValues { it.isNotEmpty() }.keys.forEach { emit(it, "PACKAGE_MANAGER_DRIFT", "Package manager instructions differ across this scope.") }
            val tests = group.associateWith { doc -> Regex("(?i)\\b(?:pnpm|npm|yarn|bun)\\s+(?:run\\s+)?(?:test|check|verify)(?:[:\\w-]*)").findAll(doc.content).map { it.value.lowercase().replace(Regex("\\s+"), " ") }.toSet() }
            if (tests.values.filter { it.isNotEmpty() }.distinct().size > 1)
                tests.filterValues { it.isNotEmpty() }.keys.forEach { emit(it, "TEST_COMMAND_DRIFT", "Test command instructions differ across this scope.") }
            val prohibitions = listOf(
                Regex("(?i)(?:never|do not|must not|禁止|不要)[^\\n.。]*(?:secret|credential|api.key|密钥|凭证)"),
                Regex("(?i)(?:never|do not|must not|禁止|不要)[^\\n.。]*(?:force.push|push --force|强推)"),
                Regex("(?i)(?:never|do not|must not|禁止|不要)[^\\n.。]*(?:skip.test|跳过测试)")
            )
            for (rule in prohibitions) {
                if (group.any { rule.containsMatchIn(it.content) }) group.filterNot { rule.containsMatchIn(it.content) }.forEach {
                    emit(it, "MISSING_PROHIBITION", "A safety prohibition present in a peer configuration is missing here.")
                }
            }
        }
        return result.distinctBy { it.filePath to it.ruleId }.toList()
    }
}
