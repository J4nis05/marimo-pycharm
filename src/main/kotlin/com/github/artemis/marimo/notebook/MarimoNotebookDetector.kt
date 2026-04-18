package com.github.artemis.marimo.notebook

import com.intellij.openapi.vfs.VirtualFile

object MarimoNotebookDetector {
    private val appPattern = Regex("""app\s*=\s*(marimo|mo)\.App\s*\(""")
    private val cellPattern = Regex("""@app\.cell\b""")
    private val importAliasPattern = Regex("""import\s+marimo\s+as\s+mo\b""")

    fun isCandidate(file: VirtualFile): Boolean =
        file.extension == "py"

    fun isMarimoNotebook(source: String): Boolean =
        cellPattern.containsMatchIn(source) &&
            (appPattern.containsMatchIn(source) || importAliasPattern.containsMatchIn(source))

    fun isAmbiguousMarimoPython(source: String): Boolean =
        source.contains("marimo") || cellPattern.containsMatchIn(source)
}
