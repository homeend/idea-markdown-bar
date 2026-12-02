# Markdown reading bar — design

Date: 2026-12-02. Status: awaiting approval.

## Intent

The owner writes Markdown specs in JetBrains IDEs and reads them through
before handing them to a coding agent. The built-in preview renders the
content (including Mermaid and PlantUML) but stretches text across the whole
pane, hides font size in a context menu, has no font choice, and offers no
one-step switch between "read it rendered" and "edit it".

This plugin adds reading controls to the built-in Markdown preview, on the
preview itself, and a one-step toggle between rendered-only and edit.

## Goals

1. **Fixed text width** (most important): the rendered text column is capped
   and centred, set from a control on the preview. Presets plus a free
   character count.
2. **Font size** control on the preview.
3. **Font family** selection on the preview.
4. **Reading toggle**: one action (shortcut + visible button) switches the
   current Markdown file to rendered-only; the same action, or an `Edit`
   button on the bar, switches back to editor-only.
5. Choices persist across files, projects and IDE restarts.

## Non-goals

- Rendering Markdown, Mermaid or PlantUML ourselves. The IDE does it.
- Installing Graphviz or any other external tool. Deferred; a possible
  follow-up if a PlantUML diagram reports a missing `dot`.
- Support for IDEs older than 2026.2.
- Marketplace publication, signing, licensing, build variants.
- A settings page. Everything is on the bar.

## Anti-goals

- Controls that live only in Settings or a context menu.
- Breaking what the built-in preview already does: scroll sync in split
  mode, find in preview, link navigation, diagram rendering, theme colours.
- The bar or the width cap leaking into exported HTML/PDF.

## Constraints

- Target: IntelliJ-platform IDEs 2026.2+ (`sinceBuild = "262"`, open-ended
  until-build). The owner runs IDEA, GoLand, CLion and PhpStorm 2026.2/2026.3
  on Windows; the repo and Gradle run in WSL.
- Depends on the bundled Markdown plugin (`org.intellij.plugins.markdown`).
- The preview has no toolbar a plugin can add actions to (verified in the
  263.7307 jars: `Markdown.Toolbar.Left/Right` are not referenced by any
  class; `Markdown.PreviewGroup` is the preview context menu).
- The hook for injecting CSS/JS is the
  `org.intellij.markdown.browserPreviewExtensionProvider` extension point
  (`MarkdownBrowserPreviewExtension.Provider`). Its interface is identical in
  242 and 263 and is annotated `@ApiStatus.Obsolete` (not Internal).
  `MarkdownHtmlPanel` and `ResourceProvider` are `@ApiStatus.Experimental`.
  `CodeFenceGeneratingProvider` is `@ApiStatus.Internal` — do not use it.
- An experimental Compose-based preview exists behind the registry key
  `enable.markdown.compose.preview.renderer.choice` (default off). The bar
  only works in the JCEF preview; with the Compose renderer it is simply
  absent. Accepted.

## Approaches

1. **Add-on to the built-in preview — chosen.** Inject a bar and CSS into
   the rendered page through the browser-preview extension point; add a
   toggle action over the existing Editor/Preview layouts. Small; keeps
   everything the built-in preview does. Cost: relies on an Obsolete hook,
   and the bar is HTML in the page, not a native IDE toolbar.
2. **Own reading view.** A separate editor with a native toolbar and its own
   JCEF panel. Full control, but re-implements diagram rendering, scroll
   position, search and links. Several times the work for the same result.
3. **Custom CSS only.** `max-width` in Settings covers width, but puts no
   controls on the preview, which is the point of the request.

The owner picked 1.

## Design

### The bar

A slim bar pinned to the top of the rendered page (it stays visible while
scrolling), shown whenever the JCEF preview is visible, in both split and
preview-only layouts:

```
Width: [ A4 ▾ ] [ 80 ] ch    Size: [ − ] 15 [ + ]    Font: [ Default ▾ ]    [ Edit ]
```

- **Width presets:** A4 (160 mm text column, i.e. A4 with 25 mm margins),
  Narrow (66 ch), Medium (80 ch), Wide (100 ch), Full (no cap). The number
  field sets a custom character count (`max-width: Nch`), range 40–200;
  typing a number switches the preset to "Custom".
- **Size:** − / + in 1 px steps, range 8–32, with the current value shown.
  Clicking the value resets to the default.
