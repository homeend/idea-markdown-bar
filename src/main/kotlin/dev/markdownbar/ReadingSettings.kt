package dev.markdownbar

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.util.messages.Topic

/** The one set of reading choices, shared by every preview in this IDE. */
@Service(Service.Level.APP)
@State(name = "MarkdownBarSettings", storages = [Storage("markdownbar.xml")])
class ReadingSettings : PersistentStateComponent<ReadingState> {
    @Volatile
    private var state = ReadingState()

    /** Always normalized; a copy, so callers cannot change the stored value behind [update]. */
    val current: ReadingState
        get() = state.copy()

    /** Stores [newState] and tells every open preview, unless nothing actually changed. */
    fun update(newState: ReadingState) {
        val normalized = newState.normalized()
        // Changes arrive from browser threads of several previews at once.
        synchronized(this) {
            if (normalized == state) return
            state = normalized
        }
        ApplicationManager.getApplication().messageBus.syncPublisher(TOPIC).readingStateChanged(normalized.copy())
    }

    override fun getState(): ReadingState = state.copy()

    override fun loadState(loaded: ReadingState) {
        state = loaded.normalized()
    }

    fun interface Listener {
        fun readingStateChanged(state: ReadingState)
    }

    companion object {
        @JvmField
        val TOPIC: Topic<Listener> = Topic.create("Markdown Bar reading settings", Listener::class.java)

        fun getInstance(): ReadingSettings = service()
    }
}
