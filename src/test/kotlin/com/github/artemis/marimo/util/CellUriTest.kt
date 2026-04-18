package com.github.artemis.marimo.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CellUriTest {
    @Test
    fun schemeEndsWithNotebookCell() {
        val uri = CellUri.create("file:///tmp/notebook.py", "cell 1")

        assertTrue(uri.startsWith("marimo-notebook-cell:"))
    }

    @Test
    fun roundTripsNotebookUriAndCellId() {
        val parsed = CellUri.parse(CellUri.create("file:///tmp/a b/notebook.py", "cell#1"))

        assertEquals("file:///tmp/a b/notebook.py", parsed.notebookUri)
        assertEquals("cell#1", parsed.cellId)
    }
}
