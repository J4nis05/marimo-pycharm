package com.github.artemis.marimo.render

import com.github.artemis.marimo.lsp.MarimoApiPayload
import com.github.artemis.marimo.lsp.MarimoLspProcessService
import com.github.artemis.marimo.model.OutputModel
import com.github.artemis.marimo.notebook.MarimoPythonInterpreterResolver
import com.intellij.openapi.project.Project
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.jcef.JBCefApp
import com.intellij.ui.jcef.JBCefBrowser
import com.intellij.ui.jcef.JBCefBrowserBase
import com.intellij.ui.jcef.JBCefJSQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.awt.BorderLayout
import java.awt.Desktop
import java.io.File
import java.util.Base64
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel

class OutputPanel(
    private val project: Project,
    private val notebookUri: String,
) : JPanel(BorderLayout()) {
    private val json = Json { prettyPrint = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun render(output: OutputModel) {
        removeAll()
        when (output.mimeType) {
            "text/plain" -> addText(output.data.toDisplayText())
            "application/json" -> addText(json.encodeToString(output.data))
            "image/png", "image/jpeg" -> addImage(output)
            "image/svg+xml" -> addJcefOrText(output.data.toDisplayText(), output.mimeType, output)
            "text/html", "text/markdown" -> addJcefOrText(output.data.toDisplayText(), output.mimeType, output)
            "application/vnd.marimo.ui+json" -> addMarimoUi(output)
            else -> addText(json.encodeToString(output.data))
        }
        revalidate()
        repaint()
    }

    private fun addText(value: String) {
        val text = JBTextArea(value)
        text.isEditable = false
        text.lineWrap = true
        text.wrapStyleWord = true
        text.background = JBColor.PanelBackground
        add(JBScrollPane(text), BorderLayout.CENTER)
    }

    private fun addImage(output: OutputModel) {
        val raw = output.data.toDisplayText().substringAfter(",", output.data.toDisplayText())
        runCatching {
            val bytes = Base64.getDecoder().decode(raw)
            add(JLabel(ImageIcon(bytes)), BorderLayout.CENTER)
        }.onFailure {
            addText("Unable to decode ${output.mimeType} output: ${it.message}")
        }
    }

    private fun addJcefOrText(html: String, mimeType: String, output: OutputModel) {
        if (MarimoRendererService.getInstance(project).prefersJcef() && JBCefApp.isSupported()) {
            val browser = JBCefBrowser()
            browser.loadHTML(if (mimeType == "text/plain") "<pre>${html.escapeHtml()}</pre>" else html)
            add(browser.component, BorderLayout.CENTER)
        } else {
            val panel = JPanel(BorderLayout())
            panel.add(JLabel("JCEF is unavailable; showing text fallback."), BorderLayout.NORTH)
            panel.add(JBScrollPane(JBTextArea(html)), BorderLayout.CENTER)
            panel.add(JButton("Open output in browser").also { button ->
                button.addActionListener {
                    runCatching {
                        val file = File.createTempFile("marimo-output-", ".html")
                        file.writeText(if (mimeType == "text/html") html else "<pre>${html.escapeHtml()}</pre>")
                        Desktop.getDesktop().browse(file.toURI())
                    }
                }
            }, BorderLayout.SOUTH)
            add(panel, BorderLayout.CENTER)
        }
    }

    private fun addMarimoUi(output: OutputModel) {
        if (!MarimoRendererService.getInstance(project).prefersJcef() || !JBCefApp.isSupported()) {
            addText("Interactive marimo UI output requires JCEF.\n\n${json.encodeToString(output.data)}")
            return
        }

        val browser = JBCefBrowser()
        val query = JBCefJSQuery.create(browser as JBCefBrowserBase)
        query.addHandler { request ->
            forwardUiRequest(request, output)
            JBCefJSQuery.Response(null)
        }
        val resource = javaClass.getResource("/web/renderer.html")!!.readText()
        val script = javaClass.getResource("/web/renderer.js")!!.readText()
        val payload = json.encodeToString(output.data)
        browser.loadHTML(
            resource.replace("<script src=\"renderer.js\"></script>", "<script>$script</script><script>window.marimoBridge = function(payload) { ${query.inject("payload")} }; window.renderMarimoOutput($payload);</script>"),
        )
        add(browser.component, BorderLayout.CENTER)
    }

    private fun forwardUiRequest(request: String, output: OutputModel) {
        val parsed = runCatching { Json.parseToJsonElement(request) as JsonObject }.getOrNull() ?: return
        val command = parsed["command"]?.jsonPrimitive?.contentOrNull ?: return
        if (command == "navigate-to-cell") {
            return
        }
        scope.launch {
            val executable = MarimoPythonInterpreterResolver.getInstance(project).resolvePythonExecutable()
            MarimoLspProcessService.getInstance(project).client()
                .executeMarimoApi(MarimoApiPayload.uiCommand(command, notebookUri, executable, parsed["payload"] ?: output.data))
        }
    }

    private fun String.escapeHtml(): String =
        replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

private fun kotlinx.serialization.json.JsonElement.toDisplayText(): String =
    when (this) {
        is JsonPrimitive -> contentOrNull ?: toString()
        else -> toString()
    }
