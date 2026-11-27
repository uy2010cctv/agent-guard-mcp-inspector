package com.xiatree.agentguard.ide

import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.fileChooser.FileChooserFactory
import com.intellij.openapi.fileChooser.FileSaverDescriptor
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.xiatree.agentguard.engine.ReportExporter
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException

class ExportAuditReportAction : AnAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT
    override fun update(event: AnActionEvent) { event.presentation.isEnabledAndVisible = event.project != null }
    override fun actionPerformed(event: AnActionEvent) { event.project?.let { export(it, "md") } }
    companion object {
        fun export(project: Project, extension: String) {
            if (!AgentGuardUi.requirePro(project)) return
            AgentGuardProjectService.getInstance(project).start { report ->
                AgentGuardToolWindowFactory.refresh(project, report)
                if (!AgentGuardUi.requirePro(project) || !report.tier.allowsPro) return@start
                val destination = FileChooserFactory.getInstance().createSaveFileDialog(
                    FileSaverDescriptor("Export redacted Agent Guard report", "Source content and credential previews are excluded.", extension), project
                ).save(null as com.intellij.openapi.vfs.VirtualFile?, "agent-guard-audit.$extension")?.file?.toPath() ?: return@start
                val output = if (extension == "json") ReportExporter().json(report) else ReportExporter().markdown(report)
                object : Task.Backgroundable(project, "Exporting redacted audit report", true) {
                    override fun run(indicator: ProgressIndicator) {
                        indicator.checkCanceled()
                        val temp = Files.createTempFile(destination.toAbsolutePath().parent, ".agent-guard-", ".tmp")
                        try {
                            Files.writeString(temp, output, Charsets.UTF_8); indicator.checkCanceled()
                            try { Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
                            catch (_: AtomicMoveNotSupportedException) { Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING) }
                        } finally { Files.deleteIfExists(temp) }
                    }
                    override fun onSuccess() { if (!project.isDisposed) AgentGuardUi.notify(project, "Redacted ${extension.uppercase()} report exported.") }
                    override fun onThrowable(error: Throwable) { if (!project.isDisposed) AgentGuardUi.notify(project, "Export failed. Choose a writable destination and try again.", true) }
                }.queue()
            }
        }
    }
}
