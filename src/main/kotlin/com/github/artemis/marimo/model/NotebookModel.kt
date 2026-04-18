package com.github.artemis.marimo.model

import com.intellij.openapi.editor.Document
import com.intellij.openapi.vfs.VirtualFile
import kotlinx.serialization.json.JsonElement

data class NotebookModel(
    val notebookUri: String,
    val sourceFile: VirtualFile,
    val cells: MutableList<CellModel>,
    var version: Int,
)

data class CellModel(
    val id: String,
    val language: CellLanguage,
    val document: Document,
    var stale: Boolean,
    var status: CellStatus,
    val outputs: MutableList<OutputModel>,
)

enum class CellLanguage { PYTHON, SQL, MARKDOWN }

enum class CellStatus { IDLE, QUEUED, RUNNING, ERROR }

data class OutputModel(
    val cellId: String,
    val mimeType: String,
    val data: JsonElement,
    val transient: Boolean = true,
)
