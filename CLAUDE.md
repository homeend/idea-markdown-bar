# Markdown Bar — project notes for Claude

IntelliJ-platform plugin (id `dev.markdownbar`, package `dev.markdownbar`). It adds a
reading bar (text width, font size, font family) to the built-in Markdown
preview and a toggle between rendered-only and editor-only. Design:
`docs/superpowers/specs/2026-12-02-markdown-reading-bar-design.md`.

## Commands

- `./test.sh` — full test suite (extra args pass to Gradle).
- `./dist.sh [deploy-dir]` — build the installable zip; with a dir, wipe it and copy the zip in.
- Both need a JDK 17–23 (21 via sdkman is picked automatically; Java 25 is rejected).

## Constraints

- `sinceBuild = "262"`, no until-build. Compile base IntelliJ IDEA 2026.2.5.
- From the Markdown plugin use only `MarkdownBrowserPreviewExtension` (+ `Provider`,
  `Priority`), `MarkdownHtmlPanel`, `BrowserPipe`, `ResourceProvider`. Never
  `CodeFenceGeneratingProvider` (internal) or the Markdown plugin's settings classes.
- No settings page: every control is on the bar. No rendering of our own, no
  external-tool installs.
- Width presets are fixed: a4 = 160mm, narrow = 66ch, medium = 80ch, wide = 100ch,
  full = no cap, custom = 40..200ch. Font size 8..32px, 0 = preview default.
- The bar and the width cap must not apply under `@media print`.
- The page behaviour cannot be unit-tested; `docs/smoke-checklist.md` is the gate.

## Workflow

- Feature work on a `feat/<name>` branch; never merge to `main` without the owner's OK.
- Run `./gradlew verifyPlugin` before handing over a build.
