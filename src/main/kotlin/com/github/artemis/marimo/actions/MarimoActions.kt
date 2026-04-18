package com.github.artemis.marimo.actions

import com.github.artemis.marimo.editor.MarimoFileEditorProvider
import com.github.artemis.marimo.lsp.MarimoApiPayload
import com.github.artemis.marimo.lsp.MarimoLspProcessService
import com.github.artemis.marimo.model.CellModel
import com.github.artemis.marimo.model.CellStatus
import com.github.artemis.marimo.model.NotebookModel
import com.github.artemis.marimo.notebook.MarimoExecutionService
import com.github.artemis.marimo.notebook.MarimoNotebookManager
import com.github.artemis.marimo.notebook.MarimoPythonInterpreterResolver
import com.intellij.ide.BrowserUtil
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path

abstract class MarimoNotebookAction(text: String? = null) : DumbAwareAction(text) {
    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    protected fun notebook(event: AnActionEvent): Pair<Project, NotebookModel>? {
        val project = event.project ?: return null
        val manager = MarimoNotebookManager.getInstance(project)
        val file = event.getData(CommonDataKeys.VIRTUAL_FILE)
        val model = file?.let { manager.findNotebook(it) } ?: manager.currentNotebook()
        return model?.let { project to it }
    }

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabled = event.project != null
    }
}

class NewNotebookAction : DumbAwareAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val base = project.basePath ?: return
        val name = Messages.showInputDialog(project, "Notebook file name", "New marimo Notebook", null, "notebook.py", null)
            ?.takeIf { it.isNotBlank() } ?: return
        val path = Path.of(base).resolve(name)
        val source = """
            |import marimo
            |
            |__generated_with = "0.1.0"
            |app = marimo.App()
            |
            |@app.cell
            |def _():
            |    return
            |
            |if __name__ == "__main__":
            |    app.run()
            |
        """.trimMargin()
        ApplicationManager.getApplication().executeOnPooledThread {
            Files.createDirectories(path.parent)
            Files.writeString(path, source)
            ApplicationManager.getApplication().invokeLater {
                LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path)?.let { file ->
                    file.putUserData(MarimoFileEditorProvider.FORCE_OPEN_AS_NOTEBOOK, true)
                    FileEditorManager.getInstance(project).openFile(file, true)
                }
            }
        }
    }
}

class OpenAsNotebookAction : DumbAwareAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val file = event.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        file.putUserData(MarimoFileEditorProvider.FORCE_OPEN_AS_NOTEBOOK, true)
        val manager = FileEditorManager.getInstance(project)
        manager.closeFile(file)
        manager.openFile(file, true)
    }

    override fun update(event: AnActionEvent) {
        val file = event.getData(CommonDataKeys.VIRTUAL_FILE)
        event.presentation.isEnabledAndVisible = event.project != null && file?.extension == "py"
    }
}

class RunCellAction : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val (project, model) = notebook(event) ?: return
        val cell = model.cells.firstOrNull { it.stale } ?: model.cells.firstOrNull() ?: return
        MarimoExecutionService.getInstance(project).runCell(model, cell)
    }
}

class RunStaleCellsAction : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val (project, model) = notebook(event) ?: return
        MarimoExecutionService.getInstance(project).runStaleCells(model)
    }
}

class RunAllAction : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val (project, model) = notebook(event) ?: return
        MarimoExecutionService.getInstance(project).runAll(model)
    }
}

class InterruptAction : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val (project, model) = notebook(event) ?: return
        MarimoExecutionService.getInstance(project).interrupt(model)
    }
}

class RestartKernelAction : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val (project, model) = notebook(event) ?: return
        MarimoExecutionService.getInstance(project).restartKernel(model)
    }
}

class CreateSetupCellAction : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val (_, model) = notebook(event) ?: return
        model.cells.add(
            0,
            CellModel(
                id = "setup",
                language = com.github.artemis.marimo.model.CellLanguage.PYTHON,
                document = EditorFactory.getInstance().createDocument("import marimo as mo"),
                stale = true,
                status = CellStatus.IDLE,
                outputs = mutableListOf(),
            ),
        )
    }
}

class ConvertToMarimoAction : DumbAwareAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val file = event.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val target = file.parent?.findChild("${file.nameWithoutExtension}_mo.py")
        if (target != null) {
            FileEditorManager.getInstance(project).openFile(target, true)
            return
        }
        WriteCommandAction.runWriteCommandAction(project, Runnable {
            val converted = file.parent.createChildData(this, "${file.nameWithoutExtension}_mo.py")
            converted.setBinaryContent(
                """
                |import marimo
                |
                |app = marimo.App()
                |
                |@app.cell
                |def _():
                |    return
                |
                |if __name__ == "__main__":
                |    app.run()
                |
                """.trimMargin().toByteArray(),
            )
            FileEditorManager.getInstance(project).openFile(converted, true)
        })
    }
}

class ExportHtmlAction : ExportAction("html")
class ExportIpynbAction : ExportAction("ipynb")

abstract class ExportAction(private val extension: String) : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val (project, model) = notebook(event) ?: return
        val defaultPath = Path.of(project.basePath ?: ".").resolve("${model.sourceFile.nameWithoutExtension}.$extension").toString()
        val target = Messages.showInputDialog(project, "Export target", "Export marimo Notebook", null, defaultPath, null)
            ?.takeIf { it.isNotBlank() } ?: return
        scope.launch {
            val executable = MarimoPythonInterpreterResolver.getInstance(project).resolvePythonExecutable()
            val params = if (extension == "html") {
                MarimoApiPayload.exportHtml(model.notebookUri, executable)
            } else {
                MarimoApiPayload.exportIpynb(model.notebookUri, executable)
            }
            val result = MarimoLspProcessService.getInstance(project).client().executeMarimoApi(params)
            val text = result?.jsonPrimitive?.contentOrNull ?: result?.toString().orEmpty()
            Files.writeString(Path.of(target), text)
            notify(project, "Exported marimo notebook to $target", NotificationType.INFORMATION)
        }
    }
}

class ShowDiagnosticsAction : DumbAwareAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        com.intellij.openapi.wm.ToolWindowManager.getInstance(project).getToolWindow("marimo")?.activate(null)
    }
}

class RestartLspAction : MarimoNotebookAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        MarimoLspProcessService.getInstance(project).restart()
        notify(project, "Restarted marimo-lsp", NotificationType.INFORMATION)
    }
}

class OpenDocumentationAction : DumbAwareAction() {
    override fun actionPerformed(event: AnActionEvent) {
        BrowserUtil.browse("https://docs.marimo.io/")
    }
}

private fun notify(project: Project, content: String, type: NotificationType) {
    NotificationGroupManager.getInstance()
        .getNotificationGroup("marimo")
        ?.createNotification("marimo", content, type)
        ?.notify(project)
}
