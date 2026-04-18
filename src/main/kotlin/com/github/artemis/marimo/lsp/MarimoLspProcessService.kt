package com.github.artemis.marimo.lsp

import com.github.artemis.marimo.notebook.MarimoDiagnosticsService
import com.github.artemis.marimo.settings.MarimoSettingsService
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project

@Service(Service.Level.PROJECT)
class MarimoLspProcessService(private val project: Project) : Disposable {
    @Volatile
    private var current: MarimoLspClient? = null

    fun client(): MarimoLspClient =
        current ?: synchronized(this) {
            current ?: MarimoLspClient(
                project = project,
                command = MarimoSettingsService.getInstance().resolveLspCommand(),
                diagnostics = MarimoDiagnosticsService.getInstance(project),
                onStartFailure = ::notifyStartFailure,
            ).also { current = it }
        }

    fun restart() {
        val old = current
        current = null
        old?.dispose()
        client()
    }

    override fun dispose() {
        current?.dispose()
        current = null
    }

    private fun notifyStartFailure(message: String) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup("marimo")
            ?.createNotification("Unable to start marimo-lsp", message, NotificationType.ERROR)
            ?.addAction(com.intellij.notification.NotificationAction.createSimple("Open marimo settings") {
                ShowSettingsUtil.getInstance().showSettingsDialog(project, "marimo")
            })
            ?.addAction(com.intellij.notification.NotificationAction.createSimple("Retry") { restart() })
            ?.notify(project)
    }

    companion object {
        fun getInstance(project: Project): MarimoLspProcessService =
            project.getService(MarimoLspProcessService::class.java)
    }
}
