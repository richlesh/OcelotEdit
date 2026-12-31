# OcelotEdit: implementation plan

A developer file viewer and editor. Highlighted source, JSON, YAML, XML, INI and Java Properties files; text and hex editing; previews of images, SVG, PDF and PostScript. LayoutLynx is the template for the window, about, splash, license, settings and status bar. There is no AI assistant.

## Decisions

1. **Stack.** Java 21, Swing, FlatLaf and RSyntaxTextArea 3.5.3, as in LayoutLynx. A Rust and Slint version would need a code editor written from scratch, because Slint has none.
2. **No JavaFX, GraalVM or `aichat`.** LayoutLynx uses JavaFX only for its HTML preview and GraalVM only for js-beautify. Every preview here is drawn with Swing.
3. **Hex editing** supports insert and delete as well as overwrite, through a piece-table model (the original file plus an edit list), so large files never load into memory.
4. **PostScript** is previewed through Ghostscript when it is installed. It is not bundled (AGPL). It runs with `-dSAFER` and a timeout, because PostScript is a program.
5. **File associations** are registered as an alternate handler only, so the app does not take over default apps.

## Layout

Toolbar on top, status bar at the bottom, and three panes:

- **Left:** list of open files (a bullet marks unsaved files, icons by type, context menu: close, close others, reveal, copy path).
- **Center:** no tab strip. A `CardLayout` swaps between the text editor and the hex editor.
- **Right:** preview panel that opens and closes. It opens by itself for image, SVG, PDF and PostScript files.
- **Toolbar:** word wrap, show invisibles, Text/Hex toggle, preview toggle, reload, theme.
- **Windows:** several windows, as in LayoutLynx. A file open in one window is brought to the front rather than opened twice.

## Reuse from LayoutLynx

| Copy as is | Adapt | Drop |
|---|---|---|
| `Main` (minus JavaFX), `Theme`, `Preferences`, About, Splash and License dialogs, `generate_license_key.py`, `FileText`, `CustomTokenPainterFactory`, `CustomWhitespaceTokenPainter`, `MinimapPanel`, Find and Replace, macOS handlers, Window menu, `package.yml`, entitlements | `EditorStatusBar` (hex mode, all syntaxes), `EditorWindow` (file list instead of the tree, no tabs), `PreferencesDialog` | AI chat, HTML and CSS menus, `PreviewPanel` (WebView), `SyntaxChecker`, color swatch gutter, js-beautify |

## Components

- **File kind detector.** Extension plus a sniff of the first 8 KB (BOM, NUL bytes, invalid UTF-8 ratio): text, binary, raster image, SVG, PDF or PostScript. SVG and PostScript open as text with a preview. Binary, raster and PDF files open in hex only, and the Text/Hex toggle is disabled.
- **Text editor.** Syntax from a table of extension, shebang and filename to an RSyntaxTextArea style, with the status-bar Syntax button as an override. RSyntaxTextArea 3.5.3 has JSON, YAML, XML, INI, Properties, Java, Kotlin, C, C++, C#, Rust, Go, Python, Ruby, Perl, PHP, Lua, SQL, shell, batch, Makefile, Dockerfile, Proto, Markdown, CSS, HTML, JS, TS and more. It has no Swift or TOML. Text files over a size cap (about 64 MB, to be decided) open as hex.
- **Hex editor.**
  - Model: a `ByteSource` interface, a file-backed implementation and a piece-table editing layer with undo and redo.
  - View: a custom component with a virtual scroll. Offset column, 16 hex bytes per row, and a decoded text column that follows the status-bar encoding (ASCII, Latin-1, UTF-8, UTF-16, CP1252 and so on). Non-printable bytes show as `·`, UTF-8 continuation bytes are dimmed.
  - Editing: click a nibble to type hex, or click the text column to type characters. Insert toggles insert and overwrite. Selection, copy as hex or text, paste, Go to Offset, hex and text Find, changed bytes highlighted.
  - Save: write a temp file in the same folder, then move it into place, keeping permissions.
- **Text and hex switching.** Text to hex encodes with the current charset and line endings. Hex to text decodes and warns if bytes are invalid in that encoding. The undo stack resets at a switch.
- **Preview panel.**
  - Raster: ImageIO plus TwelveMonkeys plugins (WebP, TIFF, PSD, ICO, ICNS, TGA, PNM). No HEIC or AVIF. A pixel-count cap avoids running out of memory. Zoom, fit, checkerboard background.
  - SVG: JSVG, drawn at any zoom, updated live (debounced) while the text is edited.
  - PDF: Apache PDFBox. Page navigation, zoom, password prompt.
  - PostScript and EPS: Ghostscript if found.
  - Decoding runs in a background worker that can be cancelled.
- **Status bar.** Text mode keeps the LayoutLynx items: position, syntax, encoding, line ending, counts, saved time, document icon. Hex mode shows offset and selection length, file size and Insert/Overwrite. Line ending and syntax show "Hex".
- **Settings.** Theme, fonts, tab settings, hex options (upper or lower case, default text-column encoding).
- **Menus.** File (including Open Recent), Edit (including Go to Line and Go to Offset), View (Text/Hex, preview, wrap, invisibles), Window, Help.

## Phases

1. **Scaffold** (done). Repo, build, copied chrome (splash, about, license, theme, preferences), icons, CI skeleton, a window that launches with the three panes and an open-file list.
2. **Text editing** (done). File-kind detection, text editor, syntax highlighting, status bar, save and reload, find and replace, print.
3. **Hex editor** (done). Model, view, editing, find, go to, mode switching, big-file handling.
4. **Preview** (done). Raster and SVG, PDF, PostScript and EPS through Ghostscript.
5. **Extras** (done, except printing a hex view, which is left out). Byte inspector, JSON and XML checking and formatting.
6. **Release.** Packaging for all platforms, license key and FastSpring, website page, installer catalog entry, Developer Toolkit bundle card.

## Verification

- Unit tests: file-type detection, piece-table model fuzzed against a plain byte-array model, hex and text formatting, encoding round trips between text and hex.
- Headless Swing tests: menu structure.
- Preview tests with generated fixtures (small PNG, SVG, a PDF made with PDFBox); the PostScript test is skipped without Ghostscript.
- On macOS: screenshots and accessibility-driven checks.
- Windows and Linux can only be checked through CI builds.
