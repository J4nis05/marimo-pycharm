package com.github.artemis.marimo.settings

import com.github.artemis.marimo.MarimoBundle
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import javax.swing.JComponent
import javax.swing.JPanel

class MarimoSettingsConfigurable : Configurable {
    private val service = MarimoSettingsService.getInstance()
    private val lspCommand = JBTextField()
    private val uvPath = JBTextField()
    private val pythonPathOverride = JBTextField()
    private val disableUvIntegration = JBCheckBox()
    private val autoOpen = JBCheckBox()
    private val rendererMode = ComboBox(RendererMode.entries.toTypedArray())
    private val logLevel = ComboBox(LogLevel.entries.toTypedArray())
    private var panel: JPanel? = null

    override fun getDisplayName(): String = MarimoBundle.message("settings.displayName")

    override fun createComponent(): JComponent {
        panel = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel(MarimoBundle.message("settings.lspCommand")), lspCommand, 1, false)
            .addLabeledComponent(JBLabel(MarimoBundle.message("settings.uvPath")), uvPath, 1, false)
            .addLabeledComponent(JBLabel(MarimoBundle.message("settings.pythonPathOverride")), pythonPathOverride, 1, false)
            .addLabeledComponent(JBLabel(MarimoBundle.message("settings.rendererMode")), rendererMode, 1, false)
            .addLabeledComponent(JBLabel(MarimoBundle.message("settings.logLevel")), logLevel, 1, false)
            .addLabeledComponent(JBLabel(MarimoBundle.message("settings.disableUvIntegration")), disableUvIntegration, 1, false)
            .addLabeledComponent(JBLabel(MarimoBundle.message("settings.autoOpen")), autoOpen, 1, false)
            .addComponentFillVertically(JPanel(), 0)
            .panel
        reset()
        return panel!!
    }

    override fun isModified(): Boolean {
        val state = service.state
        return splitCommand(lspCommand.text) != state.lspCommand ||
            uvPath.text != state.uvPath ||
            pythonPathOverride.text != state.pythonPathOverride ||
            disableUvIntegration.isSelected != state.disableUvIntegration ||
            autoOpen.isSelected != state.autoOpenMarimoFilesAsNotebook ||
            rendererMode.selectedItem != state.rendererMode ||
            logLevel.selectedItem != state.logLevel
    }

    override fun apply() {
        service.update(
            MarimoSettingsState(
                lspCommand = splitCommand(lspCommand.text),
                uvPath = uvPath.text.trim(),
                pythonPathOverride = pythonPathOverride.text.trim(),
                disableUvIntegration = disableUvIntegration.isSelected,
                rendererMode = rendererMode.selectedItem as RendererMode,
                autoOpenMarimoFilesAsNotebook = autoOpen.isSelected,
                logLevel = logLevel.selectedItem as LogLevel,
            ),
        )
    }

    override fun reset() {
        val state = service.state
        lspCommand.text = state.lspCommand.joinToString(" ")
        uvPath.text = state.uvPath
        pythonPathOverride.text = state.pythonPathOverride
        disableUvIntegration.isSelected = state.disableUvIntegration
        autoOpen.isSelected = state.autoOpenMarimoFilesAsNotebook
        rendererMode.selectedItem = state.rendererMode
        logLevel.selectedItem = state.logLevel
    }

    override fun disposeUIResources() {
        panel = null
    }

    private fun splitCommand(value: String): List<String> =
        value.trim().takeIf { it.isNotEmpty() }?.split(Regex("\\s+")).orEmpty()
}
