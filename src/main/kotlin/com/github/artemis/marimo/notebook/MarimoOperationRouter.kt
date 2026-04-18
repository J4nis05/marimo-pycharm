package com.github.artemis.marimo.notebook

import com.intellij.openapi.diagnostic.Logger
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

class MarimoOperationRouter(
    private val sink: OperationSink,
    private val logger: Logger = Logger.getInstance(MarimoOperationRouter::class.java),
) {
    fun route(operation: JsonObject): Boolean {
        val op = operation["op"]?.jsonPrimitive?.contentOrNull
            ?: operation["operation"]?.jsonPrimitive?.contentOrNull
            ?: return false.also { logger.debug("Ignoring marimo operation without op: ${operation.keys}") }

        when (op) {
            "cell-op" -> sink.onCellOperation(operation)
            "variables" -> sink.onVariables(operation)
            "data-column-preview", "data-table-preview" -> sink.onDatasource(operation)
            "package-install-start", "package-install-complete" -> sink.onPackage(operation)
            "interrupted" -> sink.onInterrupted(operation)
            "alert" -> sink.onAlert(operation)
            else -> {
                logger.debug("Ignoring unknown marimo operation: $op")
                return false
            }
        }
        return true
    }
}

interface OperationSink {
    fun onCellOperation(operation: JsonObject) {}
    fun onVariables(operation: JsonObject) {}
    fun onDatasource(operation: JsonObject) {}
    fun onPackage(operation: JsonObject) {}
    fun onInterrupted(operation: JsonObject) {}
    fun onAlert(operation: JsonObject) {}
}

fun JsonObject.stringField(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull
