package com.github.artemis.marimo.settings

import kotlinx.serialization.Serializable

@Serializable
data class MarimoSettingsState(
    val lspCommand: List<String> = emptyList(),
    val uvPath: String = "",
    val pythonPathOverride: String = "",
    val disableUvIntegration: Boolean = false,
    val rendererMode: RendererMode = RendererMode.JCEF,
    val autoOpenMarimoFilesAsNotebook: Boolean = true,
    val logLevel: LogLevel = LogLevel.INFO,
)

enum class RendererMode { JCEF, TEXT_FALLBACK }

enum class LogLevel { INFO, DEBUG }
