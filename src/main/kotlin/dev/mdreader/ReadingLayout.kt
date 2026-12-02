package dev.mdreader

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.fileEditor.TextEditorWithPreview.Layout
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/** Switching a Markdown file between "read it rendered" and "edit it". */
object ReadingLayout {
    /** Rendered-only goes back to the editor; anything else (editor, split) goes to rendered-only. */
    fun next(current: Layout?): Layout =
        if (current == Layout.SHOW_PREVIEW) Layout.SHOW_EDITOR else Layout.SHOW_PREVIEW

    /** The editor-with-preview of a Markdown file, or null for anything else. */
    fun markdownSplitEditor(editor: FileEditor?): TextEditorWithPreview? {
        // In editor-only layout the IDE reports the inner text editor as the current
        // one, so look through to the editor-with-preview that wraps it.
        val split = editor as? TextEditorWithPreview
            ?: TextEditorWithPreview.getParentSplitEditor(editor)
            ?: return null
        // By name, not by class: no compile-time tie to the Markdown plugin's file type.
        return split.takeIf { it.file?.fileType?.name == "Markdown" }
    }

    /** Puts every open editor of [file] into editor-only. Safe to call from any thread. */
    fun showEditor(project: Project, file: VirtualFile) {
        ApplicationManager.getApplication().invokeLater {
            if (project.isDisposed || !file.isValid) return@invokeLater
            FileEditorManager.getInstance(project).getAllEditors(file)
                .mapNotNull(::markdownSplitEditor)
                .forEach { apply(it, Layout.SHOW_EDITOR) }
        }
    }

    /** Switches [split] to [layout]; going back to the editor also puts the caret there. */
    fun apply(split: TextEditorWithPreview, layout: Layout) {
        split.setLayout(layout)
        if (layout == Layout.SHOW_EDITOR) {
            // The platform only moves focus when showing the preview; without this,
            // typing after "Edit" would go to the browser that was just hidden.
            val target = split.textEditor.preferredFocusedComponent ?: return
            ApplicationManager.getApplication().invokeLater {
                if (target.isShowing) target.requestFocusInWindow()
            }
        }
    }
}
