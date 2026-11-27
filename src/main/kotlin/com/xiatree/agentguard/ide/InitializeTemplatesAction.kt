package com.xiatree.agentguard.ide

import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil

class InitializeTemplatesAction : AnAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT
    override fun update(event: AnActionEvent) { event.presentation.isEnabledAndVisible = event.project != null }
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        if (!AgentGuardUi.requirePro(project)) return
        val root = project.basePath?.let { LocalFileSystem.getInstance().findFileByPath(it) } ?: return
        val templates = linkedMapOf("AGENTS.md" to "AGENTS.md", ".mcp.json" to "mcp.json", ".cursor/rules/security.mdc" to "security.mdc")
        var created = 0
        try {
            val contents = templates.mapValues { (_, resource) -> checkNotNull(javaClass.getResourceAsStream("/templates/$resource")).bufferedReader().use { it.readText() } }
            WriteCommandAction.runWriteCommandAction(project, "Initialize Agent Guard templates", null, Runnable {
                contents.forEach { (path, text) ->
                    if (root.findFileByRelativePath(path) == null) {
                        val parent = if ('/' in path) VfsUtil.createDirectoryIfMissing(root, path.substringBeforeLast('/')) else root
                        val file = parent.createChildData(this, path.substringAfterLast('/'))
                        VfsUtil.saveText(file, text); created++
                    }
                }
            })
            AgentGuardUi.notify(project, "Created $created safety templates. Existing files were preserved. Review instructions before enabling an Agent.")
        } catch (_: Exception) { AgentGuardUi.notify(project, "Template initialization stopped after $created files. Check directory permissions.", true) }
    }
}
