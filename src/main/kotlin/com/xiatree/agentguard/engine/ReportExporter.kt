package com.xiatree.agentguard.engine

import com.xiatree.agentguard.model.*

/** Reports contain no source text or secret previews. Sanitize every externally supplied string again at export. */
class ReportExporter {
    fun redact(value: String): String {
        var safe = value
        SecurityRules.all.filter { it.id.startsWith("SECRET_") }.forEach { rule ->
            safe = rule.regex.replace(safe) { match ->
                if (rule.id == "SECRET_GENERIC") {
                    val group = match.groups[1]!!
                    match.value.replaceRange(group.range.first-match.range.first, group.range.last-match.range.first+1, "[REDACTED]")
                } else "[REDACTED]"
            }
        }
        safe = Regex("(?i)(https?://)[^\\s/@]+:[^\\s/@]+@").replace(safe, "$1[REDACTED]@")
        return Regex("(?i)([?&](?:token|key|api_key|secret|password)=)[^&#\\s]+").replace(safe, "$1[REDACTED]")
    }
    private fun q(value: String): String = buildString {
        append('"')
        for (c in redact(value)) when (c) {
            '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
        append('"')
    }
    private fun md(value: String): String = redact(value).replace("\\", "\\\\").replace("|", "\\|").replace("<", "&lt;").replace(">", "&gt;").replace("\r", " ").replace("\n", " ")
    fun json(report: AuditReport): String = buildString {
        append("{\"schemaVersion\":1,\"createdAt\":").append(q(report.createdAt.toString()))
        append(",\"tier\":").append(q(report.tier.name)).append(",\"scope\":").append(q(report.scope))
        append(",\"complete\":").append(report.complete).append(",\"estimatedTokens\":").append(report.totalTokens)
        append(",\"notes\":[").append(report.notes.joinToString(",") { q(it) }).append("]")
        append(",\"files\":[").append(report.files.toSortedMap().entries.joinToString(",") { (path, e) ->
            "{\"path\":${q(path)},\"estimatedTokens\":${e.estimatedTokens},\"method\":${q(e.method)},\"duplicateParagraphs\":${e.duplicateParagraphs},\"oversized\":${e.oversized},\"budgetExceeded\":${e.budgetExceeded}}"
        }).append("]")
        append(",\"findings\":[").append(report.findings.joinToString(",") { f ->
            "{\"ruleId\":${q(f.ruleId)},\"severity\":${q(f.severity.name)},\"path\":${q(f.filePath)},\"line\":${f.line},\"column\":${f.column},\"message\":${q(f.message)},\"remediation\":${q(f.remediation)}}"
        }).append("]}\n")
    }
    fun markdown(report: AuditReport): String = buildString {
        append("# Agent Guard audit\n\nGenerated: ${report.createdAt}\n\n")
        append("Scope: ${md(report.scope)} · Tier: ${report.tier} · Complete: ${report.complete}\n\n")
        append("Estimated tokens: ${report.totalTokens}. Weighted heuristic, not a billing count.\n\n")
        report.notes.forEach { append("- ${md(it)}\n") }
        append("\n| File | Estimated tokens | Duplicate paragraphs |\n| --- | ---: | ---: |\n")
        report.files.toSortedMap().forEach { (path, e) -> append("| ${md(path)} | ${e.estimatedTokens} | ${e.duplicateParagraphs} |\n") }
        append("\n| Severity | Rule | Location | Finding | Remediation |\n| --- | --- | --- | --- | --- |\n")
        report.findings.forEach { f -> append("| ${f.severity} | ${md(f.ruleId)} | ${md(f.filePath)}:${f.line}:${f.column} | ${md(f.message)} | ${md(f.remediation)} |\n") }
        if (report.findings.isEmpty()) append("\nNo findings within the scanned scope. This does not certify absence of vulnerabilities.\n")
    }
}
