package com.xiatree.agentguard.ide

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.*

@Service(Service.Level.APP)
@State(name = "AgentGuardSettings", storages = [Storage("agentGuard.xml")])
class AgentGuardSettings : PersistentStateComponent<AgentGuardSettings.SettingsState> {
    class SettingsState {
        var tokenBudget: Int = 32_000
        var sensitiveTerms: MutableList<String> = mutableListOf()
        var disabledRuleIds: MutableList<String> = mutableListOf()
    }
    private var settings = SettingsState()
    override fun getState(): SettingsState = settings
    override fun loadState(state: SettingsState) {
        settings = SettingsState().apply {
            tokenBudget = state.tokenBudget.coerceIn(100, 2_000_000)
            disabledRuleIds = state.disabledRuleIds.filter { it in com.xiatree.agentguard.engine.SecretAndMcpScanner.configurableRuleIds() }.distinct().toMutableList()
            sensitiveTerms = state.sensitiveTerms.filter { it.isNotBlank() }.take(100).map { it.take(200) }.toMutableList()
        }
    }
    companion object {
        fun getInstance(): AgentGuardSettings = ApplicationManager.getApplication().getService(AgentGuardSettings::class.java)
    }
}
