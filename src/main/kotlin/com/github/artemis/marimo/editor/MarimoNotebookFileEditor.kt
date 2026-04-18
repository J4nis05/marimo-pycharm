package com.github.artemis.marimo.editor

import com.github.artemis.marimo.lsp.MarimoLspProcessService
import com.github.artemis.marimo.lsp.NotebookCellPayload
import com.github.artemis.marimo.model.CellModel
import com.github.artemis.marimo.model.CellStatus
import com.github.artemis.marimo.model.NotebookModel
import com.github.artemis.marimo.notebook.MarimoExecutionService
import com.github.artemis.marimo.notebook.MarimoNotebookManager
import com.github.artemis.marimo.util.CellUri
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorLocation
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.fileEditor.FileEditorStateLevel
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.fileEditor.impl.text.PsiAwareTextEditorProvider
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorTextField
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTabbedPane
import com.intellij.util.messages.MessageBusConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.beans.PropertyChangeListener
import java.beans.PropertyChangeSupport
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingUtilities

class MarimoNotebookFileEditor(
    private val project: Project,
    private val file: VirtualFile,
) : FileEditor, Disposable {
    private val logger = Logger.getInstance(MarimoNotebookFileEditor::class.java)
    private val propertyChangeSupport = PropertyChangeSupport(this)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val model: NotebookModel = MarimoNotebookManager.getInstance(project).openNotebook(file)
    private val sourceEditor: TextEditor = PsiAwareTextEditorProvider().createEditor(project, file) as TextEditor
    private val disposable = Disposer.newDisposable("marimo notebook editor")
    private val connection: MessageBusConnection = project.messageBus.connect(disposable)
    private val notebookBody = JPanel()
    private val root = JBTabbedPane()

    init {
        notebookBody.layout = javax.swing.BoxLayout(notebookBody, javax.swing.BoxLayout.Y_AXIS)
        root.addTab("Notebook", createNotebookPanel())
        root.addTab("Source", sourceEditor.component)
        subscribeToSave()
        notifyDidOpen()
    }

    override fun getComponent(): JComponent = root

    override fun getPreferredFocusedComponent(): JComponent? = sourceEditor.preferredFocusedComponent

    override fun getName(): String = "marimo"

    override fun setState(state: FileEditorState) = Unit

    override fun isModified(): Boolean = model.cells.any { it.stale } || sourceEditor.isModified

    override fun isValid(): Boolean = file.isValid

    override fun addPropertyChangeListener(listener: PropertyChangeListener) {
        propertyChangeSupport.addPropertyChangeListener(listener)
    }

    override fun removePropertyChangeListener(listener: PropertyChangeListener) {
        propertyChangeSupport.removePropertyChangeListener(listener)
    }

    override fun getCurrentLocation(): FileEditorLocation? = null

    override fun getState(level: FileEditorStateLevel): FileEditorState = EmptyFileEditorState

    override fun dispose() {
        scope.launch {
            runCatching { MarimoLspProcessService.getInstance(project).client().didCloseNotebook(model.notebookUri) }
        }
        MarimoNotebookManager.getInstance(project).closeNotebook(file)
        sourceEditor.dispose()
        Disposer.dispose(disposable)
    }

    override fun <T : Any?> getUserData(key: Key<T>): T? = null

    override fun <T : Any?> putUserData(key: Key<T>, value: T?) = Unit

    private fun createNotebookPanel(): JComponent {
        val panel = JPanel(BorderLayout())
        val toolbarGroup = ActionManager.getInstance().getAction("marimo.editorToolbar") as? ActionGroup
        if (toolbarGroup != null) {
            val toolbar = ActionManager.getInstance().createActionToolbar("marimo.editorToolbar", toolbarGroup, true)
            toolbar.targetComponent = panel
            panel.add(toolbar.component, BorderLayout.NORTH)
        }
        rebuildCells()
        panel.add(JBScrollPane(notebookBody), BorderLayout.CENTER)
        return panel
    }

    private fun rebuildCells() {
        notebookBody.removeAll()
        model.cells.forEachIndexed { index, cell ->
            notebookBody.add(CellPanel(project, model, cell, index, disposable, ::onCellEdited))
        }
    }

    private fun onCellEdited(cell: CellModel) {
        cell.stale = true
        model.version += 1
        propertyChangeSupport.firePropertyChange("modified", false, true)
        scope.launch {
            runCatching {
                MarimoLspProcessService.getInstance(project).client()
                    .didChangeNotebook(model.notebookUri, model.version, model.toCellPayloads())
            }.onFailure {
                logger.debug("Unable to send notebook didChange", it)
            }
        }
    }

    private fun notifyDidOpen() {
        scope.launch {
            runCatching {
                MarimoLspProcessService.getInstance(project).client()
                    .didOpenNotebook(model.notebookUri, model.toCellPayloads())
            }.onFailure {
                logger.debug("Unable to send notebook didOpen", it)
            }
        }
    }

    private fun subscribeToSave() {
        connection.subscribe(
            FileDocumentManagerListener.TOPIC,
            object : FileDocumentManagerListener {
                override fun beforeDocumentSaving(document: Document) {
                    val backing = MarimoNotebookManager.getInstance(project).backingDocument(model)
                    if (document == backing) {
                        persistCells()
                    }
                }
            },
        )
    }

    private fun persistCells() {
        val backing = MarimoNotebookManager.getInstance(project).backingDocument(model) ?: return
        val source = MarimoNotebookManager.getInstance(project).sourceText(model)
        if (backing.text == source) {
            return
        }
        val write = Runnable {
            WriteCommandAction.runWriteCommandAction(project, Runnable {
                backing.setText(source)
            })
            FileDocumentManager.getInstance().saveDocument(backing)
            model.cells.forEach { it.stale = false }
            scope.launch {
                runCatching { MarimoLspProcessService.getInstance(project).client().didSaveNotebook(model.notebookUri) }
            }
        }
        if (ApplicationManager.getApplication().isDispatchThread) {
            write.run()
        } else {
            ApplicationManager.getApplication().invokeAndWait {
                write.run()
            }
        }
    }
}

