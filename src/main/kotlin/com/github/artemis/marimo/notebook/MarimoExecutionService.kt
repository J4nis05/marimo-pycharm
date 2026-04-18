package com.github.artemis.marimo.notebook

import com.github.artemis.marimo.lsp.MarimoApiPayload
import com.github.artemis.marimo.lsp.MarimoLspProcessService
import com.github.artemis.marimo.model.CellModel
import com.github.artemis.marimo.model.CellStatus
import com.github.artemis.marimo.model.NotebookModel
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Service(Service.Level.PROJECT)
class MarimoExecutionService(private val project: Project) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun runCell(model: NotebookModel, cell: CellModel) {
        runCells(model, listOf(cell))
    }

    fun runStaleCells(model: NotebookModel) {
        runCells(model, model.cells.filter { it.stale })
    }

    fun runAll(model: NotebookModel) {
        runCells(model, model.cells)
    }

    fun interrupt(model: NotebookModel) {
        scope.launch {
            MarimoLspProcessService.getInstance(project).client()
                .executeMarimoApi(MarimoApiPayload.interrupt(model.notebookUri))
        }
    }

    fun restartKernel(model: NotebookModel) {
        scope.launch {
            val lsp = MarimoLspProcessService.getInstance(project)
            lsp.client().executeMarimoApi(MarimoApiPayload.closeSession(model.notebookUri))
            lsp.restart()
        }
    }

    private fun runCells(model: NotebookModel, cells: List<CellModel>) {
        if (cells.isEmpty()) {
            return
        }
        cells.forEach { it.status = CellStatus.QUEUED }
        scope.launch {
            val executable = MarimoPythonInterpreterResolver.getInstance(project).resolvePythonExecutable()
            MarimoDiagnosticsService.getInstance(project).pythonExecutable = executable
            MarimoLspProcessService.getInstance(project).client()
                .executeMarimoApi(MarimoApiPayload.executeCells(model.notebookUri, executable, cells))
        }
    }

    companion object {
        fun getInstance(project: Project): MarimoExecutionService =
            project.getService(MarimoExecutionService::class.java)
    }
}
