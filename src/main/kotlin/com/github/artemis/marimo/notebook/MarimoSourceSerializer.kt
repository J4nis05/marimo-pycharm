package com.github.artemis.marimo.notebook

import com.github.artemis.marimo.model.CellLanguage

object MarimoSourceSerializer {
    private val cellStart = Regex("""(?m)^@app\.cell(?:\([^)]*\))?\s*$""")
    private val defLine = Regex("""^def\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(\s*\)\s*:\s*$""")

    fun deserialize(source: String): List<ParsedNotebookCell> {
        val matches = cellStart.findAll(source).toList()
        if (matches.isEmpty()) {
            return emptyList()
        }

        return matches.mapIndexedNotNull { index, match ->
            val start = match.range.last + 1
            val end = matches.getOrNull(index + 1)?.range?.first ?: source.length
            parseCellBlock(index, source.substring(start, end))
        }
    }

    fun serialize(cells: List<ParsedNotebookCell>): String {
        val body = cells.joinToString("\n\n") { cell ->
            val indented = cell.code.lineSequence()
                .map { if (it.isBlank()) "" else "    $it" }
                .joinToString("\n")
                .ifBlank { "    return" }
            "@app.cell\n" +
                "def ${cell.functionName}():\n" +
                indented
        }

        return """
            |import marimo
            |
            |__generated_with = "0.1.0"
            |app = marimo.App()
            |
            |$body
            |
            |if __name__ == "__main__":
            |    app.run()
            |
        """.trimMargin()
    }

    private fun parseCellBlock(index: Int, block: String): ParsedNotebookCell? {
        val lines = block.trim('\n', '\r').lines()
        val defIndex = lines.indexOfFirst { defLine.matches(it.trim()) }
        if (defIndex < 0) {
            return null
        }
        val functionName = defLine.matchEntire(lines[defIndex].trim())!!.groupValues[1]
        val code = lines.drop(defIndex + 1)
            .dropLastWhile { it.isBlank() }
            .joinToString("\n") { line ->
                when {
                    line.startsWith("    ") -> line.drop(4)
                    line.startsWith("\t") -> line.drop(1)
                    else -> line
                }
            }
            .let { if (it == "return") "" else it }

        return ParsedNotebookCell(
            id = functionName.takeIf { it != "_" } ?: "cell-$index",
            functionName = functionName,
            language = CellLanguage.PYTHON,
            code = code,
        )
    }
}

data class ParsedNotebookCell(
    val id: String,
    val functionName: String,
    val language: CellLanguage,
    val code: String,
)
