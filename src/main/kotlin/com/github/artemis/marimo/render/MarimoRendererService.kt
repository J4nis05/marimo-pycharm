package com.github.artemis.marimo.render

import com.github.artemis.marimo.model.OutputModel
import com.github.artemis.marimo.settings.MarimoSettingsService
import com.github.artemis.marimo.settings.RendererMode
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import javax.swing.JComponent

@Service(Service.Level.PROJECT)
class MarimoRendererService(private val project: Project) {
    fun createOutputComponent(output: OutputModel, notebookUri: String): JComponent =
        OutputPanel(project, notebookUri).also { it.render(output) }

    fun prefersJcef(): Boolean =
        MarimoSettingsService.getInstance().state.rendererMode == RendererMode.JCEF

    companion object {
        fun getInstance(project: Project): MarimoRendererService =
            project.getService(MarimoRendererService::class.java)
    }
}
