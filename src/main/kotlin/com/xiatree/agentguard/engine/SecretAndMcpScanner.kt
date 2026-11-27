package com.xiatree.agentguard.engine

import com.xiatree.agentguard.model.*
import java.net.URI
import java.util.Locale

/** Offline linting only: never executes commands, expands environment variables, or contacts MCP servers. */
class SecretAndMcpScanner {
    fun scan(path: String, text: String, customTerms: List<String> = emptyList()): List<Finding> {
        val findings = mutableListOf<Finding>()
        var truncated = false
        val lineStarts = mutableListOf(0)
        fun emit(id: String, offset: Int, end: Int, message: String, fix: String, secret: Boolean = false, severity: Severity = Severity.WARNING) {
            if (findings.size >= MAX_FINDINGS) { truncated = true; return }
            val start = offset.coerceIn(0, (text.length-1).coerceAtLeast(0))
            val position = lineStarts.binarySearch(start)
            val lineIndex = if (position >= 0) position else -position-2
            val line = lineIndex+1
            val column = start-lineStarts[lineIndex]+1
            findings += Finding(id, severity, path, line, column, message, fix, start, end.coerceAtLeast(start+1), secret)
        }
        if (text.length > MAX_CHARS) {
            emit("INPUT_LIMIT", 0, 1, "File exceeds the 2,000,000 character audit limit.", "Split the file and audit each part.")
            return findings
        }
        text.forEachIndexed { index, c -> if (c == '\n') lineStarts.add(index+1) }
        fun finish(): List<Finding> {
            if (truncated) findings += Finding("FINDING_LIMIT", Severity.WARNING, path, 1, 1, "Finding limit reached; this file audit is partial.", "Split the configuration and audit smaller scopes.")
            return findings.distinctBy { Triple(it.ruleId, it.startOffset, it.endOffset) }.sortedWith(compareBy({ it.line }, { it.column }, { it.ruleId })).toList()
        }
        for (rule in SecurityRules.all) {
            if (findings.size >= MAX_FINDINGS) { truncated = true; break }
            for (match in rule.regex.findAll(text)) {
                if (findings.size >= MAX_FINDINGS) { truncated = true; break }
                val value = if (rule.id == "SECRET_GENERIC") match.groups[1]!!.value else match.value
                if (rule.id == "SECRET_GENERIC" && (SecurityRules.isReference(value) || SecurityRules.isEmptyReference(value))) continue
                val group = if (rule.id == "SECRET_GENERIC") match.groups[1]!! else match.groups[0]!!
                emit(rule.id, group.range.first, group.range.last+1,
                    if (rule.id.startsWith("SECRET_")) "Possible hardcoded credential; value hidden." else "Potentially unsafe command or execution flag.",
                    if (rule.id.startsWith("SECRET_")) "Rotate the credential and use an environment reference supported by your MCP client." else "Review the command; restrict permissions and pin trusted dependencies.",
                    rule.id.startsWith("SECRET_"), if (rule.id.startsWith("SECRET_")) Severity.ERROR else Severity.WARNING)
            }
        }
        customTerms.filter { it.isNotBlank() }.distinct().take(100).forEach { term ->
            var at = text.indexOf(term, ignoreCase = true)
            while (at >= 0 && findings.size < MAX_FINDINGS) {
                emit("CUSTOM_TERM", at, at+term.length, "Custom sensitive term matched; value hidden.", "Remove restricted content from this configuration.")
                at = text.indexOf(term, at+term.length, ignoreCase = true)
            }
            if (at >= 0) truncated = true
        }
        if (AgentFileKind.fromPath(path) == AgentFileKind.MCP) {
            val root = try { StrictJson.parse(text) } catch (error: JsonParseException) {
                emit("INVALID_JSON", error.offset, error.offset+1, "Invalid strict JSON syntax.", "Fix JSON syntax: double quotes, valid escapes, no trailing comma.", severity = Severity.ERROR)
                return finish()
            }
            if (root !is JsonObject) emit("INVALID_MCP", root.start, root.end, "MCP configuration must be a JSON object.", "Use an object containing mcpServers or servers.", severity = Severity.ERROR)
            fun walk(value: JsonValue, context: String = "") {
                if (findings.size >= MAX_FINDINGS) { truncated = true; return }
                when (value) {
                    is JsonObject -> {
                        val seen = mutableSetOf<String>()
                        for ((key, child) in value.entries) {
                            if (!seen.add(key.value)) emit("DUPLICATE_NAME", key.start, key.end, "Duplicate JSON name; a server or setting may be shadowed.", "Use unique names within each object.", severity = Severity.ERROR)
                            if (child is JsonString) {
                                val raw = child.value
                                if (SecurityRules.sensitiveName.matches(key.value)) {
                                    if (SecurityRules.isEmptyReference(raw)) emit("EMPTY_ENV", child.start, child.end, "Empty credential or environment reference.", "Set a named environment reference and configure the variable outside version control.")
                                    else if (!SecurityRules.isReference(raw)) emit("SECRET_GENERIC", child.start+1, child.end-1, "Hardcoded credential in a sensitive field; value hidden.", "Rotate it and use a supported environment reference.", secret = true, severity = Severity.ERROR)
                                }
                                if (key.value in setOf("url", "serverUrl", "endpoint")) {
                                    val uri = try { URI(raw) } catch (_: Exception) { null }
                                    val host = uri?.host?.lowercase(Locale.ROOT)
                                    val loopback = host in setOf("localhost", "127.0.0.1", "::1", "[::1]")
                                    if (uri == null || uri.scheme?.lowercase(Locale.ROOT) !in setOf("https", "http") || host == null || (uri.scheme.equals("http", true) && !loopback))
                                        emit("INSECURE_URL", child.start, child.end, "Remote MCP endpoint must use HTTPS; exact loopback HTTP is allowed.", "Use an HTTPS endpoint with a valid certificate.")
                                    if (uri?.userInfo != null || Regex("(?i)[?&](?:token|key|api_key|secret|password)=").containsMatchIn(raw))
                                        emit("URL_CREDENTIALS", child.start, child.end, "Credential material appears in an endpoint URL.", "Move authentication to a protected environment-backed header.")
                                }
                            }
                            walk(child, key.value)
                        }
                        val command = value.string("command")?.substringAfterLast('/')?.substringAfterLast('\\')?.lowercase(Locale.ROOT)
                        val args = (value["args"] as? JsonArray)?.values?.mapNotNull { (it as? JsonString)?.value }.orEmpty()
                        if (command in setOf("sh", "bash", "zsh", "cmd", "cmd.exe", "powershell", "pwsh") && args.any { it.lowercase(Locale.ROOT) in setOf("-c", "/c", "-command", "-enc", "-encodedcommand") })
                            emit("SHELL_EXECUTION", value.start, value.end, "MCP server invokes a shell interpreter.", "Launch a pinned executable directly with separate arguments.")
                        if (command != null) {
                            val combined = listOfNotNull(value.string("command")).plus(args).joinToString(" ")
                            if (Regex("[;|`]|\\$\\(").containsMatchIn(combined)) emit("COMMAND_INJECTION", value.start, value.end, "Shell metacharacters in MCP command or arguments require review.", "Avoid shell expansion and pass literal arguments to a trusted executable.")
                            SecurityRules.all.filter { !it.id.startsWith("SECRET_") }.forEach { rule ->
                                if (rule.regex.containsMatchIn(combined)) emit(rule.id, value.start, value.end, "Unsafe command pattern across MCP arguments.", "Review the command and restrict execution permissions.")
                            }
                        }
                    }
                    is JsonArray -> {
                        if (context == "tools") {
                            val names = mutableSetOf<String>()
                            value.values.forEach { item ->
                                val name = (item as? JsonObject)?.string("name") ?: (item as? JsonString)?.value
                                if (name != null && !names.add(name)) emit("DUPLICATE_NAME", item.start, item.end, "Duplicate tool name.", "Assign unique names to tools.", severity = Severity.ERROR)
                            }
                        }
                        value.values.forEach { walk(it, context) }
                    }
                    else -> Unit
                }
            }
            walk(root)
        }
        return finish()
    }
    companion object {
        fun configurableRuleIds(): List<String> = SecurityRules.all.map { it.id } + listOf("EMPTY_ENV", "DUPLICATE_NAME", "INVALID_JSON", "INVALID_MCP", "INSECURE_URL", "URL_CREDENTIALS", "SHELL_EXECUTION", "COMMAND_INJECTION", "PACKAGE_MANAGER_DRIFT", "TEST_COMMAND_DRIFT", "MISSING_PROHIBITION", "TOKEN_BUDGET", "DUPLICATE_PARAGRAPH")
        const val MAX_CHARS = 2_000_000; const val MAX_FINDINGS = 1_000 }
}
