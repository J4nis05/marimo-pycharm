package com.github.artemis.marimo.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.APP)
@State(name = "MarimoSettings", storages = [Storage("marimo.xml")])
class MarimoSettingsService : PersistentStateComponent<MarimoSettingsState> {
    private var state = MarimoSettingsState()

    override fun getState(): MarimoSettingsState = state

    override fun loadState(state: MarimoSettingsState) {
        this.state = state
    }

    fun update(newState: MarimoSettingsState) {
        state = newState
    }

    fun resolveLspCommand(): List<String> {
        state.lspCommand.takeIf { it.isNotEmpty() }?.let { return it }
        if (!state.disableUvIntegration && state.uvPath.isNotBlank()) {
            return listOf(state.uvPath, "tool", "run", "marimo-lsp")
        }
        return listOf("uvx", "marimo-lsp")
    }

    companion object {
        fun getInstance(): MarimoSettingsService =
            ApplicationManager.getApplication().getService(MarimoSettingsService::class.java)
    }
}
