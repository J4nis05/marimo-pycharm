package com.github.artemis.marimo.lsp

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ApiRequest(
    val method: String,
    val params: JsonObject,
)

@Serializable
data class NotebookCommand<T>(
    val notebookUri: String,
    val inner: T,
)

@Serializable
data class SessionCommand<T>(
    val notebookUri: String,
    val executable: String,
    val inner: T,
)
