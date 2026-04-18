package com.github.artemis.marimo.editor

import com.github.artemis.marimo.notebook.MarimoNotebookDetector
import com.github.artemis.marimo.settings.MarimoSettingsService
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VfsUtilCore

class MarimoFileEditorProvider : FileEditorProvider, DumbAware {
    override fun accept(project: Project, file: VirtualFile): Boolean {
        if (!MarimoNotebookDetector.isCandidate(file)) {
            return false
        }
        if (file.getUserData(FORCE_OPEN_AS_NOTEBOOK) == true) {
            return true
        }
        if (!MarimoSettingsService.getInstance().state.autoOpenMarimoFilesAsNotebook) {
            return false
        }
        val source = runCatching { VfsUtilCore.loadText(file) }.getOrDefault("")
        return MarimoNotebookDetector.isMarimoNotebook(source)
    }

    override fun createEditor(project: Project, file: VirtualFile): FileEditor =
        MarimoNotebookFileEditor(project, file)

    override fun getEditorTypeId(): String = "marimo-notebook"

    override fun getPolicy(): FileEditorPolicy = FileEditorPolicy.HIDE_DEFAULT_EDITOR

    companion object {
        val FORCE_OPEN_AS_NOTEBOOK: Key<Boolean> = Key.create("marimo.force.open.as.notebook")
    }
}
