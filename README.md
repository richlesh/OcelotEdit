![app_icon_256](app/src/main/resources/app_icon_256.png)

# OcelotEdit 0.1.0

A developer file viewer and editor, in development. It will show source code, JSON, YAML, XML, INI and Java Properties files with syntax highlighting, switch between a text editor and a hex editor, and preview images, SVG, PDF and PostScript. See [PLAN.md](PLAN.md).

## Status

Phases 1 and 2 of 6 are done: the application shell and the text editor.

- **Window:** a list of open files on the left, the editor in the middle with a status bar under it, and a preview pane on the right that can be hidden (empty until phase 4).
- **Opening files:** File > Open (several at once), Open Recent, drag and drop, files passed on the command line or by the OS. A file is never listed twice, even across windows or through a symbolic link. A file that is not text, or is larger than 64 MB, shows an information panel until the hex editor arrives.
- **Text editing:** syntax highlighting for about 55 languages and formats, including JSON, YAML, XML, INI and Java Properties, chosen from the file name or first line and changeable from the status bar. Undo and redo, find and replace, go to line, tab and space conversion, word wrap, invisible characters, a minimap, printing.
- **Encodings and line endings:** UTF-8 (with or without a byte order mark), UTF-16 and UTF-32 in either byte order, and legacy encodings. A file is written back in the encoding, byte order mark and line ending it was read in. File > Reopen with Encoding fixes a file that was detected wrongly.
- **Saving:** Save, Save As, Revert to Saved, a prompt when a file changes on disk, and a Save/Don't Save/Cancel prompt when closing files with unsaved changes. New documents start untitled.
- **Settings and chrome:** light and dark themes, editor font and tab settings, About, splash and license dialogs, Check for Updates, and the Window and Help menus shared with the other Glowing Cat apps.

The hex editor and the previews come in the next phases. See [PLAN.md](PLAN.md).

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

Run the **Build Native Packages** workflow with a version such as `0.1.0` (no `v` prefix). It builds a signed DMG, MSI and Windows installer, and DEB and RPM packages for x64 and Arm64.