class CellPanel(
    private val project: Project,
    private val model: NotebookModel,
    private val cell: CellModel,
    index: Int,
    private val disposable: Disposable,
    private val onEdited: (CellModel) -> Unit,
) : JPanel(BorderLayout()) {
    private val status = JLabel()

    init {
        border = javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, JBColor.border())
        add(createGutter(index), BorderLayout.WEST)
        add(createEditor(), BorderLayout.CENTER)
        add(JPanel(BorderLayout()).also { output ->
            output.add(status, BorderLayout.NORTH)
        }, BorderLayout.SOUTH)
        refreshStatus()
    }

    private fun createGutter(index: Int): JComponent {
        val gutter = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))
        gutter.add(JLabel("${index + 1}"))
        gutter.add(JButton("Run").also { button ->
            button.addActionListener {
                cell.status = CellStatus.QUEUED
                refreshStatus()
                MarimoExecutionService.getInstance(project).runCell(model, cell)
            }
        })
        return gutter
    }

    private fun createEditor(): JComponent {
        val fileType = com.intellij.openapi.fileTypes.FileTypeManager.getInstance().getFileTypeByExtension("py")
        val editor = EditorTextField(cell.document, project, fileType, false, false)
        cell.document.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                SwingUtilities.invokeLater {
                    onEdited(cell)
                    refreshStatus()
                }
            }
        }, disposable)
        return editor
    }

    private fun refreshStatus() {
        status.text = " ${cell.status}${if (cell.stale) " · stale" else ""}"
    }
}

private fun NotebookModel.toCellPayloads(): List<NotebookCellPayload> =
    cells.map { cell ->
        NotebookCellPayload(
            uri = CellUri.create(notebookUri, cell.id),
            cellId = cell.id,
            languageId = cell.language.name.lowercase(),
            text = cell.document.text,
        )
    }

private object EmptyFileEditorState : FileEditorState {
    override fun canBeMergedWith(otherState: FileEditorState, level: FileEditorStateLevel): Boolean = false
}
