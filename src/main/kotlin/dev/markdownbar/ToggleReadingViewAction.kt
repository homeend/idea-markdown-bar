package dev.markdownbar

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.PlatformCoreDataKeys
import com.intellij.openapi.project.DumbAwareAction

/** One step between the rendered view and the editor for the current Markdown file. */
class ToggleReadingViewAction : DumbAwareAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = splitEditor(e) != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val split = splitEditor(e) ?: return
        ReadingLayout.apply(split, ReadingLayout.next(split.getLayout()))
    }

    private fun splitEditor(e: AnActionEvent) =
        ReadingLayout.markdownSplitEditor(e.getData(PlatformCoreDataKeys.FILE_EDITOR))
}
