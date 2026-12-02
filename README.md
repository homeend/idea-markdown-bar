# Markdown Bar

Reading controls for the built-in Markdown preview in JetBrains IDEs.

- **Reading bar** at the top of the rendered page:
  - **Width** — A4 (160 mm column), Narrow (66), Medium (80), Wide (100 characters), Full,
    or any character count from 40 to 200.
  - **Size** — `−` / `+` in 1 px steps (8–32); click the number to return to the preview's default.
  - **Font** — "Default" or any font installed on the machine.
  - **Edit** — back to the editor.
- **Toggle Markdown Reading View** (`Ctrl+Alt+Shift+R`, also in the editor and tab
  right-click menus): rendered-only ↔ editor-only. Rebind it in Settings → Keymap.

Choices apply to every Markdown preview and are remembered per IDE.

## Requirements

- An IntelliJ-platform IDE 2026.2 or later with the bundled Markdown plugin.
- The default (JCEF) preview. Mermaid and PlantUML are rendered by the IDE itself.

## Install

`./dist.sh` builds `build/distributions/idea-markdown-bar-<version>.zip`. In the IDE:
Settings → Plugins → gear icon → Install Plugin from Disk…

## Develop

- `./test.sh` — test suite. `./dist.sh [deploy-dir]` — build the zip.
- Both need a JDK 17–23 (sdkman's 21 is picked up automatically).
- `./gradlew verifyPlugin` — compatibility check against 2026.2 and 2026.3.
- `docs/smoke-checklist.md` — the manual check of the bar in a real IDE.

## Known limits

- The bar does not appear with the experimental Compose preview renderer.
- It relies on the Markdown plugin's browser-preview extension point, which JetBrains
  marks as obsolete; a future IDE may replace it.
- The editor's own layout buttons cannot be extended, so on the editor side the
  toggle is a shortcut and a context-menu entry, not a toolbar button.
