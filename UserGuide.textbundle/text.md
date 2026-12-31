<div style="float: left;margin-right:10pt;">

![](assets/app_icon_256.png){width=256}

</div>

# OcelotEdit User Guide

**Version 1.0.0**

OcelotEdit is a file viewer and editor for developers, for macOS, Windows, and Linux. It opens source code, JSON, YAML, XML, INI, and Java Properties files with syntax highlighting, and switches any file between a text editor and a hex editor. Files that are not text open in the hex editor. Pictures, SVG drawings, PDF files, and PostScript files are drawn in a preview pane next to the editor, so you can look at a file and change its bytes in one window.

---

<div style="clear: left;">

## Table of Contents

- [Getting Started](#getting-started)
- [The Window](#the-window)
- [Opening Files](#opening-files)
- [Text Editing](#text-editing)
- [Encodings and Line Endings](#encodings-and-line-endings)
- [Checking and Formatting JSON and XML](#checking-and-formatting-json-and-xml)
- [Hex Editing](#hex-editing)
- [The Byte Inspector](#the-byte-inspector)
- [Preview](#preview)
- [Saving and Reloading](#saving-and-reloading)
- [Settings](#settings)
- [Menus](#menus)
- [File Locations](#file-locations)
- [Platform Support](#platform-support)
- [Troubleshooting](#troubleshooting)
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
| Bitmap pictures | Hex editor | Yes |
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

PNG, JPEG, GIF, BMP, TIFF, WebP, PSD, TGA, PNM, ICO, and ICNS (the largest picture inside the icon). Transparent areas show a checkerboard. Very large pictures (over 25 megapixels) are read at reduced size, and a picture over 2 gigapixels is refused. HEIC and AVIF files cannot be shown.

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
| Highlight color | The highlight color of the editor |
| Show hex digits in capitals | `DE AD` or `de ad` in the hex editor |
| Ghostscript | Where Ghostscript is. Leave blank to look in the usual places |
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
| **View** | Show as Hex, Show as Text, Byte Inspector, Word Wrap, Show Invisible Characters, Show/Hide Preview, Toggle Dark Mode |
| **Window** | Minimize, Zoom, Previous and Next window, and a list of the windows |
| **Help** | Online Documentation, Contact Support, Submit a Bug Report, Submit Feature Request, Purchase License Key, License Key, Check for Updates |

Shortcuts use `Cmd` on macOS and `Ctrl` on Windows and Linux.

---

## File Locations

| File | Location | Purpose |
|------|----------|---------|
| Settings | `~/.config/glowingcat/ocelotedit-settings.json` (Windows: `.config\glowingcat\ocelotedit-settings.json` in your user folder) | Fonts, tab settings, theme, colors, Ghostscript path, the size of the window and its panes, the recent files, and the saved license |

Deleting the settings file resets all settings, including the saved license.

---

## Platform Support

| Platform | Status |
|----------|--------|
| macOS (Apple Silicon ARM64) | Full support |
| Windows (x64 and ARM64) | Full support |
| Linux (x64 and ARM64) | Full support |

Intel Macs can run the ARM64 build under Rosetta 2. OcelotEdit includes its own Java runtime, so Java does not need to be installed.

The only network access is **Help > Check for Updates...**, which asks GitHub for the latest version.

---

## Troubleshooting

| Problem | What to do |
|---------|-----------|
| The preview says Ghostscript was not found | Install Ghostscript (macOS: `brew install ghostscript`; Debian and Ubuntu: `sudo apt install ghostscript`; Windows: the installer from ghostscript.com), or enter its location in **Settings**. Then select the file again. |
| A PostScript file shows an error | The message from Ghostscript is shown. The file may have a mistake, or may need something a safe-mode run does not allow, such as writing a file. |
| The preview says the file is too large | Previews stop at 100 MB. The file still opens in the editor. |
| An SVG is not drawn | The markup may be invalid (the warning says so), or it may contain entity declarations. Pictures that link to other files are left out by design: embed them as `data:` URIs. |
| A picture shows no preview | HEIC and AVIF are not supported. Other formats that fail are damaged or truncated. |
| Accented letters look wrong | Use **File > Reopen with Encoding** and try another encoding, or choose the encoding of the text column in the hex editor. |
| **Show as Text** asks about changing bytes | The file contains bytes that are not valid in the detected encoding, or its line endings are mixed. Saving from the text editor would change them. Stay in the hex editor to keep them exactly. |
| **Format JSON or XML** says it is not available | The file has comments, a DOCTYPE, or text beside elements. Formatting would change its meaning. Use **Check** instead. |
| **Check JSON or XML** and **Format JSON or XML** are dimmed | The syntax of the document is not JSON or XML. Choose it from the status bar. |
| Another program changed the file | OcelotEdit asks whether to reload it when you return to the window. |
| A file will not open | OcelotEdit says why: it is a folder, or you may not read it. |

### Feature Requests and Bug Reporting

You may report issues and request new features using our [GitHub issue tracker](https://github.com/richlesh/OcelotEdit/issues).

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
