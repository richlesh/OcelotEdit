![app_icon_256](app/src/main/resources/app_icon_256.png)

# OcelotEdit 1.3.0

A developer file viewer and editor for macOS, Windows and Linux. It shows source code, JSON, YAML, XML, INI and Java Properties files with syntax highlighting, switches between a text editor and a hex editor, and previews images, SVG, PDF and PostScript beside the editor. Binary files open in the hex editor. There is no AI assistant. The network is used only when you ask: to check for updates, to read and download plugins from the Get Plugins list, and to install language servers.

## Features

- **Window:** a list of open files on the left, the editor in the middle with a status bar under it, and a preview pane on the right that can be hidden. It opens by itself for pictures, SVG, PDF and PostScript, and stays closed for a file you closed it on.
- **Opening files:** File > Open (several at once), Open Recent, drag and drop onto the editor, the file list or the program's icon, files passed on the command line or by the OS. OcelotEdit registers for `.txt` files and appears in the Open With list for many other text and image types, without becoming the default for any of them. macOS and Windows decide the default program, so choose OcelotEdit once (Open With, Always Open With) if you want it for `.txt`. A file is never listed twice, even across windows or through a symbolic link.
- **Text editing:** syntax highlighting for about 55 languages and formats, including JSON, YAML, XML, INI and Java Properties, chosen from the file name or first line and changeable from the status bar. Undo and redo, find and replace, go to line, tab and space conversion, word wrap, invisible characters, a minimap, printing.
- **Folding:** triangles in the gutter collapse and open blocks of lines, with a `{ ... }` marker on the collapsed line. Blocks are found for braces and brackets (C family, Java, JavaScript, JSON and others, ignoring strings and comments), HTML and XML tags, Python and YAML indentation, and Markdown headings. The Fold menu has Collapse, Expand, Collapse All, Expand All and Collapse to Level. Each open file keeps its own state, and Find and Go to Line open hidden lines.
- **Encodings and line endings:** UTF-8 (with or without a byte order mark), UTF-16 and UTF-32 in either byte order, and legacy encodings. A file is written back in the encoding, byte order mark and line ending it was read in. File > Reopen with Encoding fixes a file that was detected wrongly.
- **Hex editing:** files that are not text (binary files, images, PDFs) and text files larger than 64 MB open in the hex editor. Any text file can be switched with **View > Show as Hex** and back with **Show as Text**.
  - **Layout:** an offset column, sixteen bytes per row in hex, and the same bytes as text on the right. The text column reads them as ASCII, a one-byte character set, UTF-8 or UTF-16, chosen from the status bar.
  - **Editing:** type hex digits in the hex column or characters in the text column, in overwrite or insert mode. Tab switches columns, the Insert key (or the status bar) switches modes. Delete, cut, copy and paste work on bytes, and every edit can be undone. Bytes you changed are drawn in a different color.
  - **Navigation:** Find for hex bytes or text, with wrap-around and a Stop button. Go to Offset takes decimal, hex (`0x400`) or a relative value (`+16`).
  - **Large files:** a file is read as needed and never loaded, so a file of several gigabytes opens at once. Edits are kept as a list of changes, so inserting or deleting in the middle costs nothing. Saving writes a temporary file next to the original and moves it into place, keeping permissions and symbolic links; it copies the whole file, so saving a very large file takes as long as copying it. Saving clears the hex editor's undo history.
  - **Limits:** Replace and Print are for text. Showing a file as text asks first if its bytes would change (for example invalid UTF-8 or mixed line endings), and the undo history of either editor is dropped when you switch.
- **Saving:** Save, Save As, Revert to Saved, a prompt when a file changes on disk, and a Save/Don't Save/Cancel prompt when closing files with unsaved changes. New documents start untitled.
- **Settings and chrome:** light and dark themes, editor font and tab settings, whether hex digits are capitals, About, splash and license dialogs, Check for Updates, and the Window and Help menus shared with the other Glowing Cat apps.

- **Preview:** zoom (Fit, 100%, buttons, Ctrl or Cmd + wheel), drag to pan, a line with the size and format, a checkerboard behind transparent pictures. Loading runs in the background, and a result that arrives after you moved on is dropped.
  - **Pictures:** PNG, JPEG, GIF, BMP, TIFF, WebP, PSD, TGA, PNM, ICO and ICNS (the largest picture in the icon). Pictures over 25 megapixels are read at reduced size and over 2 gigapixels are refused.
  - **HEIC, HEIF, AVIF and JPEG 2000** (`.heic`, `.heif`, `.avif`, `.jp2`, `.j2k`, `.jpf`, `.jpx`, `.j2c`): converted to PNG by a program you install, since Java cannot read them. Nothing is bundled. OcelotEdit uses `sips` (built into macOS), ImageMagick (`magick` or `convert`), `heif-convert` (libheif) or `opj_decompress` (OpenJPEG), found on the PATH and in the usual folders (Homebrew, MacPorts, Program Files), or you can give a program's path under Settings > Image converter. The file is converted in a private temporary folder that is deleted afterwards, with a 30 second limit and no shell. The rotation stored in a HEIC file is applied. Without a converter the pane says how to install one (`brew install libheif` or `apt install libheif-examples` for HEIC; `brew install openjpeg` or `apt install libopenjp2-tools` for JPEG 2000). On Windows the Microsoft Store's HEIF Image Extensions are not used.
  - **SVG:** drawn sharp at any zoom and updated about 0.4 s after you stop typing. While the markup is invalid the last good drawing stays under a warning. Only pictures embedded in the file are shown; links to other files or the network are not followed, and files with entity declarations are refused.
  - **PDF:** page by page with previous and next, zoom, and a password prompt. JBIG2 and JPEG 2000 images inside a PDF are not drawn.
  - **PostScript and EPS:** drawn with Ghostscript, which is not bundled (AGPL). OcelotEdit finds it on the PATH and in the usual folders (Homebrew, MacPorts, Program Files), or you can give its path in Settings. It runs with `-dSAFER` (no writing or deleting files) and a 30 second limit. Without Ghostscript the pane says how to install it.
  - **Edits:** hex edits and text edits are previewed before saving. Files over 100 MB are not previewed, and the pane says so.

