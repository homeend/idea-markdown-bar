package dev.mdreader

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.fileEditor.impl.text.TextEditorProvider
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import java.beans.PropertyChangeListener
import javax.swing.JComponent
import javax.swing.JPanel
import com.intellij.openapi.fileEditor.TextEditorWithPreview.Layout
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class ReadingLayoutTest : BasePlatformTestCase() {
    fun `test next layout`() {
        assertEquals(Layout.SHOW_PREVIEW, ReadingLayout.next(Layout.SHOW_EDITOR))
        assertEquals(Layout.SHOW_PREVIEW, ReadingLayout.next(Layout.SHOW_EDITOR_AND_PREVIEW))
        assertEquals(Layout.SHOW_EDITOR, ReadingLayout.next(Layout.SHOW_PREVIEW))
    }

    fun `test no split editor for null or non-markdown`() {
        assertNull(ReadingLayout.markdownSplitEditor(null))
        val txt = myFixture.configureByText("a.txt", "x").virtualFile
        val editors = FileEditorManager.getInstance(project).openFile(txt, false)
        assertNull(ReadingLayout.markdownSplitEditor(editors.firstOrNull()))
    }

    fun `test action is disabled without a markdown split editor`() {
        myFixture.configureByText("a.txt", "x")
        val presentation = myFixture.testAction(ToggleReadingViewAction())
        assertFalse(presentation.isEnabled)
    }

    fun `test markdown file gets a split editor and toggles`() {
        val md = myFixture.configureByText("a.md", "# x").virtualFile
        val split = FileEditorManager.getInstance(project).openFile(md, false)
            .firstNotNullOfOrNull(ReadingLayout::markdownSplitEditor)
        if (split == null) {
            // A headless test IDE may not create the preview editor; covered by the smoke checklist.
            System.err.println("MDREADER-TEST: no markdown split editor in the test IDE, toggle not exercised")
            return
        }
        split.setLayout(Layout.SHOW_EDITOR)
        myFixture.testAction(ToggleReadingViewAction())
        assertEquals(Layout.SHOW_PREVIEW, split.getLayout())
        myFixture.testAction(ToggleReadingViewAction())
        assertEquals(Layout.SHOW_EDITOR, split.getLayout())
        split.setLayout(Layout.SHOW_PREVIEW)
        ReadingLayout.showEditor(project, md)
        com.intellij.testFramework.PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals(Layout.SHOW_EDITOR, split.getLayout())
    }

    // In editor-only layout the IDE hands actions the inner text editor, not the
    // editor-with-preview around it; the toggle must still find the split editor.
    fun `test split editor is found from its inner text editor`() {
        val md = myFixture.configureByText("b.md", "# x").virtualFile
        val text = TextEditorProvider.getInstance().createEditor(project, md) as TextEditor
        val split = TextEditorWithPreview(text, StubPreview(md))
        Disposer.register(testRootDisposable, split)
        // The split editor builds its UI in a deferred event; let it finish before the test ends.
        com.intellij.testFramework.PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertSame(split, ReadingLayout.markdownSplitEditor(split))
        assertSame(split, ReadingLayout.markdownSplitEditor(text))
        split.setLayout(Layout.SHOW_EDITOR)
        split.setLayout(ReadingLayout.next(ReadingLayout.markdownSplitEditor(text)!!.getLayout()))
        assertEquals(Layout.SHOW_PREVIEW, split.getLayout())
    }

    private class StubPreview(private val file: VirtualFile) : UserDataHolderBase(), FileEditor {
        private val panel = JPanel()
        override fun getComponent(): JComponent = panel
        override fun getPreferredFocusedComponent(): JComponent = panel
        override fun getName(): String = "stub preview"
        override fun setState(state: FileEditorState) {}
        override fun isModified(): Boolean = false
        override fun isValid(): Boolean = true
        override fun addPropertyChangeListener(listener: PropertyChangeListener) {}
        override fun removePropertyChangeListener(listener: PropertyChangeListener) {}
        override fun getFile(): VirtualFile = file
        override fun dispose() {}
    }
}
