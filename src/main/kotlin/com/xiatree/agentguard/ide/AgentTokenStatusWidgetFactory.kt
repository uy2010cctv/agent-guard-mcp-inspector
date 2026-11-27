package com.xiatree.agentguard.ide

import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileEditor.*
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.*
import com.intellij.util.Alarm
import com.intellij.util.Consumer
import com.xiatree.agentguard.engine.*
import com.xiatree.agentguard.model.AgentFileKind
import java.awt.event.MouseEvent
import java.util.concurrent.atomic.AtomicLong

class AgentTokenStatusWidgetFactory : StatusBarWidgetFactory {
    override fun getId(): String = WIDGET_ID
    override fun getDisplayName(): String = "Agent Guard token estimate"
    override fun isAvailable(project: Project): Boolean = !project.isDisposed
    override fun createWidget(project: Project): StatusBarWidget = TokenWidget(project)
    override fun disposeWidget(widget: StatusBarWidget) { Disposer.dispose(widget) }
    override fun canBeEnabledOn(statusBar: StatusBar): Boolean = true
    private class TokenWidget(private val project: Project) : StatusBarWidget, StatusBarWidget.TextPresentation {
        private var bar: StatusBar? = null
        @Volatile private var selected: VirtualFile? = null
        @Volatile private var label = "Agent Guard"
        private val generation = AtomicLong()
        private val alarm = Alarm(Alarm.ThreadToUse.POOLED_THREAD, this)
        override fun ID(): String = WIDGET_ID
        override fun getPresentation(type: StatusBarWidget.PlatformType): StatusBarWidget.WidgetPresentation = this
        override fun getText(): String = label
        override fun getAlignment(): Float = 0.5f
        override fun getTooltipText(): String = "Weighted token estimate and single-file security findings. Click to open Agent Guard."
        override fun getClickConsumer(): Consumer<MouseEvent> = Consumer { ToolWindowManager.getInstance(project).getToolWindow("Agent Guard")?.show() }
        override fun install(statusBar: StatusBar) {
            bar = statusBar
            project.messageBus.connect(this).subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER, object : FileEditorManagerListener {
                override fun selectionChanged(event: FileEditorManagerEvent) { select(event.newFile) }
            })
            EditorFactory.getInstance().eventMulticaster.addDocumentListener(object : DocumentListener {
                override fun documentChanged(event: DocumentEvent) {
                    if (FileDocumentManager.getInstance().getFile(event.document) == selected) schedule()
                }
            }, this)
            select(FileEditorManager.getInstance(project).selectedFiles.firstOrNull())
        }
        private fun select(file: VirtualFile?) { selected = file; schedule() }
        private fun schedule() {
            alarm.cancelAllRequests()
            val request = generation.incrementAndGet()
            val file = selected
            if (file == null || AgentFileKind.fromPath(file.path) == null) {
                label = "Agent Guard"; bar?.updateWidget(WIDGET_ID); return
            }
            alarm.addRequest({
                if (project.isDisposed || !file.isValid) return@addRequest
                val text = ReadAction.compute<String?, RuntimeException> { FileDocumentManager.getInstance().getCachedDocument(file)?.text }
                val next = when {
                    text == null -> "Agent: awaiting editor"
                    text.length > SecretAndMcpScanner.MAX_CHARS -> "Agent: size limit"
                    else -> {
                        val tokens = TokenBudgetAnalyzer().estimate(text).estimatedTokens
                        val count = SecretAndMcpScanner().scan(file.path, text).size
                        "Agent: ~$tokens tokens · $count findings"
                    }
                }
                ApplicationManager.getApplication().invokeLater {
                    if (!project.isDisposed && request == generation.get()) { label = next; bar?.updateWidget(WIDGET_ID) }
                }
            }, 400)
        }
        override fun dispose() { generation.incrementAndGet(); bar = null; selected = null }
    }
    companion object { const val WIDGET_ID = "AgentGuardTokens" }
}
