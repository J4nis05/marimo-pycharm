package com.github.artemis.marimo.notebook

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NotebookModelSerializationTest {
    @Test
    fun deserializeResultBecomesCells() {
        val source = """
            import marimo
            app = marimo.App()

            @app.cell
            def first():
                x = 1
                return x

            @app.cell
            def _():
                y = 2
                return y
        """.trimIndent()

        val cells = MarimoSourceSerializer.deserialize(source)

        assertEquals(2, cells.size)
        assertEquals("first", cells[0].id)
        assertEquals("x = 1\nreturn x", cells[0].code)
        assertEquals("cell-1", cells[1].id)
    }

    @Test
    fun serializeWritesDeterministicSource() {
        val source = MarimoSourceSerializer.serialize(
            listOf(ParsedNotebookCell("cell-0", "_", com.github.artemis.marimo.model.CellLanguage.PYTHON, "x = 1\nreturn x")),
        )

        assertTrue(source.contains("app = marimo.App()"))
        assertTrue(source.contains("@app.cell\ndef _():\n    x = 1\n    return x"))
        assertTrue(source.trimEnd().endsWith("app.run()"))
    }
}
