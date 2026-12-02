package dev.markdownbar

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.wm.IdeFocusManager
import java.awt.KeyboardFocusManager
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import javax.swing.JComponent
import javax.swing.Timer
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
            // The platform only moves focus when showing the preview. Without this the
            // hidden browser keeps it, and neither typing nor the shortcut reaches the editor.
            split.textEditor.preferredFocusedComponent?.let(::focusWhenShown)
        }
    }

    // The editor comes back on screen a little after setLayout returns, so a
    // request made right away is dropped; wait for it to be showing.
    private fun focusWhenShown(target: JComponent) {
        val wasShowing = target.isShowing
        val focus = {
            IdeFocusManager.getGlobalInstance().doWhenFocusSettlesDown {
                IdeFocusManager.getGlobalInstance().requestFocus(target, true)
                if (LOG.isDebugEnabled) {
                    // Focus moves asynchronously; look at where it ended up a moment later.
                    Timer(300) {
                        val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
                        LOG.debug(
                            "editor focus: gotFocus=${manager.focusOwner === target}, owner=${manager.focusOwner?.javaClass?.name}, " +
                                "windowActive=${manager.activeWindow != null}, showing=${target.isShowing}, wasShowing=$wasShowing"
                        )
                    }.apply { isRepeats = false }.start()
                }
            }
        }
        if (wasShowing) {
            focus()
            return
        }
        target.addHierarchyListener(object : HierarchyListener {
            override fun hierarchyChanged(e: HierarchyEvent) {
                if (e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && target.isShowing) {
                    target.removeHierarchyListener(this)
                    focus()
                }
            }
        })
    }

    private val LOG = logger<ReadingLayout>()
}
