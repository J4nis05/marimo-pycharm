package com.github.artemis.marimo.toolwindow

import com.github.artemis.marimo.notebook.DiagnosticsListener
import com.github.artemis.marimo.notebook.DiagnosticsSnapshot
import com.github.artemis.marimo.notebook.MarimoDiagnosticsService
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTabbedPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.content.ContentFactory
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.table.DefaultTableModel
import java.awt.BorderLayout

class MarimoToolWindowFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val view = MarimoToolWindow(project)
        val content = ContentFactory.getInstance().createContent(view.component, "marimo", false)
        toolWindow.contentManager.addContent(content)
    }
}

private class MarimoToolWindow(project: Project) {
    private val diagnostics = MarimoDiagnosticsService.getInstance(project)
    private val tabs = JBTabbedPane()
    private val variablesModel = DefaultTableModel(arrayOf("Name", "Type", "Value", "Cell"), 0)
    private val datasourcesModel = DefaultTableModel(arrayOf("Name", "Preview", "Cell"), 0)
    private val packagesModel = DefaultTableModel(arrayOf("Package", "Version", "Status"), 0)
    private val diagnosticsText = JBTextArea()
    val component: JPanel = JPanel(BorderLayout())

    private val listener = DiagnosticsListener { snapshot -> updateDiagnostics(snapshot) }

    init {
        tabs.addTab("Variables", JBScrollPane(JTable(variablesModel)))
        tabs.addTab("Datasources", JBScrollPane(JTable(datasourcesModel)))
        tabs.addTab("Packages", JBScrollPane(JTable(packagesModel)))
        diagnosticsText.isEditable = false
        tabs.addTab("Diagnostics", JBScrollPane(diagnosticsText))
        component.add(tabs, BorderLayout.CENTER)
        diagnostics.addListener(listener)
        updateDiagnostics(diagnostics.snapshot())
    }

    private fun updateDiagnostics(snapshot: DiagnosticsSnapshot) {
        diagnosticsText.text = buildString {
            appendLine("marimo-lsp command: ${snapshot.resolvedLspCommand}")
            appendLine("LSP server version: ${snapshot.lspServerVersion}")
            appendLine("Python executable: ${snapshot.pythonExecutable}")
            appendLine("Active notebook URI: ${snapshot.activeNotebookUri}")
            appendLine()
            appendLine("stderr:")
            snapshot.stderrLines.takeLast(40).forEach { appendLine(it) }
            appendLine()
            appendLine("protocol errors:")
            snapshot.protocolErrors.takeLast(40).forEach { appendLine(it) }
            appendLine()
            appendLine("recent operations:")
            snapshot.recentOperations.takeLast(80).forEach { appendLine(it) }
        }
    }
}
