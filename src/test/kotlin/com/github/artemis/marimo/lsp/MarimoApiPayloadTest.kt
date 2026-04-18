package com.github.artemis.marimo.lsp

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class MarimoApiPayloadTest {
    @Test
    fun executeCellsPayloadMatchesMarimoLspShape() {
        val payload = MarimoApiPayload.executeCells(
            notebookUri = "file:///tmp/notebook.py",
            executable = "/usr/bin/python3",
            cellIds = listOf("cell-1"),
            codes = listOf("x = 1"),
        )

        assertEquals("marimo.api", payload["command"]?.jsonPrimitive?.content)
        val argument = payload["arguments"]!!.jsonArray.single().jsonObject
        assertEquals("execute-cells", argument["method"]?.jsonPrimitive?.content)

        val params = argument["params"]!!.jsonObject
        assertEquals("file:///tmp/notebook.py", params["notebookUri"]?.jsonPrimitive?.content)
        assertEquals("/usr/bin/python3", params["executable"]?.jsonPrimitive?.content)

        val inner = params["inner"]!!.jsonObject
        assertEquals("cell-1", inner["cellIds"]!!.jsonArray.single().jsonPrimitive.content)
        assertEquals("x = 1", inner["codes"]!!.jsonArray.single().jsonPrimitive.content)
    }
}
