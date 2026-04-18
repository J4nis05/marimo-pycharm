package com.github.artemis.marimo.util

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object CellUri {
    private const val SCHEME = "marimo-notebook-cell"

    fun create(notebookUri: String, cellId: String): String {
        val encodedNotebook = URLEncoder.encode(notebookUri, StandardCharsets.UTF_8)
        val encodedCell = URLEncoder.encode(cellId, StandardCharsets.UTF_8)
        return "$SCHEME:$encodedNotebook#$encodedCell"
    }

    fun parse(uri: String): ParsedCellUri {
        require(uri.startsWith("$SCHEME:")) { "Cell URI must use $SCHEME scheme" }
        val body = uri.removePrefix("$SCHEME:")
        val hash = body.lastIndexOf('#')
        require(hash >= 0) { "Cell URI must include a cell fragment" }
        return ParsedCellUri(
            notebookUri = URLDecoder.decode(body.substring(0, hash), StandardCharsets.UTF_8),
            cellId = URLDecoder.decode(body.substring(hash + 1), StandardCharsets.UTF_8),
        )
    }
}

data class ParsedCellUri(val notebookUri: String, val cellId: String)
