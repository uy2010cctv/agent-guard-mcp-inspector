package com.xiatree.agentguard.ide

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.*
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.*
import com.xiatree.agentguard.engine.*
import com.xiatree.agentguard.licensing.MarketplaceLicenseChecker
import com.xiatree.agentguard.model.*
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

@Service(Service.Level.PROJECT)
class AgentGuardProjectService(private val project: Project) {
    @Volatile var latest: AuditReport? = null
        private set
    private val generation = AtomicLong()
    fun start(onAbort: (() -> Unit)? = null, onComplete: (AuditReport) -> Unit) {
        val request = generation.incrementAndGet()
        val selected = FileEditorManager.getInstance(project).selectedFiles.firstOrNull()
        val selectedPath = selected?.path
        val tier = MarketplaceLicenseChecker.instance.tier()
        val settings = AgentGuardSettings.getInstance().getState()
        val terms = if (tier.allowsPro) settings.sensitiveTerms.toList() else emptyList()
        val disabledRules = if (tier.allowsPro) settings.disabledRuleIds.toSet() else emptySet()
        val budget = if (tier.allowsPro) settings.tokenBudget else 32_000
        object : Task.Backgroundable(project, "Auditing Agent configurations", true) {
            private var report: AuditReport? = null
            override fun run(indicator: ProgressIndicator) {
                if (request != generation.get()) throw ProcessCanceledException()
                val root = project.basePath?.let { LocalFileSystem.getInstance().findFileByPath(it) }
                val docs = mutableListOf<AgentDocument>(); val notes = mutableListOf<String>()
                var totalBytes = 0L; var visited = 0; var complete = true
                val excludedNames = setOf(".git", "node_modules", ".gradle", ".idea", "build", "dist", "target", ".venv", "venv")
                if (root != null) {
                    val index = ProjectFileIndex.getInstance(project)
                    VfsUtilCore.iterateChildrenRecursively(root, { file ->
                        indicator.checkCanceled()
                        !file.`is`(VFileProperty.SYMLINK) && !(file.isDirectory && file.name in excludedNames) &&
                            !ReadAction.compute<Boolean, RuntimeException> { index.isExcluded(file) }
                    }, { file ->
                        if (request != generation.get()) indicator.cancel(); indicator.checkCanceled(); visited++
                        if (visited > 100_000 || docs.size >= 2_000) { complete = false; false }
                        else {
                            if (!file.isDirectory && AgentFileKind.fromPath(file.path) != null) {
                                val relative = VfsUtilCore.getRelativePath(file, root) ?: file.name
                                if (file.length > 2_000_000 || totalBytes + file.length > 20_000_000) {
                                    complete = false; notes += "Skipped oversized configuration: $relative"
                                } else {
                                    try {
                                        val text = ReadAction.compute<String, IOException> {
                                            FileDocumentManager.getInstance().getCachedDocument(file)?.text ?: VfsUtilCore.loadText(file)
                                        }
                                        if (text.length > SecretAndMcpScanner.MAX_CHARS) { complete = false; notes += "Skipped oversized editor buffer: $relative" }
                                        else { totalBytes += text.toByteArray(Charsets.UTF_8).size; docs += AgentDocument(relative, text) }
                                    } catch (_: IOException) { complete = false; notes += "Could not read configuration: $relative" }
                                }
                            }
                            true
                        }
                    })
                } else { complete = false; notes += "Project directory is unavailable." }
                if (visited > 100_000 || docs.size >= 2_000) notes += "Traversal limit reached; narrow the project scope."
                val tokenAnalyzer = TokenBudgetAnalyzer()
                val estimates = docs.associate { it.path to tokenAnalyzer.estimate(it.content, budget) }
                val scanner = SecretAndMcpScanner()
                val scanDocs = if (tier.allowsPro) docs else docs.filter { root != null && "${root.path}/${it.path}" == selectedPath }
                val findings = mutableListOf<Finding>()
                scanDocs.forEach { doc ->
                    if (request != generation.get()) indicator.cancel()
                    indicator.checkCanceled()
                    findings += scanner.scan(doc.path, doc.content, terms)
                }
                if (findings.any { it.ruleId in setOf("FINDING_LIMIT", "INPUT_LIMIT") }) { complete = false; notes += "Some security findings were truncated; audit smaller scopes." }
                if (tier.allowsPro) {
                    findings += RuleDriftDetector().detect(docs)
                    estimates.forEach { (path, estimate) ->
                        if (estimate.budgetExceeded) findings += Finding("TOKEN_BUDGET", Severity.WARNING, path, 1, 1, "Estimated token count exceeds your configured threshold.", "Split or shorten instructions and remove duplicate sections.")
                        if (estimate.duplicateParagraphs > 0) findings += Finding("DUPLICATE_PARAGRAPH", Severity.INFO, path, 1, 1, "Repeated instruction paragraphs detected.", "Keep one authoritative copy within the applicable scope.")
                    }
                    if (estimates.values.sumOf { it.estimatedTokens.toLong() } > budget) notes += "Repository estimated token total exceeds the configured budget."
                } else notes += "Free: security findings cover the selected Agent/MCP file only; tree and token totals cover discovered files. Select a configuration and scan again. Pro adds repository security and drift checks."
                if (disabledRules.isNotEmpty()) notes += "Custom policy disables ${disabledRules.size} rules; findings are limited to enabled rules."
                report = AuditReport(estimates.toMap(), findings.filterNot { it.ruleId in disabledRules }.toList(), tier, complete = complete, notes = notes.toList(), scope = if (tier.allowsPro) "project" else "selected file security; project token inventory")
            }
            override fun onSuccess() {
                if (project.isDisposed || request != generation.get()) return
                report?.let { latest = it; onComplete(it) }
            }
            override fun onCancel() { if (!project.isDisposed && request == generation.get()) onAbort?.invoke() }
            override fun onThrowable(error: Throwable) {
                if (!project.isDisposed && request == generation.get()) onAbort?.invoke()
                if (!project.isDisposed) AgentGuardUi.notify(project, "Audit failed. Check project access and try again.", true)
            }
        }.queue()
    }
    companion object { fun getInstance(project: Project): AgentGuardProjectService = project.getService(AgentGuardProjectService::class.java) }
}
