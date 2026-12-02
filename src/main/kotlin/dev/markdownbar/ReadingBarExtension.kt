package dev.markdownbar

import com.intellij.openapi.application.ApplicationManager
import org.intellij.plugins.markdown.extensions.MarkdownBrowserPreviewExtension
import org.intellij.plugins.markdown.ui.preview.BrowserPipe
import org.intellij.plugins.markdown.ui.preview.MarkdownHtmlPanel
import org.intellij.plugins.markdown.ui.preview.ResourceProvider

/**
 * Serves the bar's script to the preview page. The stylesheet and the current
 * settings travel inside the script: a linked stylesheet would be inlined into
 * exported HTML, and settings that arrive later would make the page reflow.
 */
internal object ReadingBarResources : ResourceProvider {
    private const val CSS_PLACEHOLDER = "\"MARKDOWNBAR_CSS_PLACEHOLDER\""
    private const val STATE_PLACEHOLDER = "\"MARKDOWNBAR_STATE_PLACEHOLDER\""
    private const val CSS_PATH = "markdownbar/bar.css"

    override fun canProvide(resourceName: String): Boolean =
        resourceName == ReadingBarExtension.SCRIPT || resourceName == CSS_PATH

    override fun loadResource(resourceName: String): ResourceProvider.Resource? = when (resourceName) {
        // Kept servable for inspection; the page itself never links it.
        CSS_PATH -> read(CSS_PATH)?.let { ResourceProvider.Resource(it.toByteArray(Charsets.UTF_8), "text/css") }
        ReadingBarExtension.SCRIPT -> script()?.let {
            ResourceProvider.Resource(it.toByteArray(Charsets.UTF_8), "application/javascript")
        }
        else -> null
    }

    private fun script(): String? {
        val js = read(ReadingBarExtension.SCRIPT) ?: return null
        val css = read(CSS_PATH) ?: return null
        return js
            .replace(CSS_PLACEHOLDER, asciiJsString(css))
            .replace(STATE_PLACEHOLDER, asciiJsString(initialState()))
    }

    // Null outside a running IDE (plain unit tests): the page then starts from defaults.
    private fun initialState(): String {
        val app = ApplicationManager.getApplication() ?: return ""
        return try {
            app.getService(ReadingSettings::class.java)?.current?.toJson(FontCatalog.families()).orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    // A JS string literal with every non-ASCII character escaped: the preview
    // serves scripts without a charset, so raw non-ASCII text would be garbled.
    private fun asciiJsString(text: String): String {
        val quoted = com.google.gson.JsonPrimitive(text).toString()
        return buildString(quoted.length) {
            for (c in quoted) if (c.code < 128) append(c) else append("\\u%04x".format(c.code))
        }
    }

    private fun read(name: String): String? =
        ReadingBarResources::class.java.getResourceAsStream("/$name")?.use { String(it.readBytes(), Charsets.UTF_8) }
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
        val settings = ReadingSettings.getInstance()
        ReadingState.fromJson(data, settings.current)?.let(settings::update)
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
            // the page ignores echoes of its own changes.
            ApplicationManager.getApplication().messageBus.connect(this)
                .subscribe(ReadingSettings.TOPIC, ReadingSettings.Listener(::sendState))
        }
    }

    override val priority: MarkdownBrowserPreviewExtension.Priority
        get() = MarkdownBrowserPreviewExtension.Priority.AFTER_ALL

    override val scripts: List<String> = INJECTED_SCRIPTS
    override val styles: List<String> = INJECTED_STYLES
    override val resourceProvider: ResourceProvider = ReadingBarResources

    private fun sendState(state: ReadingState) {
        try {
            pipe?.send(MSG_STATE, state.toJson(FontCatalog.families()))
        } catch (_: IllegalStateException) {
            // This preview was closed while another one was changing settings.
        }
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
        const val SCRIPT = "markdownbar/bar.js"

        val INJECTED_SCRIPTS: List<String> = listOf(SCRIPT)

        /** Deliberately empty: see [ReadingBarResources]. */
        val INJECTED_STYLES: List<String> = emptyList()

        /** Page → IDE: the bar is up and wants the current state. */
        const val MSG_READY = "markdownbar.ready"

        /** Page → IDE: a control changed; payload is the state as JSON. */
        const val MSG_CHANGE = "markdownbar.change"

        /** Page → IDE: the Edit button was clicked. */
        const val MSG_EDIT = "markdownbar.edit"

        /** IDE → page: the state to show, with resolved width and the font list. */
        const val MSG_STATE = "markdownbar.state"
    }
}
