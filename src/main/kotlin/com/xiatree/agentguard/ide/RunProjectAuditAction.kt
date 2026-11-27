package com.xiatree.agentguard.ide

import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.wm.ToolWindowManager

class RunProjectAuditAction : AnAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT
    override fun update(event: AnActionEvent) { event.presentation.isEnabledAndVisible = event.project != null }
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        ToolWindowManager.getInstance(project).getToolWindow("Agent Guard")?.show()
        AgentGuardProjectService.getInstance(project).start { report ->
            AgentGuardToolWindowFactory.refresh(project, report)
            AgentGuardUi.notify(project, "${report.files.size} configuration files discovered; ${report.findings.size} findings in ${report.scope}.")
        }
    }
}
