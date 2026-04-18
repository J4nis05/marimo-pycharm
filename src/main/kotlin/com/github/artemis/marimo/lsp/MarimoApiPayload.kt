package com.github.artemis.marimo.lsp

import com.github.artemis.marimo.model.CellModel
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object MarimoApiPayload {
    const val COMMAND = "marimo.api"

    fun executeCells(notebookUri: String, executable: String, cells: List<CellModel>): JsonObject =
        executeCells(notebookUri, executable, cells.map { it.id }, cells.map { it.document.text })

    fun executeCells(notebookUri: String, executable: String, cellIds: List<String>, codes: List<String>): JsonObject =
        executeCommand(
            "execute-cells",
            buildJsonObject {
                put("notebookUri", notebookUri)
                put("executable", executable)
                put(
                    "inner",
                    buildJsonObject {
                        put("cellIds", buildJsonArray { cellIds.forEach { add(JsonPrimitive(it)) } })
                        put("codes", buildJsonArray { codes.forEach { add(JsonPrimitive(it)) } })
                    },
                )
            },
        )

    fun interrupt(notebookUri: String): JsonObject =
        executeCommand("interrupt", notebookCommand(notebookUri, buildJsonObject { }))

    fun closeSession(notebookUri: String): JsonObject =
        executeCommand("close-session", notebookCommand(notebookUri, buildJsonObject { }))

    fun deserialize(notebookUri: String, source: String): JsonObject =
        executeCommand(
            "deserialize",
            buildJsonObject {
                put("notebookUri", notebookUri)
                put("source", source)
            },
        )

    fun serialize(notebookUri: String, cells: JsonArray): JsonObject =
        executeCommand(
            "serialize",
            buildJsonObject {
                put("notebookUri", notebookUri)
                put("cells", cells)
            },
        )

    fun exportHtml(notebookUri: String, executable: String): JsonObject =
        executeCommand("export-as-html", sessionCommand(notebookUri, executable, buildJsonObject { }))

    fun exportIpynb(notebookUri: String, executable: String): JsonObject =
        executeCommand("export-as-ipynb", sessionCommand(notebookUri, executable, buildJsonObject { }))

    fun uiCommand(method: String, notebookUri: String, executable: String, payload: JsonElement): JsonObject =
        executeCommand(method, sessionCommand(notebookUri, executable, payload))

    fun executeCommand(method: String, params: JsonObject): JsonObject =
        buildJsonObject {
            put("command", COMMAND)
            put(
                "arguments",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("method", method)
                            put("params", params)
                        },
                    )
                },
            )
        }

    private fun notebookCommand(notebookUri: String, inner: JsonElement): JsonObject =
        buildJsonObject {
            put("notebookUri", notebookUri)
            put("inner", inner)
        }

    private fun sessionCommand(notebookUri: String, executable: String, inner: JsonElement): JsonObject =
        buildJsonObject {
            put("notebookUri", notebookUri)
            put("executable", executable)
            put("inner", inner)
        }
}
