package com.xiatree.agentguard.ide

import com.intellij.openapi.options.Configurable
import com.xiatree.agentguard.licensing.MarketplaceLicenseChecker
import java.awt.BorderLayout
import javax.swing.*

class AgentGuardConfigurable : Configurable {
    private var budget: JSpinner? = null
    private var terms: JTextArea? = null
    private val ruleToggles = linkedMapOf<String, JCheckBox>()
    override fun getDisplayName(): String = "Agent Guard"
    override fun createComponent(): JComponent {
        val pro = MarketplaceLicenseChecker.instance.tier().allowsPro
        val settings = AgentGuardSettings.getInstance().getState()
        val spinner = JSpinner(SpinnerNumberModel(settings.tokenBudget, 100, 2_000_000, 100)).apply { isEnabled = pro; accessibleContext.accessibleName = "Token warning budget" }
        val editor = JTextArea(settings.sensitiveTerms.joinToString("\n"), 10, 40).apply { isEnabled = pro; accessibleContext.accessibleName = "Sensitive terms, one literal term per line" }
        budget = spinner; terms = editor
        val panel = JPanel(BorderLayout(0, 12))
        val top = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(JLabel(if (pro) "Pro rules and token alerts" else "Pro settings require a Marketplace license or trial."))
            add(JLabel("Token warning threshold (estimated tokens per file and repository)")); add(spinner)
            add(JLabel("Sensitive terms — literal matches, one per line; do not paste actual credentials"))
        }
        val rulePanel = JPanel(java.awt.GridLayout(0, 2, 8, 4))
        com.xiatree.agentguard.engine.SecretAndMcpScanner.configurableRuleIds().forEach { id ->
            val toggle = JCheckBox(id, id !in settings.disabledRuleIds).apply { isEnabled = pro }
            ruleToggles[id] = toggle; rulePanel.add(toggle)
        }
        val body = JPanel(BorderLayout(0, 12)).apply {
            add(JScrollPane(editor), BorderLayout.NORTH)
            add(rulePanel, BorderLayout.CENTER)
        }
        panel.add(top, BorderLayout.NORTH); panel.add(JScrollPane(body), BorderLayout.CENTER)
        panel.border = com.intellij.util.ui.JBUI.Borders.empty(16)
        return panel
    }
    override fun isModified(): Boolean {
        val s = AgentGuardSettings.getInstance().getState()
        return budget?.value != s.tokenBudget || readTerms() != s.sensitiveTerms || disabledRules() != s.disabledRuleIds
    }
    private fun readTerms(): MutableList<String> = terms?.text.orEmpty().lineSequence().map { it.trim() }.filter { it.isNotBlank() }.distinct().take(100).map { it.take(200) }.toMutableList()
    private fun disabledRules(): MutableList<String> = ruleToggles.filterValues { !it.isSelected }.keys.toMutableList()
    override fun apply() {
        if (!MarketplaceLicenseChecker.instance.tier().allowsPro) return
        AgentGuardSettings.getInstance().loadState(AgentGuardSettings.SettingsState().apply {
            tokenBudget = (budget?.value as? Int ?: 32_000).coerceIn(100, 2_000_000)
            sensitiveTerms = readTerms()
            disabledRuleIds = disabledRules()
        })
    }
    override fun reset() {
        val s = AgentGuardSettings.getInstance().getState()
        budget?.value = s.tokenBudget; terms?.text = s.sensitiveTerms.joinToString("\n")
        ruleToggles.forEach { (id, toggle) -> toggle.isSelected = id !in s.disabledRuleIds }
    }
    override fun disposeUIResources() { budget = null; terms = null; ruleToggles.clear() }
}
