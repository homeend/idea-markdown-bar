package dev.markdownbar

import java.awt.GraphicsEnvironment

/** Font families installed on this machine, as offered in the bar's font list. */
object FontCatalog {
    // Asking AWT for fonts can take a noticeable moment the first time, so it is done once.
    private val cached: List<String> by lazy {
        try {
            GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames
                .map { it.trim() }
                // Only names the state would accept; anything else could never be applied anyway.
                .filter { it.isNotEmpty() && ReadingState(fontFamily = it).normalized().fontFamily == it }
                // Java's own logical fonts mean nothing to the browser that draws the preview.
                .filterNot { it in JAVA_LOGICAL_FONTS }
                .distinct()
                .sorted()
        } catch (_: Throwable) {
            emptyList() // headless or broken font setup: the bar just offers "Default"
        }
    }

    private val JAVA_LOGICAL_FONTS = setOf("Dialog", "DialogInput", "Monospaced", "SansSerif", "Serif")

    fun families(): List<String> = cached
}
