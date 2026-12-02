package dev.mdreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingBarResourcesTest {
    @Test
    fun `provides exactly its two resources`() {
        assertTrue(ReadingBarResources.canProvide("mdreader/bar.js"))
        assertTrue(ReadingBarResources.canProvide("mdreader/bar.css"))
        assertFalse(ReadingBarResources.canProvide("mdreader/../META-INF/plugin.xml"))
        assertFalse(ReadingBarResources.canProvide("other.js"))
        assertNotNull(ReadingBarResources.loadResource("mdreader/bar.js"))
        assertEquals("text/css", ReadingBarResources.loadResource("mdreader/bar.css")!!.type)
        assertNull(ReadingBarResources.loadResource("other.js"))
    }

    @Test
    fun `font catalog is sorted distinct and css-safe`() {
        val f = FontCatalog.families()
        assertEquals(f.distinct().sorted(), f)
        assertTrue(f.all { ReadingState(fontFamily = it).normalized().fontFamily == it })
    }
}
