package dev.mdreader

import com.intellij.openapi.application.ApplicationManager
import org.intellij.plugins.markdown.extensions.MarkdownBrowserPreviewExtension
import org.intellij.plugins.markdown.ui.preview.BrowserPipe
import org.intellij.plugins.markdown.ui.preview.MarkdownHtmlPanel
import org.intellij.plugins.markdown.ui.preview.ResourceProvider

/** Serves the bar's stylesheet and script to the preview page, and nothing else. */
internal object ReadingBarResources : ResourceProvider {
    private val types = mapOf(
        ReadingBarExtension.SCRIPT to "application/javascript",
        ReadingBarExtension.STYLE to "text/css",
    )

    override fun canProvide(resourceName: String): Boolean = resourceName in types

    override fun loadResource(resourceName: String): ResourceProvider.Resource? {
        val type = types[resourceName] ?: return null
        val bytes = ReadingBarResources::class.java.getResourceAsStream("/$resourceName")?.use { it.readBytes() }
            ?: return null
        return ResourceProvider.Resource(bytes, type)
    }
}

/**
 * Puts the reading bar into one built-in Markdown preview: injects the
 * stylesheet and script, and relays settings between the page and
 * [ReadingSettings] over the preview's message pipe.
 */
class ReadingBarExtension(private val panel: MarkdownHtmlPanel) : MarkdownBrowserPreviewExtension {
    private val pipe: BrowserPipe? = panel.browserPipe

    private val onReady = handler { sendState(ReadingSettings.getInstance().current) }
    private val onChange = handler { data ->
        // Garbage from the page is dropped here; valid input is clamped inside update().
        ReadingState.fromJson(data)?.let(ReadingSettings.getInstance()::update)
    }
    private val onEdit = handler {
        val project = panel.project
        val file = panel.virtualFile
        if (project != null && file != null) ReadingLayout.showEditor(project, file)
    }

    init {
        if (pipe != null) {
            pipe.subscribe(MSG_READY, onReady)
            pipe.subscribe(MSG_CHANGE, onChange)
            pipe.subscribe(MSG_EDIT, onEdit)
            // The bus fires for changes made in any preview, including this one;
            // the page ignores a state equal to what it already shows.
            ApplicationManager.getApplication().messageBus.connect(this)
                .subscribe(ReadingSettings.TOPIC, ReadingSettings.Listener(::sendState))
        }
    }

    override val priority: MarkdownBrowserPreviewExtension.Priority
        get() = MarkdownBrowserPreviewExtension.Priority.AFTER_ALL

    override val scripts: List<String> = listOf(SCRIPT)
    override val styles: List<String> = listOf(STYLE)
    override val resourceProvider: ResourceProvider = ReadingBarResources

    private fun sendState(state: ReadingState) {
        pipe?.send(MSG_STATE, state.toJson(FontCatalog.families()))
    }

    override fun dispose() {
        pipe?.removeSubscription(MSG_READY, onReady)
        pipe?.removeSubscription(MSG_CHANGE, onChange)
        pipe?.removeSubscription(MSG_EDIT, onEdit)
    }

    // BrowserPipe.Handler is a plain Kotlin interface, so no lambda conversion.
    private fun handler(action: (String) -> Unit): BrowserPipe.Handler = object : BrowserPipe.Handler {
        override fun processMessageReceived(data: String): Boolean {
            action(data)
            return true
        }
    }

    class Provider : MarkdownBrowserPreviewExtension.Provider {
        override fun createBrowserExtension(panel: MarkdownHtmlPanel): MarkdownBrowserPreviewExtension {
            // Warm the font list off the UI thread before the page asks for it.
            ApplicationManager.getApplication().executeOnPooledThread { FontCatalog.families() }
            return ReadingBarExtension(panel)
        }
    }

    companion object {
        const val SCRIPT = "mdreader/bar.js"
        const val STYLE = "mdreader/bar.css"

        /** Page → IDE: the bar is up and wants the current state. */
        const val MSG_READY = "mdreader.ready"

        /** Page → IDE: a control changed; payload is the state as JSON. */
        const val MSG_CHANGE = "mdreader.change"

        /** Page → IDE: the Edit button was clicked. */
        const val MSG_EDIT = "mdreader.edit"

        /** IDE → page: the state to show, with resolved width and the font list. */
        const val MSG_STATE = "mdreader.state"
    }
}
