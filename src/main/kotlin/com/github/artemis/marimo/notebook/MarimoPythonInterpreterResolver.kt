package com.github.artemis.marimo.notebook

import com.github.artemis.marimo.settings.MarimoSettingsService
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootManager

@Service(Service.Level.PROJECT)
class MarimoPythonInterpreterResolver(private val project: Project) {
    fun resolvePythonExecutable(): String {
        val settings = MarimoSettingsService.getInstance().state
        if (settings.pythonPathOverride.isNotBlank()) {
            return settings.pythonPathOverride
        }

        ProjectRootManager.getInstance(project).projectSdk?.homePath?.takeIf { it.isNotBlank() }?.let {
            return it
        }

        MarimoDiagnosticsService.getInstance(project).appendLog("No project Python SDK found; falling back to python3")
        return "python3"
    }

    companion object {
        fun getInstance(project: Project): MarimoPythonInterpreterResolver =
            project.getService(MarimoPythonInterpreterResolver::class.java)
    }
}
