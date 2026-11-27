package com.xiatree.agentguard.ide

import com.intellij.codeInspection.*
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import com.xiatree.agentguard.engine.SecretAndMcpScanner
import com.xiatree.agentguard.model.*

class AgentGuardInspection : LocalInspectionTool() {
    override fun checkFile(file: PsiFile, manager: InspectionManager, isOnTheFly: Boolean): Array<ProblemDescriptor>? {
        if (AgentFileKind.fromPath(file.virtualFile?.path ?: file.name) == null) return null
        val text = file.text
        if (text.isEmpty()) return null
        // Free inspection never reads another file; Pro settings are applied in the explicit background audit.
        return SecretAndMcpScanner().scan(file.name, text).take(200).map { f ->
            val range = TextRange(f.startOffset.coerceIn(0, text.length-1), f.endOffset.coerceIn(f.startOffset.coerceIn(0, text.length-1)+1, text.length))
            val fixes: Array<LocalQuickFix> = if (f.secret && !f.ruleId.equals("SECRET_BEARER")) arrayOf(RedactCredentialFix(f.ruleId)) else emptyArray()
            manager.createProblemDescriptor(file, range, f.message,
                if (f.severity == Severity.ERROR) ProblemHighlightType.GENERIC_ERROR else ProblemHighlightType.GENERIC_ERROR_OR_WARNING,
                isOnTheFly, *fixes)
        }.toTypedArray()
    }
    private class RedactCredentialFix(private val ruleId: String) : LocalQuickFix {
        override fun getFamilyName(): String = "Replace credential with environment reference"
        override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
            val file = descriptor.psiElement.containingFile ?: return
            val virtualFile = file.virtualFile ?: return
            val document = FileDocumentManager.getInstance().getDocument(virtualFile) ?: return
            val range = descriptor.textRangeInElement ?: return
            val start = range.startOffset; val end = range.endOffset
            if (start < 0 || end > document.textLength || start >= end) return
            // Re-scan before replacement so an edited/stale descriptor cannot erase unrelated text.
            val current = SecretAndMcpScanner().scan(file.name, document.text).firstOrNull { it.secret && it.ruleId == ruleId && it.startOffset == start && it.endOffset == end } ?: return
            document.replaceString(current.startOffset, current.endOffset, "${'$'}{AGENT_GUARD_SECRET}")
        }
    }
}
