package com.xiatree.agentguard.engine

internal data class SecurityRule(val id: String, val regex: Regex)
internal object SecurityRules {
    val all: List<SecurityRule> by lazy {
        val text = checkNotNull(javaClass.getResourceAsStream("/rules/security-rules.json")).bufferedReader().use { it.readText() }
        (StrictJson.parse(text) as JsonArray).values.map {
            val rule = it as JsonObject
            SecurityRule(checkNotNull(rule.string("id")), Regex(checkNotNull(rule.string("pattern"))))
        }
    }
    private val reference = Regex("(?:\\$\\{[A-Za-z_][A-Za-z0-9_]*}|\\$[A-Za-z_][A-Za-z0-9_]*|%[A-Za-z_][A-Za-z0-9_]*%|\\{\\{\\s*env\\.[A-Za-z_][A-Za-z0-9_]*\\s*}})")
    fun isReference(value: String): Boolean = reference.matches(value.trim())
    fun isEmptyReference(value: String): Boolean = value.isBlank() || value.trim() in setOf("${'$'}{}", "${'$'}{ }", "{{}}", "%%")
    val sensitiveName = Regex("(?i).*(?:api[_-]?key|token|password|passwd|secret|authorization|credential).*")
}
