# MdReader (Markdown reading bar) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An IntelliJ-platform plugin that adds width / font-size / font-family controls to the built-in Markdown preview and a one-step toggle between rendered-only and editor-only.

**Architecture:** A `MarkdownBrowserPreviewExtension` injects one CSS file and one script into the built-in JCEF preview. The script draws a bar outside `<body>` and applies settings as CSS variables on `:root`; it talks to the IDE over the preview's `BrowserPipe`. Settings live in one application-level `PersistentStateComponent` and are broadcast on the application message bus so every open preview stays in sync. A plain `AnAction` flips `TextEditorWithPreview.Layout`.

**Tech Stack:** Kotlin 2.3.21, Gradle 9.6.1, IntelliJ Platform Gradle plugin 2.18.0, JVM toolchain 21, JUnit 4, Gson (bundled with the platform), vanilla JS/CSS.

**Spec:** `docs/superpowers/specs/2026-12-02-markdown-reading-bar-design.md`

## Global Constraints

- `sinceBuild = "262"`, no until-build. Compile base `intellijIdea("2026.2.5")`, `bundledPlugin("org.intellij.plugins.markdown")`.
- Plugin name `MdReader`, id `dev.mdreader`, package `dev.mdreader`.
- From the Markdown plugin use only: `MarkdownBrowserPreviewExtension` (+`.Provider`, `.Priority`), `MarkdownHtmlPanel`, `BrowserPipe`, `ResourceProvider`. Never `CodeFenceGeneratingProvider`, never the Markdown plugin's settings classes.
- No settings page, no Graphviz/external-tool install, no rendering of our own.
- Width presets, exact: `a4` → `160mm`, `narrow` → `66ch`, `medium` → `80ch`, `wide` → `100ch`, `full` → no cap, `custom` → `<N>ch` with N clamped to 40..200. Default `medium`.
- Font size: 1 px steps, clamped 8..32; `0` means "preview default". Font family: `""` means "preview default".
- The bar and the width cap must not apply under `@media print`.
- JDK 17–23 only for Gradle (21 is installed under `~/.sdkman/candidates/java/21*`); do not copy `.sdkmanrc`.
- Git: work on branch `feat/reading-bar`; never merge to `main` without the owner's explicit OK. Commit messages end with the attribution lines given in the session.
- Never kill or restart shared processes (tmux server, WSL, the owner's IDEs, other Gradle daemons).

## Review Focus

1. **Font family names containing quotes, backslashes, `;` or `}`** — must not break or inject CSS; expected: applied as one safely quoted family or ignored. (Task 2 test, Task 4 JS uses `style.setProperty`, never string-built `<style>`.)
2. **Malformed or hostile messages from the page** (not JSON, wrong types, out-of-range numbers, unknown width mode) — expected: ignored or clamped, never an exception, never persisted garbage. (Task 2 tests.)
3. **Persisted state with out-of-range or unknown values** (hand-edited XML, older version) — expected: normalised on load. (Task 2 test.)
4. **The preview re-rendering its body on every keystroke** — expected: bar stays, no flicker, values stay applied. (Task 4: bar is attached to `document.documentElement`, plus smoke item.)
5. **Toggle invoked where there is no Markdown split editor** (non-Markdown file, diff view, no editor) — expected: action disabled, no exception. (Task 5 test.)

---

## File Structure

```
build.gradle.kts, settings.gradle.kts, gradle.properties, gradlew*, gradle/wrapper/*
dist.sh, test.sh, .gitignore, CLAUDE.md, README.md
src/main/resources/META-INF/plugin.xml
src/main/resources/mdreader/bar.css          bar look + column layout from CSS variables
src/main/resources/mdreader/bar.js           bar DOM, events, applies state, pipe messages
src/main/kotlin/dev/mdreader/ReadingState.kt       data + normalisation + width mapping + JSON
src/main/kotlin/dev/mdreader/ReadingSettings.kt    app service, persistence, change topic
src/main/kotlin/dev/mdreader/FontCatalog.kt        installed font family names, cached
src/main/kotlin/dev/mdreader/ReadingBarExtension.kt preview extension + provider + resources
src/main/kotlin/dev/mdreader/ReadingLayout.kt      layout decision + apply to an editor
src/main/kotlin/dev/mdreader/ToggleReadingViewAction.kt
src/test/kotlin/dev/mdreader/ReadingStateTest.kt
src/test/kotlin/dev/mdreader/ReadingSettingsTest.kt
src/test/kotlin/dev/mdreader/ReadingBarResourcesTest.kt
src/test/kotlin/dev/mdreader/ReadingLayoutTest.kt
docs/smoke-checklist.md
```

---

### Task 1: Project skeleton that builds an installable (empty) plugin

**Files:**
- Create: `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `.gitignore`, `dist.sh`, `test.sh`, `CLAUDE.md`, `src/main/resources/META-INF/plugin.xml`
- Copy from `/work/git-focus`: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`

**Interfaces:**
- Produces: `./test.sh` (runs `./gradlew test --rerun "$@"`), `./dist.sh [deploy-dir]` (runs `buildPlugin`, prints the zip), plugin id `dev.mdreader`.

- [ ] **Step 1: `git init -b main` in `/work/idea-md`, commit the existing `docs/` as the first commit, then `git switch -c feat/reading-bar`.**

- [ ] **Step 2: Copy the Gradle wrapper files and `.gitignore` from `/work/git-focus`; write `settings.gradle.kts` (`rootProject.name = "mdreader"`) and `gradle.properties` (same three lines as git-focus).**

- [ ] **Step 3: Write `build.gradle.kts`.** Plugins: `java`, `kotlin("jvm") version "2.3.21"`, `org.jetbrains.intellij.platform` version `2.18.0`. `group = "dev.mdreader"`, `version = "0.1.0"`. Repositories: `mavenCentral()` + `intellijPlatform { defaultRepositories() }`. Dependencies: `intellijIdea("2026.2.5")`, `bundledPlugin("org.intellij.plugins.markdown")`, `testFramework(TestFrameworkType.Platform)`, `testImplementation("junit:junit:4.13.2")`. `intellijPlatform { pluginConfiguration { id/name/version; ideaVersion { sinceBuild = "262"; untilBuild = provider { null } } }; buildSearchableOptions = false; pluginVerification { ides { two `select` blocks, `IntelliJPlatformType.IntellijIdea`, RELEASE channel, 262..262.* and 263..263.* } } }`. `kotlin { jvmToolchain(21) }` with no api/language pin. If `intellijIdea("2026.2.5")` does not resolve, use the exact version string git-focus's verifier already cached (`idea-2026.2.5` under `~/.gradle/caches`).

- [ ] **Step 4: Write `plugin.xml`:** id `dev.mdreader`, name `MdReader`, vendor, one-paragraph description, `<depends>com.intellij.modules.platform</depends>`, `<depends>org.intellij.plugins.markdown</depends>`. No extensions yet.

- [ ] **Step 5: Write `dist.sh` and `test.sh`** from the git-focus versions, with "GitFocus" renamed. Put the JDK guard from git-focus `dist.sh` (reject missing `JAVA_HOME` or Java 24+, fall back to `~/.sdkman/candidates/java/21*` then `17*`) into **both** scripts. `chmod +x`.

- [ ] **Step 6: Write `CLAUDE.md`** (short): what the plugin is, the Global Constraints above, `./test.sh` / `./dist.sh`, branch rule.

- [ ] **Step 7: Verify.** Run: `./dist.sh`. Expected: `BUILD SUCCESSFUL` and one `build/distributions/mdreader-0.1.0.zip` listed.

- [ ] **Step 8: Commit** (`build: project skeleton`).

---

### Task 2: Reading state — model, normalisation, width mapping, JSON, persistence

**Files:**
- Create: `src/main/kotlin/dev/mdreader/ReadingState.kt`, `src/main/kotlin/dev/mdreader/ReadingSettings.kt`
- Test: `src/test/kotlin/dev/mdreader/ReadingStateTest.kt`, `src/test/kotlin/dev/mdreader/ReadingSettingsTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class ReadingState(
      var widthMode: String = "medium",   // a4|narrow|medium|wide|full|custom
      var customChars: Int = 80,
      var fontSize: Int = 0,              // 0 = preview default
      var fontFamily: String = "",        // "" = preview default
  ) {
      fun normalized(): ReadingState
      fun maxWidthCss(): String?          // "160mm" | "66ch" | "80ch" | "100ch" | "<N>ch" | null
      fun toJson(fonts: List<String>): String   // {"widthMode":..,"customChars":..,"fontSize":..,"fontFamily":..,"maxWidth":..|null,"fonts":[..]}
      companion object {
          const val MIN_CHARS = 40; const val MAX_CHARS = 200
          const val MIN_FONT = 8;  const val MAX_FONT = 32
          val WIDTH_MODES: List<String>
          fun fromJson(json: String): ReadingState?   // null when not a JSON object; result is normalized
      }
  }

  @Service(Service.Level.APP)
  @State(name = "MdReaderSettings", storages = [Storage("mdreader.xml")])
  class ReadingSettings : PersistentStateComponent<ReadingState> {
      val current: ReadingState                 // always normalized copy
      fun update(newState: ReadingState)        // normalizes, stores, publishes if changed
      companion object {
          fun getInstance(): ReadingSettings
          val TOPIC: Topic<Listener>            // application bus
      }
      fun interface Listener { fun readingStateChanged(state: ReadingState) }
  }
  ```

- [ ] **Step 1: Write the failing tests in `ReadingStateTest` (plain JUnit 4):**

```kotlin
@Test fun `width presets map to exact css`() {
    assertEquals("160mm", ReadingState(widthMode = "a4").maxWidthCss())
    assertEquals("66ch", ReadingState(widthMode = "narrow").maxWidthCss())
    assertEquals("80ch", ReadingState(widthMode = "medium").maxWidthCss())
    assertEquals("100ch", ReadingState(widthMode = "wide").maxWidthCss())
    assertNull(ReadingState(widthMode = "full").maxWidthCss())
    assertEquals("120ch", ReadingState(widthMode = "custom", customChars = 120).maxWidthCss())
}
@Test fun `normalized clamps and repairs`() {
    val s = ReadingState("bogus", 5, 99, "  Georgia  ").normalized()
    assertEquals(ReadingState("medium", 40, 32, "Georgia"), s)
    assertEquals(200, ReadingState(customChars = 9999).normalized().customChars)
    assertEquals(8, ReadingState(fontSize = 3).normalized().fontSize)
    assertEquals(0, ReadingState(fontSize = 0).normalized().fontSize)   // default stays default
    assertEquals(0, ReadingState(fontSize = -4).normalized().fontSize)
}
@Test fun `font family with css-breaking characters is dropped`() {
    for (bad in listOf("a\"b", "a'b", "a\\b", "a;b", "a}b", "a{b", "a<b", "x".repeat(300), "a\nb"))
        assertEquals("", ReadingState(fontFamily = bad).normalized().fontFamily)
    assertEquals("JetBrains Mono", ReadingState(fontFamily = "JetBrains Mono").normalized().fontFamily)
}
@Test fun `json round trip`() {
    val s = ReadingState("custom", 120, 16, "Georgia")
    assertEquals(s, ReadingState.fromJson(s.toJson(listOf("Arial", "Georgia"))))
    val parsed = com.google.gson.JsonParser.parseString(s.toJson(listOf("Arial"))).asJsonObject
    assertEquals("120ch", parsed["maxWidth"].asString)
    assertEquals("Arial", parsed["fonts"].asJsonArray[0].asString)
    assertTrue(com.google.gson.JsonParser.parseString(ReadingState("full").toJson(emptyList())).asJsonObject["maxWidth"].isJsonNull)
}
@Test fun `fromJson tolerates garbage`() {
    assertNull(ReadingState.fromJson("not json"))
    assertNull(ReadingState.fromJson("[1,2]"))
    assertNull(ReadingState.fromJson(""))
    assertEquals(ReadingState(), ReadingState.fromJson("{}"))
    assertEquals(ReadingState(), ReadingState.fromJson("""{"widthMode":7,"customChars":"x","fontSize":null,"fontFamily":{}}"""))
    assertEquals(200, ReadingState.fromJson("""{"widthMode":"custom","customChars":1e9}""")!!.customChars)
}
```

- [ ] **Step 2: Run `./test.sh --tests "dev.mdreader.ReadingStateTest"`. Expected: compilation failure (unresolved `ReadingState`).**

- [ ] **Step 3: Implement `ReadingState`.** `normalized()`: unknown mode → `"medium"`; chars clamped 40..200; font size `<= 0` → `0`, otherwise clamped 8..32; family trimmed, and set to `""` if longer than 100 chars or containing any character outside letters, digits, space, `-`, `_`, `.`, `,`, `(`, `)`, `+`, `&`. JSON via `com.google.gson` (`JsonObject`/`JsonParser`), each field read defensively (wrong type → default; numbers read as double then clamped before `toInt()`).

- [ ] **Step 4: Run the same test command. Expected: PASS.**

- [ ] **Step 5: Write the failing tests in `ReadingSettingsTest` (`BasePlatformTestCase`):**

```kotlin
fun `test update normalizes stores and publishes once`() {
    val settings = ReadingSettings.getInstance()
    val seen = mutableListOf<ReadingState>()
    ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
        .subscribe(ReadingSettings.TOPIC, ReadingSettings.Listener { seen += it })
    settings.update(ReadingState("custom", 9999, 16, "Georgia"))
    assertEquals(ReadingState("custom", 200, 16, "Georgia"), settings.current)
    settings.update(ReadingState("custom", 200, 16, "Georgia"))   // no change
    assertEquals(1, seen.size)
}
fun `test loadState normalizes hand-edited values`() {
    val settings = ReadingSettings()
    settings.loadState(ReadingState("nope", -1, 500, "a\"b"))
    assertEquals(ReadingState("medium", 40, 32, ""), settings.current)
}
fun `test state survives xml serialization`() {
    val s = ReadingState("a4", 90, 18, "Georgia")
    val element = com.intellij.util.xmlb.XmlSerializer.serialize(s)
    assertEquals(s, com.intellij.util.xmlb.XmlSerializer.deserialize(element, ReadingState::class.java))
}
```
Reset to `ReadingState()` in `tearDown` so tests do not leak into each other.

- [ ] **Step 6: Run `./test.sh --tests "dev.mdreader.ReadingSettingsTest"`. Expected: FAIL (unresolved `ReadingSettings`).**

- [ ] **Step 7: Implement `ReadingSettings`** per the interface; `current` returns a copy; `update` publishes on `ApplicationManager.getApplication().messageBus.syncPublisher(TOPIC)` only when the normalized value differs. The `@Service` annotation registers it; add nothing to `plugin.xml`.

- [ ] **Step 8: Run `./test.sh`. Expected: all PASS.**

- [ ] **Step 9: Commit** (`feat: reading state and persisted settings`).

---

### Task 3: Preview extension — inject resources and wire the pipe

**Files:**
- Create: `src/main/kotlin/dev/mdreader/FontCatalog.kt`, `src/main/kotlin/dev/mdreader/ReadingBarExtension.kt`, `src/main/resources/mdreader/bar.css` (placeholder comment), `src/main/resources/mdreader/bar.js` (placeholder comment)
- Modify: `src/main/resources/META-INF/plugin.xml`
- Test: `src/test/kotlin/dev/mdreader/ReadingBarResourcesTest.kt`

**Interfaces:**
- Consumes: `ReadingSettings`, `ReadingState.toJson/fromJson` (Task 2); `ReadingLayout.showEditor(project, file)` (Task 5 — until then leave the `mdreader.edit` handler as a no-op with a `// wired in Task 5` note).
- Produces:
  ```kotlin
  object FontCatalog { fun families(): List<String> }   // sorted, distinct, only names that survive ReadingState normalisation; computed once, lazily
  class ReadingBarExtension(panel: MarkdownHtmlPanel) : MarkdownBrowserPreviewExtension, ResourceProvider {
      class Provider : MarkdownBrowserPreviewExtension.Provider
      companion object {
          const val SCRIPT = "mdreader/bar.js"; const val STYLE = "mdreader/bar.css"
          const val MSG_READY = "mdreader.ready"    // page → IDE, no payload
          const val MSG_CHANGE = "mdreader.change"  // page → IDE, payload = ReadingState JSON
          const val MSG_EDIT = "mdreader.edit"      // page → IDE, no payload
          const val MSG_STATE = "mdreader.state"    // IDE → page, payload = ReadingState.toJson(fonts)
      }
  }
  ```

- [ ] **Step 1: Write the failing test (`ReadingBarResourcesTest`, plain JUnit 4)** — exercises the resource half without a browser. Give `ReadingBarExtension` a secondary internal way to construct for tests: make resource loading a top-level `internal object ReadingBarResources : ResourceProvider` that the extension delegates to, and test that:

```kotlin
@Test fun `provides exactly its two resources`() {
    assertTrue(ReadingBarResources.canProvide("mdreader/bar.js"))
    assertTrue(ReadingBarResources.canProvide("mdreader/bar.css"))
    assertFalse(ReadingBarResources.canProvide("mdreader/../META-INF/plugin.xml"))
    assertFalse(ReadingBarResources.canProvide("other.js"))
    assertNotNull(ReadingBarResources.loadResource("mdreader/bar.js"))
    assertEquals("text/css", ReadingBarResources.loadResource("mdreader/bar.css")!!.type)
    assertNull(ReadingBarResources.loadResource("other.js"))
}
@Test fun `font catalog is sorted distinct and css-safe`() {
    val f = FontCatalog.families()
    assertEquals(f.distinct().sorted(), f)
    assertTrue(f.all { ReadingState(fontFamily = it).normalized().fontFamily == it })
}
```

- [ ] **Step 2: Run `./test.sh --tests "dev.mdreader.ReadingBarResourcesTest"`. Expected: compilation failure.**

- [ ] **Step 3: Implement.**
  - `FontCatalog.families()`: `GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames`, filtered/sorted, `by lazy`; return `emptyList()` on `HeadlessException` or any `Throwable` from AWT.
  - `ReadingBarResources`: serves the two classpath resources with `ResourceProvider.Resource(bytes, "application/javascript" | "text/css")`.
  - `ReadingBarExtension`: `priority = Priority.AFTER_ALL`, `scripts = listOf(SCRIPT)`, `styles = listOf(STYLE)`, `resourceProvider = this` (delegating). In `init`, if `panel.browserPipe` is non-null: subscribe three `BrowserPipe.Handler`s — `MSG_READY` → send state; `MSG_CHANGE` → `ReadingState.fromJson(data)?.let(ReadingSettings.getInstance()::update)`; `MSG_EDIT` → no-op for now. Connect to `ReadingSettings.TOPIC` on the application bus with `this` as parent disposable and push `MSG_STATE` on change. Handlers return `true`. Sending = `pipe.send(MSG_STATE, settings.current.toJson(FontCatalog.families()))`. `dispose()` removes the three subscriptions. First call to `FontCatalog.families()` must not happen on the EDT if it can be avoided: warm it from `Provider.createBrowserExtension` with `ApplicationManager.getApplication().executeOnPooledThread { FontCatalog.families() }`.
  - `plugin.xml`: `<extensions defaultExtensionNs="org.intellij.markdown"><browserPreviewExtensionProvider implementation="dev.mdreader.ReadingBarExtension$Provider"/></extensions>`.

- [ ] **Step 4: Run `./test.sh`. Expected: all PASS.**

- [ ] **Step 5: Commit** (`feat: preview extension wiring`).

---

### Task 4: The bar — CSS and script

**Files:**
- Modify: `src/main/resources/mdreader/bar.css`, `src/main/resources/mdreader/bar.js`
- Test: extend `src/test/kotlin/dev/mdreader/ReadingBarResourcesTest.kt`

**Interfaces:**
- Consumes: message tags and JSON shape from Task 3 / Task 2. Page-side pipe API (provided by the Markdown plugin): `window.__IntelliJTools.messagePipe.subscribe(tag, cb)` and `.post(tag, data)`.
- Produces: nothing consumed by other tasks.

- [ ] **Step 1: Add failing content tests** (cheap guards for the rules that matter most; behaviour itself is checked in Task 6):

```kotlin
private fun text(name: String) = String(ReadingBarResources.loadResource(name)!!.content, Charsets.UTF_8)
@Test fun `css hides bar and width cap in print`() {
    val print = text("mdreader/bar.css").substringAfter("@media print")
    assertTrue(print.contains("#mdreader-bar")); assertTrue(print.contains("display: none"))
    assertTrue(print.contains("max-width: none"))
}
@Test fun `script uses the agreed tags and never builds css text`() {
    val js = text("mdreader/bar.js")
    for (tag in listOf("mdreader.ready", "mdreader.change", "mdreader.edit", "mdreader.state")) assertTrue(tag, js.contains(tag))
    assertFalse(js.contains("innerHTML")); assertFalse(js.contains("createElement('style')")); assertFalse(js.contains("createElement(\"style\")"))
    assertTrue(js.contains("setProperty"))
}
```

- [ ] **Step 2: Run `./test.sh --tests "dev.mdreader.ReadingBarResourcesTest"`. Expected: FAIL.**

- [ ] **Step 3: Write `bar.css`.**
  - `:root` variables: `--mdreader-max-width` (unset = no cap), `--mdreader-font-size`, `--mdreader-font-family`, `--mdreader-bar-height: 30px`.
  - `body`: `max-width: var(--mdreader-max-width, none); margin-left: auto; margin-right: auto; padding-top: calc(var(--mdreader-bar-height) + 8px); box-sizing: content-box;` plus `font-size` / `font-family` only when the variable is set (use `var(--x, revert)` is not valid for this — instead toggle classes `mdreader-has-size` / `mdreader-has-font` on `<html>` and scope the two declarations to them).
  - `pre, table`: `overflow-x: auto; max-width: 100%` (`table` needs `display: block` to scroll). `img, svg`: `max-width: 100%; height: auto`. `code, pre`: keep their own family; `font-size: 0.9em` relative so they scale.
  - `#mdreader-bar`: `position: fixed; top: 0; left: 0; right: 0; height: var(--mdreader-bar-height); z-index: 2147483000; display: flex; gap: 14px; align-items: center; padding: 0 10px; font: 12px system-ui, sans-serif; background: Canvas; color: CanvasText; border-bottom: 1px solid color-mix(in srgb, CanvasText 20%, transparent);` Controls inherit colours; `Edit` button pushed right with `margin-left: auto`.
  - `@media print { #mdreader-bar { display: none; } body { max-width: none; padding-top: 0; } }`
  - If `Canvas`/`CanvasText` do not follow the IDE theme in the preview (check in Task 6), read `getComputedStyle(document.body)` background/colour in the script and set them on the bar instead.

- [ ] **Step 4: Write `bar.js`** — an IIFE, `"use strict"`, idempotent (returns early if `window.__mdreaderLoaded`).
  - Build the bar with `document.createElement` only and append it to `document.documentElement` (outside `<body>`, because the preview patches `<body>` on every update). Add a `MutationObserver` on `document.documentElement` (`childList`) that re-appends the bar if it is ever removed.
  - Controls: `<select id=mdreader-width>` with options A4 / Narrow (66) / Medium (80) / Wide (100) / Full / Custom; `<input type=number min=40 max=200 id=mdreader-chars>` + "ch"; buttons `−`, value label, `+`; `<select id=mdreader-font>` with "Default" then the fonts from the state message; `<button id=mdreader-edit>Edit</button>`.
  - `apply(state)`: `root.style.setProperty('--mdreader-max-width', state.maxWidth)` or `removeProperty` when null; font size → `--mdreader-font-size: <n>px` + class `mdreader-has-size`, or remove both when `0`; font family → `--mdreader-font-family: "<name>", <generic fallback>` set through `setProperty` + class, or remove. Then sync the controls to the state. The chars field shows the effective character count of the preset and is disabled for A4 and Full.
  - Size label shows `state.fontSize` or, when `0`, `Math.round(parseFloat(getComputedStyle(document.body).fontSize))`; `−`/`+` step from that shown number; clicking the label sets `0`.
  - Every control change builds the full state object `{widthMode, customChars, fontSize, fontFamily}`, applies it locally at once, and posts `mdreader.change` with `JSON.stringify(state)`. Typing in the chars field sets `widthMode: "custom"`; debounce it 150 ms.
  - `Edit` posts `mdreader.edit`.
  - Subscribe to `mdreader.state` (`JSON.parse` in try/catch; rebuild the font list only when it changed), then post `mdreader.ready`. If `window.__IntelliJTools.messagePipe` is not there yet, retry on `DOMContentLoaded` and then every 100 ms for up to 5 s.

- [ ] **Step 5: Run `./test.sh`. Expected: all PASS.**

- [ ] **Step 6: Commit** (`feat: reading bar in the preview`).

---

### Task 5: Reading toggle

**Files:**
- Create: `src/main/kotlin/dev/mdreader/ReadingLayout.kt`, `src/main/kotlin/dev/mdreader/ToggleReadingViewAction.kt`
- Modify: `src/main/resources/META-INF/plugin.xml`, `src/main/kotlin/dev/mdreader/ReadingBarExtension.kt` (wire `MSG_EDIT`)
- Test: `src/test/kotlin/dev/mdreader/ReadingLayoutTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  object ReadingLayout {
      fun next(current: TextEditorWithPreview.Layout): TextEditorWithPreview.Layout  // SHOW_PREVIEW → SHOW_EDITOR; anything else → SHOW_PREVIEW
      fun markdownSplitEditor(editor: FileEditor?): TextEditorWithPreview?           // non-null only for a TextEditorWithPreview whose file's FileType name is "Markdown"
      fun showEditor(project: Project, file: VirtualFile)                             // every open split editor of that file → SHOW_EDITOR, on the EDT
  }
  class ToggleReadingViewAction : DumbAwareAction()   // id "MdReader.ToggleReadingView"
  ```

- [ ] **Step 1: Write the failing tests (`ReadingLayoutTest`, `BasePlatformTestCase`):**

```kotlin
fun `test next layout`() {
    assertEquals(Layout.SHOW_PREVIEW, ReadingLayout.next(Layout.SHOW_EDITOR))
    assertEquals(Layout.SHOW_PREVIEW, ReadingLayout.next(Layout.SHOW_EDITOR_AND_PREVIEW))
    assertEquals(Layout.SHOW_EDITOR, ReadingLayout.next(Layout.SHOW_PREVIEW))
}
fun `test no split editor for null or non-markdown`() {
    assertNull(ReadingLayout.markdownSplitEditor(null))
    val txt = myFixture.configureByText("a.txt", "x").virtualFile
    val editors = FileEditorManager.getInstance(project).openFile(txt, false)
    assertNull(ReadingLayout.markdownSplitEditor(editors.firstOrNull()))
}
fun `test action is disabled without a markdown split editor`() {
    myFixture.configureByText("a.txt", "x")
    val presentation = myFixture.testAction(ToggleReadingViewAction())
    assertFalse(presentation.isEnabled)
}
fun `test markdown file gets a split editor and toggles`() {
    val md = myFixture.configureByText("a.md", "# x").virtualFile
    val split = FileEditorManager.getInstance(project).openFile(md, false)
        .firstNotNullOfOrNull(ReadingLayout::markdownSplitEditor)
    if (split == null) return   // headless test IDE may not create the preview editor; covered by the smoke checklist
    split.setLayout(Layout.SHOW_EDITOR)
    myFixture.testAction(ToggleReadingViewAction())
    assertEquals(Layout.SHOW_PREVIEW, split.layout)
}
```

- [ ] **Step 2: Run `./test.sh --tests "dev.mdreader.ReadingLayoutTest"`. Expected: compilation failure.**

- [ ] **Step 3: Implement.**
  - `ToggleReadingViewAction`: `getActionUpdateThread() = ActionUpdateThread.EDT`; `update` enables/shows only when `ReadingLayout.markdownSplitEditor(e.getData(PlatformCoreDataKeys.FILE_EDITOR))` is non-null; `actionPerformed` sets `layout = ReadingLayout.next(layout)`.
  - `plugin.xml` `<actions>`: id `MdReader.ToggleReadingView`, text "Toggle Markdown Reading View", description, icon `AllIcons.Actions.Preview`, `<keyboard-shortcut keymap="$default" first-keystroke="alt shift R"/>`, `<add-to-group group-id="EditorPopupMenu" anchor="last"/>`, `<add-to-group group-id="EditorTabPopupMenu" anchor="last"/>`. Before settling on the shortcut, grep the platform's default keymap (`keymaps/$default.xml` and `Windows`-specific ones inside `~/.gradle/caches/**/idea-2026.2.5/lib/*.jar`) for `alt shift R`; if taken, use `ctrl alt shift R` and note it in `README.md`.
  - In `ReadingBarExtension`, `MSG_EDIT` handler: `val p = panel.project; val f = panel.virtualFile; if (p != null && f != null) ReadingLayout.showEditor(p, f)`.

- [ ] **Step 4: Run `./test.sh`. Expected: all PASS.**

- [ ] **Step 5: Commit** (`feat: reading view toggle`).

---

### Task 6: Verify in a real IDE, docs, distribution

**Files:**
- Create: `docs/smoke-checklist.md`, `README.md`
- Modify: whatever Task 6 findings require (CSS/JS mostly)

- [ ] **Step 1: Run `./gradlew verifyPlugin` (with the same `JAVA_HOME` rule as `dist.sh`).** Expected: `Compatible` for 262 and 263, no `INTERNAL_API_USAGES`. An "obsolete API" / "experimental API" note for `MarkdownBrowserPreviewExtension`, `MarkdownHtmlPanel`, `ResourceProvider` is expected and accepted (spec, Constraints).

- [ ] **Step 2: Write `docs/smoke-checklist.md`** with these items, each a checkbox: bar visible in split layout; bar visible in preview-only; each width preset changes the column, custom count works and clamps at 40/200; size −/+ and reset; font choice applies, "Default" restores; settings survive IDE restart; two open previews change together; typing in split mode keeps the bar, no flicker, scroll sync still works; find-in-preview and link clicks still work; a Mermaid and a PlantUML block render and shrink to the column; wide table and long code line scroll inside the column; light and dark theme both readable; shortcut toggles preview-only ↔ editor-only; `Edit` on the bar returns to the editor; context-menu entry present on a Markdown file and absent on a `.txt`; Tools → Markdown → Export to HTML output has no bar and no width cap.

- [ ] **Step 3: Try the checklist in a sandbox IDE from WSL.** Write a sample `scratch/sample.md` (headings, long paragraphs, table, long code line, Mermaid block, PlantUML sequence block). Run `./gradlew runIde` in the background under WSLg (`DISPLAY` is set). Use the `run` skill / screenshots to go through the checklist items that can be observed. If the sandbox IDE cannot start or JCEF shows nothing under WSLg, stop after one diagnosis attempt, record exactly what failed in the task report, and leave the checklist for the owner on Windows — do not claim the items as verified. Stop only the `runIde` process you started.

- [ ] **Step 4: Fix what the pass found** (theme colours on the bar, bar overlap with the first heading, flicker), re-run `./test.sh`, commit each fix.

- [ ] **Step 5: Write `README.md`:** what it does, the controls, the shortcut, requirements (2026.2+, bundled Markdown plugin, JCEF preview), install from disk, build/test commands, known limits (no bar with the experimental Compose preview; relies on an API JetBrains marks obsolete).

- [ ] **Step 6: Build the deliverable.** Run: `./dist.sh /mnt/t/others/idea-md/dist` if `/mnt/t/others` exists, otherwise `./dist.sh`. Expected: one `mdreader-0.1.0.zip`.

- [ ] **Step 7: Commit** (`docs: readme and smoke checklist`). Do not merge to `main`; report the branch as ready and ask.
