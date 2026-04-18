package com.github.artemis.marimo.notebook

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MarimoNotebookDetectorTest {
    @Test
    fun detectsValidMarimoNotebook() {
        val source = """
            import marimo
            app = marimo.App()

            @app.cell
            def _():
                x = 1
                return x
        """.trimIndent()

        assertTrue(MarimoNotebookDetector.isMarimoNotebook(source))
    }

    @Test
    fun rejectsOrdinaryPython() {
        val source = """
            def main():
                return 42
        """.trimIndent()

        assertFalse(MarimoNotebookDetector.isMarimoNotebook(source))
    }

    @Test
    fun handlesMarimoAlias() {
        val source = """
            import marimo as mo
            app = mo.App()

            @app.cell
            def _():
                return
        """.trimIndent()

        assertTrue(MarimoNotebookDetector.isMarimoNotebook(source))
    }
}
