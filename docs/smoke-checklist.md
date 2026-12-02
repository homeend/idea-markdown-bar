# Markdown Bar smoke checklist

The bar lives inside the preview page, so its behaviour cannot be covered by
unit tests. Go through this list in a real IDE (2026.2 or 2026.3) after
installing the zip, using `scratch/sample.md`.

## Bar

- [ ] The bar shows at the top of the preview in split layout.
- [ ] The bar shows in preview-only layout.
- [ ] The bar does not cover the first heading; it stays put while scrolling.
- [ ] Light and dark IDE themes: the bar is readable in both.

## Width

- [ ] A4, Narrow, Medium, Wide and Full each change the column; the column is centred.
- [ ] Typing a number switches to Custom and applies it.
- [ ] Custom clamps at 40 and at 200.

## Font

- [ ] `−` and `+` change the text size by one step; the number follows.
- [ ] Clicking the number returns to the preview's default size.
- [ ] Picking a font applies it to body text; code stays monospace.
- [ ] "Default" restores the preview's own font.

## Persistence and sync

- [ ] Choices survive closing and reopening the file.
- [ ] Choices survive an IDE restart.
- [ ] With two Markdown previews open, changing one changes the other.

## Nothing broken

- [ ] Typing in split layout keeps the bar, without flicker.
- [ ] Scroll sync between editor and preview still works.
- [ ] Find in preview and link clicks still work.
- [ ] The Mermaid block and the PlantUML block render and shrink to the column.
- [ ] The wide table and the long code line scroll inside the column.

## Toggle

- [ ] `Ctrl+Alt+Shift+R` in the editor switches to preview-only.
- [ ] The same shortcut in preview-only switches to editor-only.
- [ ] `Edit` on the bar switches to editor-only.
- [ ] "Toggle Markdown Reading View" is in the editor right-click menu of a Markdown file.
- [ ] It is absent (or disabled) for a `.txt` file.

## Export

- [ ] Tools → Markdown → Export to HTML: the result has no bar and no width cap.
