![app_icon_256](app/src/main/resources/app_icon_256.png)

# OcelotEdit 0.1.0

A developer file viewer and editor, in development. It will show source code, JSON, YAML, XML, INI and Java Properties files with syntax highlighting, switch between a text editor and a hex editor, and preview images, SVG, PDF and PostScript. See [PLAN.md](PLAN.md).

## Status

Phase 1 of 6 is done: the application shell.

- Window with a list of open files on the left, an editor area in the middle (a placeholder for now) and a preview pane on the right that can be hidden.
- File > Open (several files at once), Open Recent, drag and drop, and files passed on the command line or by the OS. A file is never listed twice, even across windows or through a symbolic link.
- Light and dark themes, settings for the editor font and tabs, About, splash and license dialogs, Check for Updates, and the Window and Help menus shared with the other Glowing Cat apps.

The text editor, hex editor and previews come in the next phases.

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
