<div style="float: left;margin-right:10pt;">

![](assets/app_icon_256.png){width=256}

</div>

# OcelotEdit User Guide

**Version 1.3.0**

OcelotEdit is a file viewer and editor for developers, for macOS, Windows, and Linux. It opens source code, JSON, YAML, XML, INI, and Java Properties files with syntax highlighting, and switches any file between a text editor and a hex editor. Files that are not text open in the hex editor. Pictures, SVG drawings, PDF files, and PostScript files are drawn in a preview pane next to the editor, so you can look at a file and change its bytes in one window.

---

<div style="clear: left;">

## Table of Contents

- [Getting Started](#getting-started)
- [The Window](#the-window)
- [Opening Files](#opening-files)
- [Text Editing](#text-editing)
- [Folding](#folding)
- [Encodings and Line Endings](#encodings-and-line-endings)
- [Checking and Formatting JSON and XML](#checking-and-formatting-json-and-xml)
- [Hex Editing](#hex-editing)
- [The Byte Inspector](#the-byte-inspector)
- [Preview](#preview)
- [Plugins](#plugins)
- [Language Servers](#language-servers)
- [Saving and Reloading](#saving-and-reloading)
- [Settings](#settings)
- [Menus](#menus)
- [File Locations](#file-locations)
- [Platform Support](#platform-support)
- [Troubleshooting](#troubleshooting)
- [Plugin Developer Guide](#plugin-developer-guide)
- [License Key](#license-key)
- [License](#license)

---

## Getting Started

Launch OcelotEdit and choose **File > Open...**, or drag files onto the window. You can also drag files onto the program's icon, or right-click a file and choose OcelotEdit from the **Open With** list.

Each file you open is added to the list on the left. Click a name to switch to it. A bullet in front of a name means the file has unsaved changes.

OcelotEdit does not need administrator rights.

---

## The Window

The window has three panes:

- **File list** (left). Every open file, in the order you opened it. Right-click a file for **Save**, **Close**, **Close Others**, **Reveal in File Manager**, and **Copy Path**.
- **Editor** (middle). The text editor or the hex editor, with a status bar under it. The path of the file is shown above it.
- **Preview** (right). A picture, drawing, or page, when the file is one that can be shown. It can be hidden.

Drag the dividers to change the width of the file list and the preview. The sizes are remembered.

The toolbar, from left to right, holds toggles for:

| Button | What it does |
|--------|--------------|
| Word wrap | Wraps long lines in the text editor (**View > Word Wrap**) |
| Paragraph mark | Shows spaces, tabs, and line ends (**View > Show Invisible Characters**) |
| **0x** | Switches the file between text and hex (**View > Show as Hex** / **Show as Text**). It is dimmed for files that cannot be shown as text |
| Eye | Shows or hides the preview (**View > Show/Hide Preview**, `Cmd/Ctrl+Shift+P`) |
| Reload | Reads the file again from disk (**File > Revert to Saved**) |
| Moon | Switches between the light and dark themes |

### The Status Bar

In the text editor the status bar shows the line and column of the caret, the **syntax** (click to change it), the **encoding** and **line ending** (click to change them), the number of characters, words, and lines, and when the file was last saved.

In the hex editor it shows the offset of the caret, the **character set** of the text column (click to change it), **Insert** or **Overwrite** (click to switch), the size of the file or of the selection, and when the file was last saved.

---

## Opening Files

There are several ways to open a file:

- **File > Open...** (`Cmd/Ctrl+O`) opens one or more files.
- **File > Open Recent** lists the files you opened lately. **Clear Menu** empties it.
- **Drag and drop.** Drop files on the editor, on the file list, or on the program's icon (the Dock icon on macOS, the program file or a shortcut on Windows, the launcher on Linux). Any text file or picture can be dropped. Other files are opened too, in the hex editor.
- **Open With** in Finder, File Explorer, or your Linux file manager. OcelotEdit is registered for `.txt` files and listed for many other text and image types. It does not take over any type: your own default program stays in charge. To make OcelotEdit the default for `.txt`, use **Open With > Always Open With** (macOS: **Get Info > Open with > Change All**) once.
- **The command line.** `OcelotEdit file1 file2 ...`.

A file is never listed twice, even when you open it through a symbolic link or from another window. If it is already open, OcelotEdit switches to it. **File > New** starts an empty, unsaved document, and **File > New Window** opens another window.

### What Opens Where

OcelotEdit looks at the name of the file and the first 8 KB of its content:

| Kind | Opens in | Preview |
|------|----------|---------|
| Text (source code, JSON, YAML, XML, INI, Properties, plain text...) | Text editor | None |
| SVG | Text editor | Yes |
| PostScript and EPS | Text editor | Yes (needs Ghostscript) |
| Bitmap pictures | Hex editor | Yes (HEIC, AVIF, and JPEG 2000 need a converter) |
| PDF | Hex editor | Yes |
| Anything else (programs, archives, data files...) | Hex editor | None |
| Text larger than 64 MB | Hex editor | None |

---

## Text Editing

The text editor highlights about 55 languages and formats, including JSON, YAML, XML, INI, and Java Properties. It chooses the highlighting from the file name, or from the first line (for example `#!/bin/sh`), and you can change it from the **syntax** item in the status bar.

It has the usual commands: undo and redo, cut, copy, paste, select all, and a minimap at the right edge. Besides those:

- **Search > Find...** (`Cmd/Ctrl+F`) and **Replace...** (`Cmd/Ctrl+R`) find text, with options for matching case, wrapping around, searching backwards, searching only the selection, and using regular expressions.
- **Search > Go to Line...** (`Cmd/Ctrl+L`) jumps to a line.
- **Edit > Convert Tabs to Spaces** and **Convert Spaces to Tabs** change the indentation of the whole document, using the tab size from [Settings](#settings).
- **View > Word Wrap** and **Show Invisible Characters** are also on the toolbar.
- **File > Page Setup...** and **Print...** print the document with its highlighting.

---

## Folding

Folding hides a block of lines so you can see the structure of a file. A small triangle appears in the gutter, next to the line numbers, on every line that starts a block. Click it to collapse the block (the triangle points right) or open it again (it points down). A collapsed block shows `...` after its first line, followed by the closing line when it is short, as in `{ ... }` or `<div> ... </div>`. Click that marker to open the block.

Blocks are found for:

- **C family, Java, JavaScript, TypeScript, Go, Rust, CSS, PHP, Perl, JSON:** text between matching `{ }` and `[ ]`, and multi-line `/* */` comments. Braces inside strings and comments are ignored. A line such as `} else {` stays visible.
- **HTML and XML:** an element from its start tag to its end tag, plus multi-line comments, CDATA sections and processing instructions. Void tags (`br`, `img` and so on), self-closing tags and the contents of `script` and `style` are handled.
- **Python and YAML:** a line and the more deeply indented lines after it.
- **Markdown:** a heading with everything up to the next heading of the same or a higher level, and fenced code blocks.

Other languages use the folds of the highlighter where it has them.

The **Fold** menu has:

| Item | Shortcut | What it does |
|------|----------|--------------|
| Collapse | `Cmd/Ctrl+Alt+[` | Collapses the block that starts on the caret line, or the block around the caret |
| Expand | `Cmd/Ctrl+Alt+]` | Opens the collapsed block on the caret line |
| Collapse All | `Cmd/Ctrl+Shift+-` | Collapses every block |
| Expand All | `Cmd/Ctrl+Shift+=` | Opens every block |
| Collapse to Level | | Level 1 collapses everything. Level 2 leaves the outermost blocks open and collapses the blocks inside them, and so on |

Each open file remembers which blocks are collapsed until you close it. Blocks are recomputed a moment after you stop typing, and blocks that are still there keep their state. Find, Replace, Go to Line and Check JSON or XML open any collapsed block that hides the line they move to. Fold items are disabled in the hex editor and for text without blocks.

---

## Encodings and Line Endings

OcelotEdit reads and writes UTF-8 (with or without a byte order mark), UTF-16 and UTF-32 in either byte order, and the older single-byte and multi-byte encodings. It works out the encoding when it opens the file, and writes the file back in the **same encoding, byte order mark, and line ending** it was read in. Choose a different encoding or line ending (CR, LF, or CRLF) from the status bar to convert.

If the file was detected wrongly (accented letters look wrong, for example), use **File > Reopen with Encoding** to read it again in the encoding you choose.

If some characters cannot be stored in the chosen encoding, OcelotEdit warns you when you save. They would be saved as `?`. Choose an encoding such as UTF-8 to keep them.

---

## Checking and Formatting JSON and XML

Two commands in the **Edit** menu work on a document whose syntax is JSON or XML (they are dimmed otherwise):

- **Check JSON or XML** tells you whether the document is well formed. If it is not, the message gives the line and column of the first error, and the caret moves there.
- **Format JSON or XML** (`Cmd/Ctrl+Shift+Alt+F`) lays the document out again with one indent per level, using the tab setting from [Settings](#settings). It is one change, so a single **Undo** brings the old text back.

Formatting keeps your data exactly:

- JSON numbers keep their spelling (`1.50`, `1E5`, and very large integers), and keys keep their order, repeated keys included.
- JSON with Comments can be checked but not formatted, because formatting would remove the comments. OcelotEdit says so.
- XML is checked without reading any other file or using the network. XML with a **DOCTYPE** is not formatted, because its entities would change, and neither is XML with text beside elements (such as `<p>Hello <b>big</b> world</p>`), because its spaces would change.

YAML, INI, and Properties files are highlighted but have no checker.

---

## Hex Editing

The hex editor shows a file as bytes: the **offset** on the left, **16 bytes per row** in hex in the middle, and the same bytes as text on the right. Bytes you changed are drawn in a different color.

Open any text file in the hex editor with **View > Show as Hex** (`Cmd/Ctrl+Shift+H`), and go back with **Show as Text**.

### Editing

- Click a byte and type **hex digits** to change it, or click the text column and type **characters**.
- **Tab** switches between the hex and text columns. **Insert** (or the status bar) switches between **Overwrite**, where typing replaces bytes, and **Insert**, where typing adds bytes.
- **Delete** and **Backspace** remove bytes. Cut, copy, and paste work on bytes: copy puts the bytes on the clipboard as hex or as text, depending on the column.
- Every change can be undone and redone.

The text column shows the bytes as ASCII, as a one-byte character set, as UTF-8, or as UTF-16. Choose one from the status bar.

### Finding and Going To

- **Search > Find...** looks for **hex bytes** (for example `DE AD BE EF`) or for **text** in the character set of the text column. It wraps around, and a **Stop** button ends a long search.
- **Search > Go to Offset...** takes a decimal offset, a hex offset (`0x400`), or a position relative to the caret (`+16`, `-0x20`).

### Large Files

A file is read as needed and never loaded as a whole, so a file of several gigabytes opens at once. Your edits are kept as a list of changes, so inserting or deleting in the middle of a huge file costs nothing. **Saving** writes a new file next to the original and then moves it into place, keeping the permissions and symbolic links. It copies the whole file, so saving a very large file takes as long as copying it. Saving clears the undo history of the hex editor.

### Insert Commands

Most commands change the text they are given. An **insert** command adds text instead: a date, a file's contents, a unique identifier. Set `"mode": "insert"` on the plugin, on a submenu, or on a single command (see [The Menu](#the-menu)). Then:

- `text` is the selected text, or an empty string if nothing is selected. The command never gets the whole document.
- What the function returns goes **at the caret**, or **in place of the selection**. The rest of the document is not touched, and the caret ends up after what was inserted.
- It is one change, so one **Undo** takes it back.

The Insert plugin is built this way. Its `plugin.json` has `"mode": "insert"` once, at the top, and every command inherits it.

### Line and Selection Commands

Two more modes decide which text a command gets and what its result replaces:

- `"mode": "lines"`: the command works on **whole lines**. `text` is every line the selection touches, or the line the caret is on if nothing is selected, with its line break. If the selection ends just after a line break, the next line is not included. The result replaces those lines, and they stay selected. Comments' **Un/Comment lines** works this way.
- `"mode": "selection"`: the command gets **exactly the selection**. If nothing is selected, it gets the line the caret is on, without its line break. The result replaces just that text. Comments' **Un/Comment block** works this way.

Both are set in the same places as `insert`. The default, `replace`, uses the selection or, with no selection, the whole document.

### Limits

Replace and Print are for text. When you switch from hex to text, OcelotEdit asks first if the text editor could not write the same bytes back (for example because some are not valid in the encoding, or because the line endings are mixed). The undo history of either editor is dropped when you switch.

---

## The Byte Inspector

**View > Byte Inspector** (`Cmd/Ctrl+Shift+I`, hex editor only) opens a small window that shows the bytes at the caret as numbers:

- 8-bit values, signed and unsigned, and the byte in binary
- 16, 32, and 64-bit integers, signed and unsigned
- 32-bit and 64-bit floating-point numbers

Each value is shown in both **little-endian** and **big-endian** order. A value is blank when there are not enough bytes after the caret. The window follows the caret, so you can leave it open while you move through the file.

---

## Preview

The preview pane opens by itself when you select a file it can show, and shows **No preview for this kind of file** for other files. If you close it for a file, it stays closed for that file; it opens again for a different picture. Show or hide it with the eye button.

The bar above the preview has **Fit** (shrinks a large picture to fit), **100%** (actual size), **−** and **+** for zoom, and for PDF and PostScript **◀** and **▶** with the page number. You can also zoom with the mouse wheel while holding `Cmd` (macOS) or `Ctrl`, and drag the picture to move it. The line under the preview gives the size and format of the file.

The preview follows your edits. A text edit of an SVG shows after you pause for about half a second. A change in the hex editor shows the same way, before you save. If an edit leaves the file unreadable, the last good picture stays, with a yellow warning above it.

### Pictures

PNG, JPEG, GIF, BMP, TIFF, WebP, PSD, TGA, PNM, ICO, and ICNS (the largest picture inside the icon). Transparent areas show a checkerboard. Very large pictures (over 25 megapixels) are read at reduced size, and a picture over 2 gigapixels is refused.

### HEIC, AVIF, and JPEG 2000

OcelotEdit shows HEIC and HEIF (`.heic`, `.heif`), AVIF (`.avif`), and JPEG 2000 (`.jp2`, `.j2k`, `.jpf`, `.jpx`, `.j2c`) files by running a converter that you install yourself. It looks for one on the path and in the usual places (Homebrew, MacPorts, and Program Files), and tries them in this order: `sips` (built into macOS), ImageMagick (`magick`, then `convert`), `heif-convert`, and `opj_decompress`. If the converter is somewhere else, enter its location under **Image converter** in [Settings](#settings); the name of the program decides how OcelotEdit calls it.

The file is converted to a PNG in a private temporary folder, which is deleted right after. The converter has no shell, and is stopped after 30 seconds. A HEIC picture that is stored sideways (a photo taken with the phone turned) is shown upright. On Windows, the "HEIF Image Extensions" from the Microsoft Store are not used.

To install a converter: HEIC and AVIF need `brew install libheif` (macOS) or `sudo apt install libheif-examples` (Debian and Ubuntu); JPEG 2000 needs `brew install openjpeg` or `sudo apt install libopenjp2-tools`. ImageMagick (`brew install imagemagick`, or imagemagick.org on Windows) can do either if it was built with the matching support. On a Mac, `sips` already handles all of them.

### SVG

SVG is drawn sharp at any zoom. Only pictures that are inside the file are shown. Links to other files or to the internet are not followed, and a file with entity declarations is refused, so previewing an SVG never reads anything else.

### PDF

PDF files show page by page. If a PDF is protected, OcelotEdit asks for its password (and asks again if it was wrong). Images in the JBIG2 and JPEG 2000 formats inside a PDF are not drawn.

### PostScript and EPS

PostScript is a program, and OcelotEdit draws it with **Ghostscript**, which you install yourself. OcelotEdit looks for it on the path and in the usual places (Homebrew, MacPorts, and Program Files). If it is somewhere else, enter its location in [Settings](#settings). Without it, the pane says how to install it.

Ghostscript is run in its safe mode, so the file cannot write or delete files, and it is stopped after 30 seconds. EPS files are cropped to their bounding box.

### Size Limit

Files larger than 100 MB are not previewed, and the pane says so.

---

## Plugins

Plugins add commands to the **Plugins** menu. A plugin is a small JavaScript program that gets the text you are working on and gives back the text to put in its place: sort lines, change case, wrap lines, clean up a format, and so on. Four example plugins are published with OcelotEdit (see [Example Plugins](#example-plugins)), and you can write your own (see the [Plugin Developer Guide](#plugin-developer-guide)).

### Running a Plugin Command

The **Plugins** menu sits between **Search** and **View**. **Manage Plugins...** is at the top, and the commands of each installed plugin follow it. A plugin with several commands has a submenu.

- A command works on the **selected text**. If nothing is selected, it works on the **whole document**. An **insert** command, such as the ones in the **Insert** plugin, is different: it puts its result at the **caret**, or in place of the selection, and leaves the rest of the document alone.
- If the command needs more information, a dialog asks for it first. **Cancel** leaves your text alone.
- The result replaces the text as **one change**, so a single **Undo** takes it back. If the plugin returns the text unchanged, nothing happens and the file is not marked as changed.
- Commands work in the text editor. They are dimmed in the hex editor and when no file is open.
- A command that takes more than half a second shows a small **Running** window with a **Cancel** button. A command that runs longer than the **Plugin time limit** in [Settings](#settings) (10 seconds unless you change it) is stopped, and your text is not changed.
- If a plugin fails, a message says what went wrong and, for an error in the script, the file and line. Your text is not changed.

### Manage Plugins

**Plugins > Manage Plugins...** opens a window with the list of installed plugins and the details of the one you select: its name, version, author, description, and where it is stored.

| Button | What it does |
|--------|--------------|
| **Get Plugins...** | Opens a list of the plugins that can be downloaded (see [Getting Plugins](#getting-plugins)). |
| **Install...** | Choose a plugin **ZIP file**. OcelotEdit checks it and copies it into the plugins folder. If a plugin with the same id is installed, it asks whether to replace it. |
| **Uninstall** | Deletes the selected plugin's ZIP file, after asking. It is dimmed for a plugin that is a **folder** (see below). |
| **Reveal in File Manager** | Shows the selected plugin in Finder, File Explorer, or your Linux file manager. |
| **Open Plugins Folder** | Opens the plugins folder. |

A plugin that cannot be loaded stays in the list, in gray, and its details say why (for example, a mistake in its `plugin.json`).

### Getting Plugins

**Manage Plugins > Get Plugins...** shows the plugins that have been published for OcelotEdit. It reads the list from GitHub when it opens, so you need an internet connection. For each plugin it shows the name, version, author, and a description, and says whether you already have it:

| Status | Meaning |
|--------|---------|
| (blank) | Not installed |
| **Installed** | You have this version |
| **Update from 1.0.0** | You have an older version. Installing replaces it with the newer one. |
| **Installed (2.0.0)** | You have a version newer than the one in the list. It is left alone. |

Select one or more plugins (hold `Cmd` or `Ctrl`, or `Shift`, to select several) and press **Install Selected**. OcelotEdit downloads each plugin and checks it before installing: the size and checksum must match the list, and the ZIP must be the plugin that the list says it is. If one plugin fails, the others are still installed, and the message says which one failed and why. **Refresh** reads the list again.

Where the plugins come from is set by the **Plugins repo URL** in [Settings](#settings). The default is `https://github.com/richlesh/OcelotEdit/releases/latest`, the address of the newest release of OcelotEdit on GitHub. When you press **Get Plugins...**, OcelotEdit asks that address where it leads. GitHub answers by redirecting to the page of the newest release (`.../releases/tag/1.3.0`), and OcelotEdit takes the files of that release (`.../releases/download/1.3.0/`). It looks in a `plugins` folder there first and then in the folder itself; on GitHub the files are side by side, so the second is the one found. An address that does not redirect is used as the folder directly. The address is read from the settings each time you press the button, so a change in Settings applies at once. It must start with `https://`.

The window says "Cannot find the list of plugins online yet" if the release has no plugin list. Nothing is downloaded unless you press **Install Selected**.

### Where Plugins Live

Plugins are stored in the plugins folder (see [File Locations](#file-locations)). A plugin there is either:

- a **ZIP file**, which is what **Install...** makes (the file is named after the plugin's id, such as `com.glowingcat.sort-lines.zip`), or
- a **folder** of loose files, for developing a plugin. Put it directly in the plugins folder. OcelotEdit does not delete folders. Remove one yourself, with **Reveal in File Manager**.

The Plugins menu reads the folder each time it opens, so a plugin you add or change by hand shows up at once.

### Example Plugins

The easiest way to get them is **Manage Plugins > Get Plugins...**. They are also in the `plugins` folder of the [OcelotEdit repository](https://github.com/richlesh/OcelotEdit/tree/main/plugins). To use one from there, copy its folder into your plugins folder, or build ZIP files with `plugins/build.py` and install them.

| Plugin | Commands |
|--------|----------|
| **Sort Lines** | **Sort Lines...** asks for **Ascending** or **Descending** order, **Numeric** order (by the number at the start of each line), whether to **ignore leading whitespace**, and whether the sort is **case sensitive**. Lines that compare equal keep their order. Text is compared by character code, so the result is the same on every computer. |
| **Text Case** | **Capitalize lines** (the first letter of each line), **Capitalize sentences** (the first letter after a period, question mark or exclamation mark, and at the start of each line), **Title Case** (a capital letter at the start of each word, after a space, hyphen, dash, opening bracket or double quote), **Lowercase**, and **Uppercase**. |
| **Insert** | Puts something at the caret, or in place of the selection: **File Contents...** (a text file you pick), **File/Folder Path...** (full path, name only, or the containing folder), **Folder Listing...** (names, names with sizes, or full paths), **Lorem Ipsum...** (paragraphs, sentences or words), **Current Date** and **Current Time** (short and long), **Timestamp** (short, and full in ISO 8601 with the time zone), **Unique Identifier** (a random UUID), and **Emoji from shortcode...** (such as `tada` or `:heart:`; a part of a name works when it fits only one emoji). |
| **Comments** | **Un/Comment lines** puts the comment mark of the file's language (`//`, `#`, `--`, `<!-- -->`, and so on) in front of each selected line, or takes it off if every line already has it. **Un/Comment block** wraps the selection in the language's block comment marks, or removes them. The language comes from the file type; in a plain text file the command explains that it does not know the language. PostScript files (`.ps`, `.eps`) are recognized even though they show as plain text. |
| **Quotes** | **Educate** changes straight quotes to typesetter's (curly) quotes. Text in code (between backticks or in fenced blocks) and inside `<tags>` is not touched. **Straighten** changes curly quotes back to straight ones. |
| **Line Numbers** | **Add...** puts a number at the start of each line: you choose the **Starting line number**, the **Increment**, and the **characters to add after** the number. **Remove** takes the numbers off, but only when every non-blank line starts with a number and the numbers go up, so a log that starts each line with a date is not changed. |
| **Duplicate Lines** | **Duplicate Lines...** removes a line that is the same as the line before it. Lines that are the same but not next to each other stay. You can **ignore leading whitespace**, **ignore trailing whitespace**, and **remove blank lines**. |
| **Zap Gremlins** | **Zap Gremlins...** finds **Non-ASCII characters**, **Control characters** and **Null characters** (choose any of them) and then does one thing with each: **Delete** it, **Replace with ASCII equivalent** (an accented e becomes e, curly quotes become straight quotes), **Replace with character(s)** you type, **Replace with HTML hex entity** (`&#xE9;`), or **Replace with HTML named entity** (`&eacute;`). |
| **Whitespace** | **Convert spaces to tabs...** and **Convert tabs to spaces...** ask for the tab width (1 to 16), and whether to change only the indentation at the start of each line. **Strip trailing whitespace** takes spaces and tabs off the end of every line. |
| **Line Wrap** | **Wrap...** asks for a column and breaks longer lines at spaces (a word longer than the column stays whole, and continuation lines keep the indentation). **Unwrap** joins the lines of each paragraph into one line. Blank lines separate paragraphs. |

### Plugin Safety

A plugin is a program, and it can change your text, so install plugins only from people you trust. OcelotEdit limits what a plugin can do. It runs in a sandbox with **no access to your files, the network, or other programs**. It can see only the text it is given and the answers from its dialog. When a dialog has a field for a file or folder, the plugin sees **that file or folder, and nothing else**: the one you pick in the file chooser. It cannot open any other file. A plugin is stopped when it runs longer than the time limit in Settings (10 seconds unless you change it) or when you press **Cancel**. The only thing a plugin can change is the text it is asked to work on, and you can always **Undo**.

A plugin could still use a lot of memory. If OcelotEdit seems stuck, press **Cancel** in the **Running** window.

---

## Language Servers

A language server is a separate program that understands one language. When one is installed for the language of a text document, OcelotEdit starts it and adds:

- **Diagnostics:** errors and warnings are underlined; hover over one to read it. The status bar shows the server and the counts.
- **Hover:** rest the mouse on a name to see its type or documentation.
- **Completion:** after `.` or another trigger character, or with `Ctrl+Space`. Up and Down choose, Return or Tab inserts, Escape closes.
- **Language Server menu:** Complete (`Ctrl+Space`), Show Signature (`Ctrl+Shift+Space`, also shown after `(`), Go to Definition (`F12`), Find References (`Shift+F12`), Rename Symbol (`F2`), Code Actions (`Alt+Enter`), Format Document (`Alt+Shift+F`; formats the selection when there is one), Organize Imports (`Alt+Shift+O`), and Language Servers....

The server is chosen from the syntax shown in the status bar, so a script without an extension but with a `#!/usr/bin/env python3` line gets the Python server, and choosing Plain Text turns the server off for that document. Untitled documents and the hex editor have no server.

**Language Servers...** (in the Language Server menu, or the **Manage Language Servers...** button in Settings) lists the servers OcelotEdit knows: HTML, CSS/SCSS/Less, JSON, JavaScript/TypeScript, Python (pyright or python-lsp-server), Rust (rust-analyzer), C/C++/Objective-C (clangd), Go (gopls), Lua, Java (Eclipse JDT LS), shell, YAML and Swift (sourcekit-lsp from Xcode). For each one you can:

- **Install** or **Update** it. npm servers need Node.js, pip servers need Python 3, gopls needs Go; the others are downloaded from their GitHub releases. The output is shown at the bottom of the dialog.
- **Remove** an installed copy.
- Turn it on or off with the **Enabled** box.
- **Edit...** its arguments, environment variables, or a command to run instead (for a server you installed yourself).

Servers are installed in `~/.config/glowingcat/lsp_servers` on macOS and Linux and `%APPDATA%\glowingcat\lsp_servers` on Windows, one folder each, and are shared with the other Glowing Cat apps. A `catalog.json` file there can add servers.

In **Settings**, **Use language servers** turns the feature off, and **Format on save** and **Organize imports on save** run those commands each time you save (OcelotEdit waits up to 3 seconds for the server).

---

## Saving and Reloading

- **File > Save** (`Cmd/Ctrl+S`) and **Save As...** write the file. A new document asks for a name first.
- **File > Revert to Saved** reads the file from disk again, after asking if you have unsaved changes.
- When you return to OcelotEdit and a file has changed on disk, it asks whether to reload it. It asks once for each change, and tells you if you also have unsaved changes.
- Closing a file or a window with unsaved changes asks whether to **Save**, **Don't Save**, or **Cancel**.

---

## Settings

Open **Settings...** (on macOS, the **OcelotEdit** menu; on Windows and Linux, the same item in the first menu).

| Setting | Meaning |
|---------|---------|
| Font and Size | The font of the text and hex editors |
| Use tabs | Insert tab characters, not spaces, when you press Tab and when formatting |
| Spaces for tab | The width of a tab, and the indent used by formatting |
| Highlight color | The highlight color of the editor (blue by default) |
| Button highlight | The color of a toolbar button that is switched on (blue by default) |
| Show hex digits in capitals | `DE AD` or `de ad` in the hex editor |
| Ghostscript | Where Ghostscript is. Leave blank to look in the usual places |
| Image converter | Where the program is that converts HEIC, AVIF, and JPEG 2000 for the preview (`sips`, `magick`, `convert`, `heif-convert`, or `opj_decompress`). Leave blank to look in the usual places |
| Plugins repo URL | Where **Get Plugins** looks for plugins. The default is `https://github.com/richlesh/OcelotEdit/releases/latest`. Leave it as it is unless you publish your own plugins. See [Getting Plugins](#getting-plugins). |
| Time limit (seconds) | How long a plugin command may run before it is stopped, from 1 to 3600. The default is 10. Raise it if a command on a very large document is stopped before it finishes. |
| Use language servers | Start language servers for text documents. On by default. See [Language Servers](#language-servers). |
| Format on save, Organize imports on save | Run these language-server commands before each save. Off by default. |
| Theme | Light or dark |
| Button highlight | The color of toggled toolbar buttons |

---

## Menus

On macOS the first menu is **OcelotEdit** (About, Settings, Quit). On Windows and Linux those items are in the first menu of the window.

| Menu | Items |
|------|-------|
| **File** | New, New Window, Open, Open Recent, Close File, Close Window, Save, Save As, Revert to Saved, Reopen with Encoding, Page Setup, Print |
| **Edit** | Undo, Redo, Cut, Copy, Paste, Select All, Convert Tabs to Spaces, Convert Spaces to Tabs, Check JSON or XML, Format JSON or XML |
| **Search** | Find, Replace, Go to Line, Go to Offset |
| **Plugins** | Manage Plugins, then the commands of each installed plugin |
| **View** | Show as Hex, Show as Text, Byte Inspector, Word Wrap, Show Invisible Characters, Show/Hide Preview, Toggle Dark Mode |
| **Fold** | Collapse, Expand, Collapse All, Expand All, Collapse to Level |
| **Language Server** | Complete, Show Signature, Go to Definition, Find References, Rename Symbol, Code Actions, Format Document, Organize Imports, Language Servers |
| **Window** | Minimize, Zoom, Previous and Next window, and a list of the windows |
| **Help** | Online Documentation, Contact Support, Submit a Bug Report, Submit Feature Request, Purchase License Key, License Key, Check for Updates |

Shortcuts use `Cmd` on macOS and `Ctrl` on Windows and Linux.

---

## File Locations

| File | Location | Purpose |
|------|----------|---------|
| Settings | `~/.config/glowingcat/ocelotedit-settings.json` (Windows: `.config\glowingcat\ocelotedit-settings.json` in your user folder) | Fonts, tab settings, theme, colors, Ghostscript and image converter paths, the size of the window and its panes, the recent files, and the saved license |

| Plugins | `~/.config/glowingcat/ocelotedit/plugins/` (Windows: `.config\glowingcat\ocelotedit\plugins` in your user folder) | The ZIP files and folders of your plugins (see [Plugins](#plugins)) |

Deleting the settings file resets all settings, including the saved license. It does not remove your plugins.

---

## Platform Support

| Platform | Status |
|----------|--------|
| macOS (Apple Silicon ARM64) | Full support |
| Windows (x64 and ARM64) | Full support |
| Linux (x64 and ARM64) | Full support |

Intel Macs can run the ARM64 build under Rosetta 2. OcelotEdit includes its own Java runtime, so Java does not need to be installed.

OcelotEdit uses the network only when you ask: **Help > Check for Updates...** asks GitHub for the latest version, **Manage Plugins > Get Plugins...** reads the list of plugins from GitHub and downloads the ones you choose, and **Language Server > Language Servers...** downloads the servers you choose to install.

---

## Troubleshooting

| Problem | What to do |
|---------|-----------|
| The preview says Ghostscript was not found | Install Ghostscript (macOS: `brew install ghostscript`; Debian and Ubuntu: `sudo apt install ghostscript`; Windows: the installer from ghostscript.com), or enter its location in **Settings**. Then select the file again. |
| A PostScript file shows an error | The message from Ghostscript is shown. The file may have a mistake, or may need something a safe-mode run does not allow, such as writing a file. |
| The preview says the file is too large | Previews stop at 100 MB. The file still opens in the editor. |
| An SVG is not drawn | The markup may be invalid (the warning says so), or it may contain entity declarations. Pictures that link to other files are left out by design: embed them as `data:` URIs. |
| A HEIC, AVIF, or JPEG 2000 picture shows an install message | Install a converter as described under [Pictures](#pictures), or enter its location in **Settings**. Then select the file again. |
| A picture shows no preview | The file may be damaged or truncated, or in a format OcelotEdit does not know. |
| Accented letters look wrong | Use **File > Reopen with Encoding** and try another encoding, or choose the encoding of the text column in the hex editor. |
| **Show as Text** asks about changing bytes | The file contains bytes that are not valid in the detected encoding, or its line endings are mixed. Saving from the text editor would change them. Stay in the hex editor to keep them exactly. |
| **Format JSON or XML** says it is not available | The file has comments, a DOCTYPE, or text beside elements. Formatting would change its meaning. Use **Check** instead. |
| **Get Plugins** says it cannot find the list online yet | The newest release has no plugin list yet, or the **Plugins repo URL** in Settings points somewhere else. Check the address and your internet connection, and press **Refresh**. You can still install a plugin from a ZIP file with **Install...**. |
| **Get Plugins** says the Plugins repo address must start with `https://` | The address in **Settings** is not an https address. Put back the default, `https://github.com/richlesh/OcelotEdit/releases/latest`, or use the address of your own releases. |
| **Get Plugins** says a plugin "does not match the list" | The download was damaged or changed on the way. Nothing was installed. Press **Install Selected** again. |
| **Check JSON or XML** and **Format JSON or XML** are dimmed | The syntax of the document is not JSON or XML. Choose it from the status bar. |
| Another program changed the file | OcelotEdit asks whether to reload it when you return to the window. |
| A file will not open | OcelotEdit says why: it is a folder, or you may not read it. |

### Feature Requests and Bug Reporting

You may report issues and request new features using our [GitHub issue tracker](https://github.com/richlesh/OcelotEdit/issues).

---

## Plugin Developer Guide

This chapter is for people who want to write a plugin. You need a text editor and a little JavaScript. A plugin has a definition file (`plugin.json`), a script (`main.js`), and, if it asks for input, one dialog file for each dialog.

### A First Plugin

Make a folder named `shout` in the plugins folder and put two files in it.

`plugin.json`:

```json
{
  "id": "com.example.shout",
  "name": "Shout",
  "version": "1.0.0",
  "script": "main.js",
  "menu": { "label": "Shout", "function": "shout" }
}
```

`main.js`:

```javascript
function shout(text) {
  return text.toUpperCase() + "!";
}
```

Open **Plugins**: **Shout** is there. Select some text and choose it. To change the script, edit it and choose the command again. There is nothing to restart, because OcelotEdit reads the script each time the command runs.

### The Package

A plugin is a **folder**, or the same files in a **ZIP file**. In a ZIP, `plugin.json` goes at the top level. A ZIP made from a whole folder (the folder itself, with the files inside) also works. The macOS `__MACOSX` folder and `.DS_Store` files are ignored.

```
plugin.json          the definition (required)
main.js              the script (any name, set in plugin.json)
dialogs/sort.json    a dialog (any name, set in plugin.json)
```

Paths in `plugin.json` are relative to the plugin, use forward slashes, and may not contain `..`. A file larger than 1 MB is refused.

To make a ZIP, zip the files themselves, not the folder around them:

```
cd shout
zip -r ../shout.zip .
```

The repository's `plugins/package.sh` does this for each example plugin and writes the ZIP files to `plugins/dist`.

### plugin.json

| Key | Required | Meaning |
|-----|----------|---------|
| `id` | yes | A unique name for the plugin: letters, digits, dots, dashes and underscores, starting with a letter or digit, up to 100 characters. A reverse domain name such as `com.example.shout` is a good choice. Installing a plugin replaces an installed plugin with the same id. |
| `name` | yes | The name shown in **Manage Plugins** (up to 100 characters). |
| `version` | no | Any text, such as `1.2.0`. It is shown in **Manage Plugins** and when a plugin is replaced. |
| `author` | no | Who wrote it. |
| `description` | no | A few sentences about what it does. |
| `script` | yes | The path of the JavaScript file. |
| `mode` | no | `replace` (the default), `insert`, `lines` or `selection`. It sets how the result of every command is used (see [Insert Commands](#insert-commands) and [Line and Selection Commands](#line-and-selection-commands)). A submenu or a single command can set its own. |
| `menu` | yes | The plugin's line in the Plugins menu (see below). |

Other keys are ignored, so a plugin written for a newer version can still be loaded.

### The Menu

`menu` is one menu line. A menu line is one of three things:

- A **command**: it has a `label` and a `function`, and optionally a `dialog`.
- A **submenu**: it has a `label` and a list of `items`, each of which is a menu line.
- A **separator**: `{ "separator": true }`, allowed only inside `items`.

A line is either a command or a submenu, never both. A plugin with one command uses a command as its `menu`:

```json
"menu": { "label": "Sort Lines...", "function": "sortLines", "dialog": "dialogs/sort.json" }
```

A plugin with several commands uses a submenu:

```json
"menu": {
  "label": "Text Case",
  "items": [
    { "label": "Title Case", "function": "titleCase" },
    { "separator": true },
    { "label": "Lowercase", "function": "lowerCase" },
    { "label": "Uppercase", "function": "upperCase" }
  ]
}
```

| Key | Meaning |
|-----|---------|
| `label` | The text of the menu line (up to 60 characters). By custom, a command that asks for input ends with `...`. |
| `function` | The name of the JavaScript function to call. It must be a plain function name. |
| `dialog` | Optional. The path of a dialog file. The dialog is shown before the function runs. |
| `mode` | Optional. `replace`, `insert`, `lines` or `selection`, for this command (or for every command in this submenu). It overrides the `mode` of the plugin. |
| `items` | The lines of a submenu. A submenu inside a submenu is allowed, one level deep. |

A plugin may have at most 200 menu lines.

### The Function

```javascript
function name(text, options, context) {
  return newText;
}
```

| Argument | What it is |
|----------|-----------|
| `text` | The selected text, or the whole document if nothing is selected (for an insert command: the selected text, or an empty string). Line breaks are always `\n`. OcelotEdit converts them back to the file's own line ending when it saves. |
| `options` | An object with the answers from the command's dialog, by field id (see [Dialogs](#dialogs)). It is an empty object (`{}`) if the command has no dialog. |
| `context` | An object that describes where the text came from (see below). |

`context` has these properties:

| Property | Value |
|----------|-------|
| `selection` | `true` if `text` is the selection, `false` if it is the whole document |
| `fileName` | The name of the file, such as `notes.json`, or the name of an unsaved document |
| `syntax` | The syntax of the document as a MIME-style name, such as `text/json`, `text/xml`, `text/java`, or `text/plain` |
| `lineEnding` | `"LF"`, `"CRLF"`, or `"CR"`, the line ending of the file |
| `mode` | `"replace"`, `"insert"`, `"lines"` or `"selection"`, how the result of this command is used |
| `now` | The time the command was chosen, as a number of milliseconds since 1970, for `new Date(context.now)`. A script can use `Date.now()` too, but `context.now` is the moment the user chose the command, and it lets a plugin be tested with a fixed time. |

What the function returns:

| Return value | Result |
|--------------|--------|
| A string | The text replaces `text` (or, for an insert command, goes where the caret or the selection is). It can be longer or shorter, or an empty string. Line breaks (`\r\n`, `\r`) are turned into `\n`. |
| Nothing, `null`, or `undefined` | No change. |
| Anything else (a number, an object...) | An error: "The function must return text". |

If the function throws an error, or the script has a mistake, OcelotEdit shows the message with the file name and line number, and your text is not changed. You can throw an error on purpose to tell the user something: `throw new Error("This is not valid JSON")`.

Each time a command runs, OcelotEdit starts a **fresh** JavaScript environment, runs your whole script (which defines the functions), then calls the function. Nothing is kept from one run to the next, so keep the code outside functions short.

### Dialogs

A dialog is a JSON file that describes a form. OcelotEdit shows it as a native dialog, with the same look as the rest of the application, with **OK** and **Cancel**. The values go to the function in `options`.

```json
{
  "title": "Wrap Lines",
  "fields": [
    { "type": "label", "label": "Lines longer than this are broken at spaces." },
    { "id": "width", "label": "Wrap at column", "type": "number", "integer": true, "default": 80, "min": 10, "max": 500 },
    { "id": "mode", "label": "Break at", "type": "choice", "options": ["Spaces", "Anywhere"] },
    { "id": "keepIndent", "label": "Keep the indentation", "type": "checkbox", "default": true }
  ]
}
```

and in the script:

```javascript
function wrap(text, options) {
  // options.width is 80, options.mode is "Spaces", options.keepIndent is true
}
```

`title` is the title of the dialog (the plugin's name is used if it is missing). `fields` is a list of fields, at most 40.

Every field has a `type`. Fields other than `label` have an `id`, the name the value has in `options`. An `id` has letters, digits, `_` and `$`, does not start with a digit, and is used only once. These keys can be used on every field except a `label`:

| Key | Meaning |
|-----|---------|
| `id` | The name of the value in `options` (required) |
| `label` | The text next to the field (the `id` is used if it is missing) |
| `help` | A tip, shown when the pointer rests on the field |

The types:

| `type` | Control | Value in `options` | More keys |
|--------|---------|--------------------|-----------|
| `text` (the default) | One-line text box | String | `default` (a string), `required` (`true` means it must not be blank) |
| `textarea` | Several lines | String | `default`, `required`, `rows` (height, 1 to 30, default 5) |
| `number` | Number box with arrows | Number | `default` (0, or the nearest allowed value, if missing), `min`, `max`, `step` (default 1), `integer` (`true` rounds the value to a whole number) |
| `checkbox` | Check box (the `label` is its text) | `true` or `false` | `default` (`true` or `false`, default `false`) |
| `choice` | Pop-up menu, or radio buttons with `"style": "radio"` | String, one of the options | `options` (a list of strings, required), `default` (one of the options, the first if missing), `style` (`popup`, the default, or `radio`) |
| `path` | A box and a **Choose...** button for a file chooser | An object about the item chosen, or `null` if none was chosen (see below) | `choose` (`file`, `folder` or `any`; default `file`), `read` (`none`, `text` or `listing`; default `none`), `required` |
| `label` | Fixed text, no value | none | `label` (the text) |

#### Path fields

A plugin cannot open files or folders by itself. A `path` field is how it is given one: the user picks a file or folder in the ordinary file chooser, and the plugin receives **that item and what the field asks for, and nothing more**. The value in `options` is `null` if nothing was chosen (a field that is not `required` may be left empty), or an object with:

| Property | Meaning |
|----------|---------|
| `path` | The full path, such as `/Users/ada/notes.txt` |
| `name` | The name of the file or folder |
| `parent` | The path of the folder it is in |
| `directory` | `true` for a folder |
| `size` | The size in bytes (0 for a folder) |
| `modified` | When it last changed, in milliseconds since 1970 |
| `text` | With `"read": "text"` and a file: the file's text, with `\n` line breaks, or `null` if it could not be read as text. The file must be UTF-8 text of at most 1 MB. |
| `entries` | With `"read": "listing"` and a folder: the items directly in the folder (not in its subfolders), sorted by name, at most 1,000. Each has `name`, `directory`, `hidden`, `size` and `modified`. |
| `truncated` | With a listing: `true` if the folder has more than 1,000 items |
| `error` | With `text` or `listing`: why the text or the list is missing, or `null` |

For example, a command that inserts a file's text:

```json
{ "id": "file", "label": "File", "type": "path", "choose": "file", "read": "text", "required": true }
```

```javascript
function fileContents(text, options) {
  if (options.file.text === null) throw new Error(options.file.error);
  return options.file.text;
}
```

A mistake in a dialog file is reported when the plugin is loaded, with the field number, and **Manage Plugins** shows the plugin as one that cannot be used.

### The JavaScript Environment

Scripts run in **Rhino 1.9**, a JavaScript engine for Java. It implements ES5 completely and many features of newer versions of the language, but not all of them. If you use a newer feature and get a syntax error, write it the older way.

Supported:

- `const`, `let`, arrow functions, template literals (`` `text ${value}` ``)
- Destructuring, default parameters, rest parameters (`...rest`)
- `for (var x of list)` and `for (let x of list)`, over strings (whole characters), arrays, `Map` and `Set`
- Spread in array and object literals (`[...a, ...b]`, `{...o}`), generators
- `**`, `?.` and `??`
- `Map`, `Set`, `Symbol`, `Promise` (without `async`), and the newer String, Array and Object methods (`repeat`, `padStart`, `replaceAll`, `includes`, `flat`, `Array.from`, `Object.entries`, `Object.fromEntries`...)
- Regular expressions with named groups and the `u` flag
- `Array.prototype.sort` is stable

Not supported (a syntax error):

- `class` (use functions and objects)
- `async` and `await`
- Spread in a function call (use `fn.apply(null, list)`)
- `for (const x of list)` (use `let` or `var`)
- `Intl` (use `toLowerCase`, `toUpperCase`, and `localeCompare`)

There is **no** browser or Node.js environment: no `window`, `document`, `require`, `import`, `fetch`, `setTimeout`, or file access. Scripts cannot see Java classes. `console.log`, `console.info`, `console.warn` and `console.error` write to the standard error stream, which you see if you start OcelotEdit from a terminal.

### Limits

| Limit | Value |
|-------|-------|
| Running time of a function | The **Time limit** in Settings, 10 seconds unless the user changes it (1 to 3600). The script is stopped, and it cannot catch the stop. The user can also press **Cancel**. |
| Size of a plugin file | 1 MB each (`plugin.json`, the script, and each dialog) |
| Text the function may return | 64M characters (67,108,864), or 4 times the length of the text it was given if that is more |
| Memory | If a run, or putting its result in the document, would need more memory than OcelotEdit has, the command stops with a message and the text is not changed. |
| Menu lines in a plugin | 200 |
| Text read from a file by a path field | 1 MB, UTF-8 |
| Items listed from a folder by a path field | 1,000 |
| Fields in a dialog | 40 |

Memory is not limited, so a script that builds a huge string can make OcelotEdit run out of memory. Test with large text.

### Testing a Plugin

1. Work in a folder in the plugins folder. The Plugins menu is read when it opens, and the script each time a command runs.
2. **Manage Plugins** shows a plugin that failed to load, with the reason. The usual causes are a mistake in `plugin.json` (the message names the key), a script or dialog file that is missing, and an id that another plugin already has.
3. Try the command on an empty document, with a selection and without one, and with text that has accents, emoji, and a trailing line break. Use **Undo** to check that one step restores the text.
4. Make the ZIP and install it with **Manage Plugins > Install...** when it works. Remove the development folder from the plugins folder: a folder and a ZIP with the same id cannot both be installed.

### Publishing a Plugin

The plugins listed by **Get Plugins...** are the plugin folders in the `plugins` folder of the OcelotEdit repository. When a release of OcelotEdit is built, the release workflow runs `plugins/build.py`, which:

- makes a ZIP file for each plugin folder, named after the plugin's `id` (`com.glowingcat.sort-lines.zip`), and
- writes `plugins-index.json`, the list that Get Plugins reads, with each plugin's `id`, `name`, `version`, `author` and `description` from its `plugin.json`, and the `size` and SHA-256 `sha256` of its ZIP.

and attaches all of them to the release. GitHub releases have no folders, so the files sit side by side with the installers. The application reads them from the newest release, or from wherever the **Plugins repo URL** setting points. To publish plugins of your own, make releases that have a `plugins-index.json` and the ZIP files it lists, and put the address of your `.../releases/latest` in that setting.

To see what would be published, run it yourself:

```
python3 plugins/build.py            # writes plugins/dist
python3 plugins/build.py --out /tmp/out sort-lines
```

Change a plugin's `version` in its `plugin.json` when you change the plugin: that is how Get Plugins knows to offer an update.

### Tips

- A function that does not change the text can return it or return nothing. Neither marks the file as changed.
- Do not assume the text is a whole document. The function may get a part of a line.
- Keep a final line break the way you found it. The Sort Lines plugin takes it off, sorts, and puts it back.
- Skip the dialog when a command does not need one. A command without a dialog runs with one click.
- For several related commands, use one plugin with a submenu and one script, like Text Case.
- Read the ten example plugins in the `plugins` folder of the repository. They are complete, and the tests in the repository run them.

---

## License Key

OcelotEdit is free and open source software (GNU General Public License v3.0). A license key is optional. It supports the continued development of the software, and entering one removes the registration reminder: the splash screen shown when the app starts while it is unlicensed. It closes after 20 seconds, or click **OK**.

### How to Obtain a License Key

1. Open the purchase page in your web browser: [glowingcatsoftware.onfastspring.com/ocelotedit](https://glowingcatsoftware.onfastspring.com/ocelotedit). You can reach it from **Help > Purchase License Key...**, or from the link in the **License Key** dialog.
2. Complete the purchase using **the email address you want the key tied to**. The key is generated from that address, so use one you can still find later.
3. Keep the license key you receive and the email address you used. Together they are your license.

The key is **16 characters** (letters and digits), usually written in four groups of four: `XXXX-XXXX-XXXX-XXXX`.

### Entering Your License Key

1. Choose **Help > License Key...**.
2. Type or paste the **email address** you used for the purchase into the first field.
3. Type or paste the **16-character license key** into the second field. You can paste it with or without dashes, in upper or lower case. The dialog adds the dashes and capital letters for you.
4. When the email and key match, the **Save** button becomes active. Click **Save**. The registration reminder is gone from now on, and **About** shows that the app is licensed.

Use **Cancel** to close the dialog without saving.

The email address is not case-sensitive and extra spaces before or after it are ignored. Your license key is checked on your own computer, so no internet connection is needed to enter it.

### Where Your License Is Stored

Your email address and license key are saved in the settings file (see [File Locations](#file-locations)). To move a license to another computer, enter the same email and key there. To remove a license from this computer, delete the license entries from the settings file while the app is closed (or delete the settings file, which also resets your other settings).

### License Troubleshooting

| Problem | What to do |
|---------|-----------|
| **Save** stays gray | The email and key do not match. Check that the email is exactly the address used for the purchase, and that the key has 16 characters. |
| Pasted key looks different | That is normal: the dialog removes characters that are not letters or digits, makes letters uppercase, and adds a dash after every fourth character. |
| The reminder still appears after saving | Close and reopen the app, then open **About** to confirm it says the app is licensed. Re-enter the email and key if it does not. |
| The license is gone after reinstalling or on a new computer | Settings live in your home folder, not in the app. Enter the same email and key again. |
| You cannot find your key | Search your mailbox for the purchase receipt. If it is not there, contact Glowing Cat Software at [glowingcatsoftware.com](https://glowingcatsoftware.com) or through the GitHub issue tracker. |

### Why Support Open Source?

OcelotEdit is released under the GNU General Public License v3.0, which means it is free to use, study, modify, and share. Open source software like this is often maintained by small teams or individuals who rely on community support to keep improving it.

Purchasing a license key, even though the software is free, directly funds ongoing development, bug fixes and maintenance across macOS, Windows, and Linux, and the long-term sustainability of the project.

---

## License

OcelotEdit is free software: you can redistribute it and modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. It is distributed in the hope that it will be useful, but without any warranty. See the file `LICENSE`.

OcelotEdit includes these open source libraries: FlatLaf, RSyntaxTextArea, Gson, JSVG, Apache PDFBox, and TwelveMonkeys ImageIO. Ghostscript is not included and is used only if you install it.

Copyright (C) 2026 Richard Lesh, Glowing Cat Software.
