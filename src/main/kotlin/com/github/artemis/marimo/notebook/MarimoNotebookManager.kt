package com.github.artemis.marimo.notebook

import com.github.artemis.marimo.model.CellModel
import com.github.artemis.marimo.model.CellStatus
import com.github.artemis.marimo.model.NotebookModel
import com.intellij.openapi.components.Service
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import java.util.concurrent.ConcurrentHashMap

@Service(Service.Level.PROJECT)
class MarimoNotebookManager(private val project: Project) {
    private val notebooks = ConcurrentHashMap<String, NotebookModel>()

    fun openNotebook(file: VirtualFile): NotebookModel {
        val notebookUri = file.url
        notebooks[notebookUri]?.let { return it }
        val source = String(file.contentsToByteArray(), file.charset)
        val parsed = MarimoSourceSerializer.deserialize(source).ifEmpty {
            listOf(ParsedNotebookCell("cell-0", "_", com.github.artemis.marimo.model.CellLanguage.PYTHON, ""))
        }
        val cells = parsed.map { cell ->
            CellModel(
                id = cell.id,
                language = cell.language,
                document = EditorFactory.getInstance().createDocument(cell.code),
                stale = false,
                status = CellStatus.IDLE,
                outputs = mutableListOf(),
            )
        }.toMutableList()
        return NotebookModel(notebookUri, file, cells, version = 1).also {
            notebooks[notebookUri] = it
            MarimoDiagnosticsService.getInstance(project).activeNotebookUri = notebookUri
        }
    }

    fun findNotebook(file: VirtualFile): NotebookModel? = notebooks[file.url]

    fun closeNotebook(file: VirtualFile) {
        notebooks.remove(file.url)
    }

    fun currentNotebook(): NotebookModel? = notebooks.values.firstOrNull()

    fun sourceText(model: NotebookModel): String {
        val parsed = model.cells.mapIndexed { index, cell ->
            ParsedNotebookCell(
                id = cell.id,
                functionName = if (cell.id.startsWith("cell-")) "_" else cell.id,
                language = cell.language,
                code = cell.document.text,
            )
        }
        return MarimoSourceSerializer.serialize(parsed)
    }

    fun backingDocument(model: NotebookModel) =
        FileDocumentManager.getInstance().getDocument(model.sourceFile)

    companion object {
        fun getInstance(project: Project): MarimoNotebookManager =
            project.getService(MarimoNotebookManager::class.java)
    }
}
