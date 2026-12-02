package dev.markdownbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingBarResourcesTest {
    @Test
    fun `provides exactly its two resources`() {
        assertTrue(ReadingBarResources.canProvide("markdownbar/bar.js"))
        assertTrue(ReadingBarResources.canProvide("markdownbar/bar.css"))
        assertFalse(ReadingBarResources.canProvide("markdownbar/../META-INF/plugin.xml"))
        assertFalse(ReadingBarResources.canProvide("other.js"))
        assertNotNull(ReadingBarResources.loadResource("markdownbar/bar.js"))
        assertEquals("text/css", ReadingBarResources.loadResource("markdownbar/bar.css")!!.type)
        assertNull(ReadingBarResources.loadResource("other.js"))
    }

    @Test
    fun `font catalog is sorted distinct and css-safe`() {
        val f = FontCatalog.families()
        assertEquals(f.distinct().sorted(), f)
        assertTrue(f.all { ReadingState(fontFamily = it).normalized().fontFamily == it })
    }

    private fun text(name: String) = String(ReadingBarResources.loadResource(name)!!.content, Charsets.UTF_8)

    // HTML export copies the live page and inlines every linked stylesheet, so the
    // bar's CSS must never be a <link>: it travels inside the script instead.
    @Test
    fun `no stylesheet is linked into the page`() {
        assertEquals(emptyList<String>(), ReadingBarExtension.INJECTED_STYLES)
        assertEquals(listOf("markdownbar/bar.js"), ReadingBarExtension.INJECTED_SCRIPTS)
    }

    @Test
    fun `served script carries the css and an initial state slot`() {
        val js = text("markdownbar/bar.js")
        assertFalse(js.contains("MARKDOWNBAR_CSS_PLACEHOLDER"))
        assertFalse(js.contains("MARKDOWNBAR_STATE_PLACEHOLDER"))
        assertTrue(js.contains("@media print"))
        assertTrue(js.contains("adoptedStyleSheets"))
        assertTrue(js.contains("attachShadow"))
        // Nothing the exporter would serialise: no inline styles or classes on <html>.
        assertFalse(js.contains("root.style"))
        assertFalse(js.contains("root.classList"))
    }

    @Test
    fun `font catalog leaves out java logical fonts`() {
        val f = FontCatalog.families()
        for (logical in listOf("Dialog", "DialogInput", "Monospaced", "SansSerif", "Serif")) {
            assertFalse(logical, logical in f)
        }
    }

    @Test
    fun `css hides bar and width cap in print`() {
        val print = text("markdownbar/bar.css").substringAfter("@media print")
        assertTrue(print.contains("#markdownbar-bar"))
        assertTrue(print.contains("display: none"))
        assertTrue(print.contains("max-width: none"))
    }

    @Test
    fun `script uses the agreed tags and never builds css text`() {
        val js = text("markdownbar/bar.js")
        for (tag in listOf("markdownbar.ready", "markdownbar.change", "markdownbar.edit", "markdownbar.state")) {
            assertTrue(tag, js.contains(tag))
        }
        assertFalse(js.contains("innerHTML"))
        assertFalse(js.contains("createElement('style')"))
        assertFalse(js.contains("createElement(\"style\")"))
        assertTrue(js.contains("setProperty"))
        assertTrue(js.contains("IdeReady"))
    }

    // The preview serves these without a charset, so any non-ASCII character shows up garbled.
    @Test
    fun `resources are pure ascii`() {
        for (name in listOf("markdownbar/bar.js", "markdownbar/bar.css")) {
            val bad = text(name).filter { it.code > 127 }
            assertEquals("$name contains non-ASCII characters", "", bad)
        }
    }

    // The first "ready" can be posted before the IDE side listens; the page must keep asking.
    @Test
    fun `script keeps asking for state until it arrives`() {
        val js = text("markdownbar/bar.js")
        assertTrue(js.contains("stateReceived"))
        assertTrue(js.contains("askForState"))
    }

    // The controls sit together in the middle of the pane, over the centred text,
    // and are not tied to the column: a narrow column must not make them wrap.
    @Test
    fun `bar contents are centred as one group`() {
        val css = text("markdownbar/bar.css")
        val bar = css.substringAfter("#markdownbar-bar {").substringBefore("}")
        assertTrue(bar.contains("justify-content: center"))
        assertFalse(css.contains("--markdownbar-bar-left"))
        assertFalse(css.contains("--markdownbar-bar-right"))
        assertFalse(css.substringAfter("#markdownbar-edit {").substringBefore("}").contains("margin-left: auto"))
        assertFalse(text("markdownbar/bar.js").contains("alignBar"))
    }

    // Too narrow for one line: the bar breaks into two halves, never one stray control.
    @Test
    fun `bar breaks in half when one line does not fit`() {
        val css = text("markdownbar/bar.css")
        assertTrue(css.contains(".markdownbar-half"))
        val js = text("markdownbar/bar.js")
        assertEquals(2, Regex("\"markdownbar-half\"").findAll(js).count())
    }
}
