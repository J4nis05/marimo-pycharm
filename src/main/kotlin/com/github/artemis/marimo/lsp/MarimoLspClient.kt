package com.github.artemis.marimo.lsp

import com.github.artemis.marimo.notebook.MarimoDiagnosticsService
import com.github.artemis.marimo.notebook.MarimoOperationRouter
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class MarimoLspClient(
    private val project: Project,
    private val command: List<String>,
    private val diagnostics: MarimoDiagnosticsService,
    private val onStartFailure: (String) -> Unit,
) : Disposable {
    private val logger = Logger.getInstance(MarimoLspClient::class.java)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requestIds = AtomicLong(1)
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<JsonElement?>>()
    private val writeMutex = Mutex()
    private val operationRouter = MarimoOperationRouter(diagnostics)

    @Volatile
    private var process: Process? = null

    @Volatile
    private var output: BufferedOutputStream? = null

    @Volatile
    private var initialized = false

    suspend fun executeMarimoApi(params: JsonObject): JsonElement? {
        ensureStarted()
        return request("workspace/executeCommand", params)
    }

    suspend fun didOpenNotebook(notebookUri: String, cells: List<NotebookCellPayload>) {
        ensureStarted()
        notify(
            "notebookDocument/didOpen",
            buildJsonObject {
                put("notebookDocument", notebookDocument(notebookUri, version = 1))
                put("cellTextDocuments", buildJsonArray { cells.forEach { add(it.textDocument()) } })
            },
        )
    }

    suspend fun didChangeNotebook(notebookUri: String, version: Int, cells: List<NotebookCellPayload>) {
        ensureStarted()
        notify(
            "notebookDocument/didChange",
            buildJsonObject {
                put("notebookDocument", notebookDocument(notebookUri, version))
                put(
                    "change",
                    buildJsonObject {
                        put("cells", buildJsonObject {
                            put("structure", buildJsonObject {
                                put("array", buildJsonObject {
                                    put("start", 0)
                                    put("deleteCount", cells.size)
                                    put("cells", buildJsonArray { cells.forEach { add(it.notebookCell()) } })
                                })
                            })
                            put("textContent", buildJsonArray {
                                cells.forEach { cell ->
                                    add(
                                        buildJsonObject {
                                            put("document", buildJsonObject {
                                                put("uri", cell.uri)
                                                put("version", version)
                                            })
                                            put("changes", buildJsonArray {
                                                add(buildJsonObject { put("text", cell.text) })
                                            })
                                        },
                                    )
                                }
                            })
                        })
                    },
                )
            },
        )
    }

    suspend fun didSaveNotebook(notebookUri: String) {
        ensureStarted()
        notify("notebookDocument/didSave", buildJsonObject { put("notebookDocument", notebookDocument(notebookUri, null)) })
    }

    suspend fun didCloseNotebook(notebookUri: String) {
        ensureStarted()
        notify("notebookDocument/didClose", buildJsonObject { put("notebookDocument", notebookDocument(notebookUri, null)) })
    }

    private suspend fun ensureStarted() {
        if (initialized) {
            return
        }
        synchronized(this) {
            if (process != null) {
                return@synchronized
            }
            try {
                val proc = ProcessBuilder(command)
                    .redirectInput(ProcessBuilder.Redirect.PIPE)
                    .redirectOutput(ProcessBuilder.Redirect.PIPE)
                    .redirectError(ProcessBuilder.Redirect.PIPE)
                    .start()
                process = proc
                output = BufferedOutputStream(proc.outputStream)
                scope.launch { readStdout(BufferedInputStream(proc.inputStream)) }
                scope.launch { readStderr(proc.errorStream) }
            } catch (t: Throwable) {
                val summary = "${command.joinToString(" ")}: ${t.message}"
                diagnostics.appendProtocolError(summary)
                onStartFailure(summary)
                throw t
            }
        }

        val result = request("initialize", initializeParams())
        diagnostics.lspServerVersion = result?.jsonObject?.get("serverInfo")?.jsonObject?.get("version")
            ?.jsonPrimitive?.contentOrNull ?: "unknown"
        notify("initialized", buildJsonObject { })
        initialized = true
    }

    private fun initializeParams(): JsonObject =
        buildJsonObject {
            put("processId", ProcessHandle.current().pid())
            project.basePath?.let { put("rootUri", "file://$it") } ?: put("rootUri", JsonNull)
            put("clientInfo", buildJsonObject {
                put("name", "marimo-intellij")
                put("version", ApplicationInfo.getInstance().fullVersion)
            })
            put("capabilities", clientCapabilities())
        }

    private fun clientCapabilities(): JsonObject =
        buildJsonObject {
            put("notebookDocument", buildJsonObject {
                put("synchronization", buildJsonObject {
                    put("dynamicRegistration", true)
                    put("executionSummarySupport", true)
                })
            })
            put("workspace", buildJsonObject {
                put("applyEdit", true)
                put("configuration", true)
                put("workspaceEdit", buildJsonObject {
                    put("documentChanges", true)
                })
            })
            put("textDocument", buildJsonObject {
                put("synchronization", buildJsonObject {
                    put("dynamicRegistration", true)
                    put("willSave", true)
                    put("didSave", true)
                })
            })
        }

    private fun notebookDocument(notebookUri: String, version: Int?): JsonObject =
        buildJsonObject {
            put("uri", notebookUri)
            put("notebookType", "marimo-notebook")
            version?.let { put("version", it) }
        }

    private suspend fun request(method: String, params: JsonElement): JsonElement? {
        val id = requestIds.getAndIncrement()
        val response = CompletableDeferred<JsonElement?>()
        pending[id] = response
        send(buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        })
        return withTimeout(60_000) { response.await() }
    }

    private suspend fun notify(method: String, params: JsonElement) {
        send(buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
            put("params", params)
        })
    }

    private suspend fun send(message: JsonObject) {
        val bytes = json.encodeToString(message).toByteArray(StandardCharsets.UTF_8)
        val header = "Content-Length: ${bytes.size}\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)
        writeMutex.withLock {
            val out = output ?: error("marimo-lsp is not running")
            out.write(header)
            out.write(bytes)
            out.flush()
        }
    }

    private suspend fun readStdout(input: InputStream) {
        while (process?.isAlive == true) {
            try {
                val message = readMessage(input)
                handleIncoming(message)
            } catch (e: EOFException) {
                return
            } catch (t: Throwable) {
                diagnostics.appendProtocolError("read stdout: ${t.message}")
                logger.warn(t)
                return
            }
        }
    }

    private fun readStderr(input: InputStream) {
        input.bufferedReader().useLines { lines ->
            lines.forEach { diagnostics.appendStderr(it) }
        }
    }

    private suspend fun handleIncoming(message: JsonObject) {
        val id = message["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
        if (id != null && (message.containsKey("result") || message.containsKey("error"))) {
            val pendingRequest = pending.remove(id)
            if (message.containsKey("error")) {
                diagnostics.appendProtocolError("response error id=$id ${message["error"]}")
            }
            pendingRequest?.complete(message["result"])
            return
        }

        val method = message["method"]?.jsonPrimitive?.contentOrNull ?: return
        val params = message["params"]
        when (method) {
            "window/logMessage" -> diagnostics.appendLog(params.toString())
            "textDocument/publishDiagnostics" -> diagnostics.appendLog("publishDiagnostics $params")
            "workspace/applyEdit" -> respond(id, buildJsonObject { put("applied", true) })
            "window/showDocument" -> respond(id, buildJsonObject { put("success", false) })
            "marimo/operation" -> (params as? JsonObject)?.let { operationRouter.route(it) }
            else -> {
                diagnostics.appendLog("Unhandled LSP message $method")
                respond(id, JsonNull)
            }
        }
    }

    private suspend fun respond(id: Long?, result: JsonElement) {
        if (id == null) {
            return
        }
        send(buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        })
    }

    override fun dispose() {
        initialized = false
        pending.values.forEach { it.cancel() }
        pending.clear()
        process?.destroy()
        process = null
        output = null
    }

    private fun readMessage(input: InputStream): JsonObject {
        var contentLength = -1
        while (true) {
            val line = readAsciiLine(input)
            if (line.isEmpty()) {
                break
            }
            val parts = line.split(":", limit = 2)
            if (parts.size == 2 && parts[0].equals("Content-Length", ignoreCase = true)) {
                contentLength = parts[1].trim().toInt()
            }
        }
        if (contentLength < 0) {
            throw EOFException("Missing Content-Length")
        }
        val bytes = input.readNBytes(contentLength)
        if (bytes.size != contentLength) {
            throw EOFException("Unexpected EOF")
        }
        return json.parseToJsonElement(bytes.toString(StandardCharsets.UTF_8)).jsonObject
    }

    private fun readAsciiLine(input: InputStream): String {
        val bytes = ArrayList<Byte>()
        while (true) {
            val next = input.read()
            if (next < 0) {
                throw EOFException()
            }
            if (next == '\n'.code) {
                break
            }
            if (next != '\r'.code) {
                bytes += next.toByte()
            }
        }
        return bytes.toByteArray().toString(StandardCharsets.US_ASCII)
    }
}

data class NotebookCellPayload(
    val uri: String,
    val cellId: String,
    val languageId: String,
    val text: String,
) {
    fun notebookCell(): JsonObject =
        buildJsonObject {
            put("kind", 2)
            put("document", uri)
            put("metadata", buildJsonObject { put("id", cellId) })
            put("executionSummary", JsonNull)
        }

    fun textDocument(): JsonObject =
        buildJsonObject {
            put("uri", uri)
            put("languageId", languageId)
            put("version", 1)
            put("text", text)
        }
}