- **Font:** "Default" (the preview's own font) followed by the fonts
  installed on the machine, supplied by the IDE side.
- **Edit:** switches the file to editor-only (same as the toggle action).
- The bar takes its colours from the page so it follows light/dark themes.
- The bar is hidden in print/export (`@media print`), and the width cap too.

Layout rules applied by the injected CSS:

- The text column is centred with the chosen max width.
- Wide content does not get squeezed: code blocks and tables scroll
  horizontally inside the column; images and diagrams scale down to fit
  (`max-width: 100%`).
- Font family and size apply to body text; code keeps its monospace font and
  scales with the size.

These are builder's calls on exact CSS; the built-in preview's own font-size
setting is left alone (ours overrides it through CSS, with no dependency on
the Markdown plugin's settings classes).

### Settings

One application-level persisted state: width mode (preset id or custom),
custom character count, font size (or "default"), font family (or
"default"). Defaults on first run: Medium (80 ch), default size, default
font. Changing a control applies immediately to every open preview and is
saved. Settings are stored per IDE product (normal IDE settings), not
shared between IDEA, GoLand and the others (author's call).

"Default" size means the preview's own size: the page reads its computed
size and steps from there, so no Markdown-plugin settings class is needed
(author's call).

### IDE ↔ page communication

- The page learns the current settings and the font list from the IDE when
  it loads, and receives updates when settings change elsewhere (another
  open preview). The preview panel's `BrowserPipe` and/or a dynamically
  generated resource from the extension's `ResourceProvider` are the
  available mechanisms; the choice is the builder's.
- The page reports control changes and the `Edit` click to the IDE through
  the `BrowserPipe`.
- The preview re-renders its body on every edit; the bar and applied styles
  must survive those updates without flicker.

### Reading toggle

- Action "Toggle Markdown Reading View", enabled when the selected editor is
  a Markdown file's editor-with-preview (`TextEditorWithPreview`).
  - Not in preview-only → switch to preview-only.
  - In preview-only → switch to editor-only.
- Default shortcut: `Alt+Shift+R` (builder may change it if it collides with
  a default keymap entry on Windows; the owner can rebind it in Keymap).
- A button for the action in the editor's top-right floating toolbar for
  Markdown files if that toolbar can be extended on 262/263; otherwise in
  the editor context menu and the main toolbar's editor-tab actions. The
  `Edit` button on the bar is always there for the way back.

### Identity and project setup

- Plugin name **MdReader**, id `dev.mdreader`, Kotlin package `dev.mdreader`
  (author's call; the id is only frozen once published, which is a non-goal).
- Project lives in `/work/idea-md`, a new git repository.
- Build skeleton copied from `/work/git-focus`: Gradle wrapper 9.6.1,
  IntelliJ Platform Gradle plugin 2.18.0, Kotlin 2.3.21, JVM toolchain 21,
  `dist.sh` / `test.sh`, `.gitignore`. The JDK 17–23 guard exists only in
  git-focus's `dist.sh`; add the same guard to `test.sh` here.
  Left out: build variants, product descriptor, signing/publishing blocks,
  language-plugin dependencies, `.sdkmanrc` (it pins Java 25, which the
  build rejects).
- Compile base: IntelliJ IDEA 2026.2.x with
  `bundledPlugin("org.intellij.plugins.markdown")`. Kotlin api/language
  version: whatever 2026.2 bundles (no 1.9 pin needed).
- Plugin Verifier configured for 262 and 263.

### Testing

- Unit tests: settings state round-trip; generation of the CSS/values from
  settings (presets, custom width, bounds clamping); toggle logic over
  layouts.
- `verifyPlugin` green on 262 and 263.
- A short manual smoke checklist in `docs/smoke-checklist.md` (the page
  behaviour cannot be covered by unit tests): bar shows in split and
  preview-only; each control applies and persists across restart; two open
  previews stay in sync; typing in split mode keeps the bar and scroll sync;
  Mermaid and PlantUML still render and scale; dark/light theme; toggle
  shortcut and `Edit` button; exported HTML has no bar.
- End of work: `./dist.sh` produces the zip to install from disk.

## Left to the builder

- Exact CSS and bar markup; how the bar survives preview updates.
- Mechanism for passing settings/fonts into the page.
- Where the toggle button ends up if the floating toolbar is not extendable.
- Final shortcut if `Alt+Shift+R` collides.
