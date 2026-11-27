package com.xiatree.agentguard.ide

import com.intellij.ide.DataManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.content.ContentFactory
import com.intellij.util.ui.JBUI
import com.xiatree.agentguard.engine.ReportExporter
import com.xiatree.agentguard.model.*
import java.awt.BorderLayout
import java.awt.event.*
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel

class AgentGuardToolWindowFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = GuardPanel(project)
        project.putUserData(PANEL_KEY, panel)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        content.setDisposer(panel); toolWindow.contentManager.addContent(content)
        AgentGuardProjectService.getInstance(project).latest?.let { panel.render(it) }
        panel.scan()
    }
    private data class FileItem(val path: String, val tokens: Int) { override fun toString(): String = "${path.substringAfterLast('/')}  ·  ~$tokens tokens" }
    private class GuardPanel(private val project: Project) : JPanel(BorderLayout(0, 8)), Disposable {
        private var disposed = false
        private val summary = JLabel("Discover Agent configurations to begin")
        private val progress = JProgressBar(0, 100)
        private val tree = JTree(DefaultMutableTreeNode("Agent configurations"))
        private val listModel = DefaultListModel<Finding>()
        private val findings = JBList(listModel)
        private val notes = JTextArea(3, 20)
        private val scanButton = JButton("Scan")
        init {
            border = JBUI.Borders.empty(10)
            val toolbar = JPanel(java.awt.GridLayout(0, 3, 6, 6))
            fun button(title: String, hint: String, action: () -> Unit): JButton = JButton(title).apply {
                toolTipText = hint; accessibleContext.accessibleName = title; addActionListener { action() }; toolbar.add(this)
            }
            scanButton.toolTipText = "Free scans the selected file; Pro audits the repository"; scanButton.addActionListener { scan() }; toolbar.add(scanButton)
            button("Markdown", "Export a fresh redacted report · Pro") { ExportAuditReportAction.export(project, "md") }
            button("JSON", "Export a fresh structured report · Pro") { ExportAuditReportAction.export(project, "json") }
            button("Rules", "Configure Pro sensitive terms and token budget") { ShowSettingsUtil.getInstance().showSettingsDialog(project, AgentGuardConfigurable::class.java) }
            button("Templates", "Initialize missing configuration files · Pro") {
                InitializeTemplatesAction().actionPerformed(AnActionEvent.createFromDataContext("AgentGuard", Presentation(), DataManager.getInstance().getDataContext(this)))
            }
            button("License", "Start an official trial or manage a subscription") {
                AgentGuardUi.manageLicense(AnActionEvent.createFromDataContext("AgentGuard", Presentation(), DataManager.getInstance().getDataContext(this)))
            }
            val header = JPanel(BorderLayout(0, 8)).apply { add(toolbar, BorderLayout.NORTH); add(summary, BorderLayout.CENTER); add(progress, BorderLayout.SOUTH) }
            add(header, BorderLayout.NORTH)
            summary.putClientProperty("html.disable", true)
            progress.isStringPainted = true; progress.string = "Estimated token inventory"
            tree.isRootVisible = false; tree.showsRootHandles = true; tree.accessibleContext.accessibleName = "Agent and MCP configuration files"
            tree.cellRenderer = object : javax.swing.tree.DefaultTreeCellRenderer() {
                override fun getTreeCellRendererComponent(t: JTree, value: Any, selected: Boolean, expanded: Boolean, leaf: Boolean, row: Int, hasFocus: Boolean): java.awt.Component {
                    val component = super.getTreeCellRendererComponent(t, value, selected, expanded, leaf, row, hasFocus)
                    putClientProperty("html.disable", true); return component
                }
            }
            findings.accessibleContext.accessibleName = "Security and configuration findings"
            findings.emptyText.text = "Scan a configuration to see findings"
            findings.cellRenderer = object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): java.awt.Component {
                    val component = super.getListCellRendererComponent(list, value, index, selected, focus)
                    putClientProperty("html.disable", true)
                    if (value is Finding) { text = "${value.severity} · ${value.ruleId} · ${ReportExporter().redact(value.filePath)}:${value.line}"; toolTipText = value.message }
                    border = JBUI.Borders.empty(6); return component
                }
            }
            val split = JSplitPane(JSplitPane.VERTICAL_SPLIT, JBScrollPane(tree), JBScrollPane(findings))
            split.resizeWeight = 0.5; split.border = JBUI.Borders.empty()
            add(split, BorderLayout.CENTER)
            notes.isEditable = false; notes.lineWrap = true; notes.wrapStyleWord = true; notes.isOpaque = false
            notes.accessibleContext.accessibleName = "Audit scope and limits"; add(JBScrollPane(notes), BorderLayout.SOUTH)
            fun openSelectedFile() {
                val item = (tree.lastSelectedPathComponent as? DefaultMutableTreeNode)?.userObject as? FileItem ?: return
                navigate(item.path, 1, 1)
            }
            fun openFinding() { findings.selectedValue?.let { navigate(it.filePath, it.line, it.column) } }
            tree.addMouseListener(object : MouseAdapter() { override fun mouseClicked(e: MouseEvent) { if (e.clickCount == 2) openSelectedFile() } })
            findings.addMouseListener(object : MouseAdapter() { override fun mouseClicked(e: MouseEvent) { if (e.clickCount == 2) openFinding() } })
            tree.addKeyListener(object : KeyAdapter() { override fun keyPressed(e: KeyEvent) { if (e.keyCode == KeyEvent.VK_ENTER) openSelectedFile() } })
            findings.addKeyListener(object : KeyAdapter() { override fun keyPressed(e: KeyEvent) { if (e.keyCode == KeyEvent.VK_ENTER) openFinding() } })
        }
        private fun navigate(path: String, line: Int, column: Int) {
            val base = project.basePath ?: return
            LocalFileSystem.getInstance().findFileByPath("$base/$path")?.let { OpenFileDescriptor(project, it, (line-1).coerceAtLeast(0), (column-1).coerceAtLeast(0)).navigate(true) }
        }
        fun scan() {
            summary.text = "Scanning…"; progress.isIndeterminate = true
            AgentGuardProjectService.getInstance(project).start(onAbort = {
                if (!disposed) { progress.isIndeterminate = false; summary.text = "Audit stopped"; notes.text = "The audit did not complete. Scan again when ready." }
            }) { if (!disposed) render(it) }
        }
        fun render(report: AuditReport) {
            if (disposed) return
            progress.isIndeterminate = false
            val budget = AgentGuardSettings.getInstance().getState().tokenBudget
            progress.value = ((report.totalTokens * 100 / budget).coerceAtMost(100)).toInt()
            progress.string = "~${report.totalTokens} estimated tokens · ${if (report.tier.allowsPro) "budget $budget" else "Free inventory"}"
            summary.text = "${report.tier} · ${report.files.size} files · ${report.findings.size} findings${if (!report.complete) " · Partial audit" else ""}"
            val root = DefaultMutableTreeNode("Agent configurations")
            val directories = mutableMapOf("" to root)
            report.files.toSortedMap().forEach { (path, estimate) ->
                var parent = root; var accumulated = ""
                val parts = path.split('/')
                for (part in parts.dropLast(1)) {
                    accumulated = if (accumulated.isEmpty()) part else "$accumulated/$part"
                    val existing = directories[accumulated]
                    if (existing != null) parent = existing
                    else { val dir = DefaultMutableTreeNode(part); parent.add(dir); directories[accumulated] = dir; parent = dir }
                }
                parent.add(DefaultMutableTreeNode(FileItem(path, estimate.estimatedTokens)))
            }
            tree.model = DefaultTreeModel(root)
            for (row in 0 until tree.rowCount) tree.expandRow(row)
            listModel.clear(); report.findings.forEach { listModel.addElement(it) }
            findings.emptyText.text = if (report.files.isEmpty()) "No Agent/MCP files found. Initialize templates with Pro, or add AGENTS.md." else "No findings in this scan's scope"
            notes.text = report.notes.joinToString("\n").ifEmpty { "Double-click or press Enter to navigate. Estimated tokens vary by model." }
        }
        override fun dispose() { disposed = true; if (project.getUserData(PANEL_KEY) === this) project.putUserData(PANEL_KEY, null) }
    }
    companion object {
        private val PANEL_KEY = Key.create<GuardPanel>("agent.guard.panel")
        fun refresh(project: Project, report: AuditReport) { project.getUserData(PANEL_KEY)?.render(report) }
    }
}
