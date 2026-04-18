package com.github.artemis.marimo.notebook

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OperationRouterTest {
    @Test
    fun routesKnownOperations() {
        val sink = RecordingSink()
        val router = MarimoOperationRouter(sink)

        assertTrue(router.route(buildJsonObject { put("op", "cell-op") }))
        assertTrue(router.route(buildJsonObject { put("op", "variables") }))
        assertTrue(router.route(buildJsonObject { put("op", "data-column-preview") }))
        assertTrue(router.route(buildJsonObject { put("op", "package-install-start") }))
        assertTrue(router.route(buildJsonObject { put("op", "alert") }))

        assertEquals(listOf("cell", "variables", "datasource", "package", "alert"), sink.events)
    }

    @Test
    fun ignoresUnknownOperationsSafely() {
        val sink = RecordingSink()
        val router = MarimoOperationRouter(sink)

        assertFalse(router.route(buildJsonObject { put("op", "new-future-op") }))
        assertEquals(emptyList(), sink.events)
    }
}

private class RecordingSink : OperationSink {
    val events = mutableListOf<String>()

    override fun onCellOperation(operation: kotlinx.serialization.json.JsonObject) {
        events += "cell"
    }

    override fun onVariables(operation: kotlinx.serialization.json.JsonObject) {
        events += "variables"
    }

    override fun onDatasource(operation: kotlinx.serialization.json.JsonObject) {
        events += "datasource"
    }

    override fun onPackage(operation: kotlinx.serialization.json.JsonObject) {
        events += "package"
    }

    override fun onAlert(operation: kotlinx.serialization.json.JsonObject) {
        events += "alert"
    }
}
