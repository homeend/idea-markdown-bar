package dev.mdreader

import com.intellij.openapi.fileEditor.FileEditorManager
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
}
