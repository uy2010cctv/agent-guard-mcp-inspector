package com.xiatree.agentguard.ide

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.project.Project
import com.xiatree.agentguard.licensing.MarketplaceLicenseChecker

internal object AgentGuardUi {
    fun notify(project: Project, text: String, error: Boolean = false) {
        NotificationGroupManager.getInstance().getNotificationGroup("Agent Guard")
            .createNotification(text, if (error) NotificationType.WARNING else NotificationType.INFORMATION).notify(project)
    }
    fun requirePro(project: Project): Boolean {
        if (MarketplaceLicenseChecker.instance.tier().allowsPro) return true
        notify(project, "This feature needs Agent Guard Pro. Start the official trial or manage your license in the IDE registration dialog.")
        return false
    }
    fun manageLicense(event: AnActionEvent) {
        val manager = ActionManager.getInstance()
        val action = manager.getAction("RegisterPlugins") ?: manager.getAction("Register")
        if (action == null) { event.project?.let { notify(it, "Open Help → Register to manage Marketplace licenses.") }; return }
        val context = DataContext { id ->
            when (id) {
                "register.product-descriptor.code" -> MarketplaceLicenseChecker.PRODUCT_CODE
                "register.message" -> "Agent Guard Pro — official Marketplace license or trial"
                else -> event.dataContext.getData(id)
            }
        }
        action.actionPerformed(AnActionEvent.createFromDataContext(event.place, Presentation(), context))
    }
}
