package com.github.artemis.marimo.notebook

import com.github.artemis.marimo.settings.MarimoSettingsService
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.CopyOnWriteArrayList

@Service(Service.Level.PROJECT)
class MarimoDiagnosticsService(private val project: Project) : OperationSink {
    private val stderr = RingBuffer(200)
    private val protocolErrors = RingBuffer(100)
    private val operations = RingBuffer(300)
    private val listeners = CopyOnWriteArrayList<DiagnosticsListener>()

    @Volatile
    var lspServerVersion: String = "unknown"

    @Volatile
    var pythonExecutable: String = "unknown"

    @Volatile
    var activeNotebookUri: String = ""

    fun appendStderr(line: String) {
        stderr.add(line)
        notifyListeners()
    }

    fun appendProtocolError(line: String) {
        protocolErrors.add(line)
        notifyListeners()
    }

    fun appendLog(line: String) {
        operations.add(line)
        notifyListeners()
    }

    fun snapshot(): DiagnosticsSnapshot =
        DiagnosticsSnapshot(
            resolvedLspCommand = MarimoSettingsService.getInstance().resolveLspCommand().joinToString(" "),
            lspServerVersion = lspServerVersion,
            pythonExecutable = pythonExecutable,
            activeNotebookUri = activeNotebookUri,
            stderrLines = stderr.snapshot(),
            protocolErrors = protocolErrors.snapshot(),
            recentOperations = operations.snapshot(),
        )

    fun addListener(listener: DiagnosticsListener) {
        listeners += listener
    }

    fun removeListener(listener: DiagnosticsListener) {
        listeners -= listener
    }

    override fun onCellOperation(operation: JsonObject) {
        appendLog("cell-op ${operation.keys}")
    }

    override fun onVariables(operation: JsonObject) {
        appendLog("variables")
    }

    override fun onDatasource(operation: JsonObject) {
        appendLog("datasource ${operation["op"]}")
    }

    override fun onPackage(operation: JsonObject) {
        appendLog("package ${operation["op"]}")
    }

    override fun onInterrupted(operation: JsonObject) {
        appendLog("interrupted")
    }

    override fun onAlert(operation: JsonObject) {
        appendLog("alert ${operation["title"] ?: operation["message"] ?: ""}")
    }

    private fun notifyListeners() {
        listeners.forEach { it.changed(snapshot()) }
    }

    companion object {
        fun getInstance(project: Project): MarimoDiagnosticsService =
            project.getService(MarimoDiagnosticsService::class.java)
    }
}

data class DiagnosticsSnapshot(
    val resolvedLspCommand: String,
    val lspServerVersion: String,
    val pythonExecutable: String,
    val activeNotebookUri: String,
    val stderrLines: List<String>,
    val protocolErrors: List<String>,
    val recentOperations: List<String>,
)

fun interface DiagnosticsListener {
    fun changed(snapshot: DiagnosticsSnapshot)
}

private class RingBuffer(private val limit: Int) {
    private val values = ArrayDeque<String>()

    @Synchronized
    fun add(value: String) {
        values += value
        while (values.size > limit) {
            values.removeFirst()
        }
    }

    @Synchronized
    fun snapshot(): List<String> = values.toList()
}
