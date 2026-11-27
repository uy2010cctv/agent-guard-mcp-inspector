package com.xiatree.agentguard.ide

import com.intellij.openapi.actionSystem.*

class ManageLicenseAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) { AgentGuardUi.manageLicense(event) }
}