- **Check and format (Edit menu):** Check JSON or XML reports the first error with its line and column and moves the caret there. Format JSON or XML re-indents with your tab setting as one undoable change.
  - **JSON:** numbers keep their spelling (`1.50`, `1E5`, very large integers), key order and repeated keys are kept. JSON with Comments can be checked but not formatted, because formatting would drop the comments.
  - **XML:** well-formedness is checked without reading external files or the network. Formatting is refused when the document has a DOCTYPE (its entities would change) or text beside elements (its spaces would change).
  - YAML, INI and Properties have highlighting only; there is no checker for them.
- **Plugins:** commands written in JavaScript, in the **Plugins** menu. A command gets the selected text (or the whole document) and returns the text to put in its place, as one undoable change. A plugin can ask for input in a dialog described by a JSON file, and runs in a sandbox with no access to files or the network (it sees a file or folder only when you pick it in one of its dialogs) and a time limit (10 seconds, changeable in Settings). A command can also insert text at the caret instead of replacing the document. A plugin is a ZIP file (or, for development, a folder of loose files) in `~/.config/glowingcat/ocelotedit/plugins`. **Plugins > Manage Plugins...** lists, installs and uninstalls them, and **Get Plugins...** downloads published plugins, checking each against the size and SHA-256 in `plugins-index.json`. It starts from the **Plugins repo URL** in Settings (default `https://github.com/richlesh/OcelotEdit/releases/latest`), follows the redirect GitHub gives to the newest release, and looks for the files in that release. The release workflow builds those files with `plugins/build.py`. The `plugins` folder of this repository has four examples (Sort Lines, Text Case, Line Wrap, Insert), and the user guide has a Plugin Developer Guide.
- **Language servers:** completion, diagnostics (squiggles and a count in the status bar), hover, signature help, go to definition, find references, rename, code actions, formatting, organize imports, and optional format and organize imports on save, for any language with a language server. The server is chosen from the document's syntax (so changing the syntax in the status bar changes the server) or its extension. **Language Server > Language Servers...** (also a button in Settings) installs, updates, removes, enables and configures servers from a catalog: HTML, CSS, JSON, JavaScript/TypeScript, Python, Rust, C/C++, Go, Lua, Java, shell, YAML and Swift. Servers are installed with npm, pip, `go install` or a GitHub release download into `~/.config/glowingcat/lsp_servers` (`%APPDATA%\glowingcat\lsp_servers` on Windows), shared with the other Glowing Cat apps. This uses the Glowing Cat LSP library (`com.glowingcat:LSP:1.0.0`), which must be installed in the local Maven repository (`mvn install` in the LSP project) before building.
- **Byte Inspector (View menu, hex editor only):** a small window that shows the bytes at the caret as 8, 16, 32 and 64-bit integers (signed and unsigned), floats and binary, in little-endian and big-endian order. It follows the caret.

## License

OcelotEdit is free software under the GNU General Public License v3.0 (see [LICENSE](LICENSE)). A license key is optional. It supports development and removes the splash screen. Buy one at [glowingcatsoftware.onfastspring.com/ocelotedit](https://glowingcatsoftware.onfastspring.com/ocelotedit), then enter it with **Help > License Key...**. The [User Guide](UserGuide.textbundle/text.md) has the details.

## Build and run

Requires Java 21 and Maven.

```sh
mvn test
cd app && mvn exec:java        # run from source
mvn clean package              # app/target/OcelotEdit-<version>.jar
```

`app/src/main/java/com/glowingcat/ocelotedit/License.java` holds the license salt and is not in the repository. Create it with this content before building:

```java
package com.glowingcat.ocelotedit;

class License {
    static final String LICENSE_SALT = "your-salt";
}
```

The release workflow writes it from the `LICENSE_SALT` repository secret. `generate_license_key.py` (also kept out of the repository) makes keys from the same salt.

## Releases

[PLAN.md](PLAN.md) records the design and the order the work was done in.

Run the **Build Native Packages** workflow with a version such as `1.3.0` (no `v` prefix). It builds a signed DMG, MSI and Windows installer, and DEB and RPM packages for x64 and Arm64.
