package dev.markdownbar

import com.intellij.openapi.application.ApplicationManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.xmlb.XmlSerializer

class ReadingSettingsTest : BasePlatformTestCase() {
    override fun tearDown() {
        try {
            ReadingSettings.getInstance().update(ReadingState())
        } finally {
            super.tearDown()
        }
    }

    fun `test update normalizes stores and publishes once`() {
        val settings = ReadingSettings.getInstance()
        val seen = mutableListOf<ReadingState>()
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
            .subscribe(ReadingSettings.TOPIC, ReadingSettings.Listener { seen += it })
        settings.update(ReadingState("custom", 9999, 16, "Georgia"))
        assertEquals(ReadingState("custom", 200, 16, "Georgia"), settings.current)
        settings.update(ReadingState("custom", 200, 16, "Georgia")) // no change
        assertEquals(1, seen.size)
    }

    fun `test loadState normalizes hand-edited values`() {
        val settings = ReadingSettings()
        settings.loadState(ReadingState("nope", -1, 500, "a\"b"))
        assertEquals(ReadingState("medium", 40, 32, ""), settings.current)
    }

    fun `test state survives xml serialization`() {
        val s = ReadingState("a4", 90, 18, "Georgia")
        val element = XmlSerializer.serialize(s)
        assertEquals(s, XmlSerializer.deserialize(element, ReadingState::class.java))
    }
}
