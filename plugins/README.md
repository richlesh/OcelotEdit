# OcelotEdit example plugins

Three plugins that show how plugins are written. Each is a folder with a `plugin.json`, a `main.js`, and, if it asks for input, a dialog file in `dialogs/`. The Plugin Developer Guide in `UserGuide.textbundle` explains every part.

| Folder | Plugin | Shows |
|--------|--------|-------|
| `sort-lines` | Sort Lines | One command with a dialog that has a choice and three check boxes |
| `text-case` | Text Case | A submenu of commands with no dialog |
| `line-wrap` | Line Wrap | A submenu where one command has a dialog (a number) and one does not |

## Use one

Copy its folder into the plugins folder (`~/.config/glowingcat/ocelotedit/plugins`; on Windows `.config\glowingcat\ocelotedit\plugins` in your user folder). The Plugins menu shows it the next time it opens.

Or build a ZIP and install it with **Plugins > Manage Plugins... > Install...**:

```sh
./package.sh              # a ZIP for every plugin, in ./dist
./package.sh sort-lines   # one plugin
```

## Write one

Start from the closest example, change `id` in `plugin.json` (it must be unique), and edit the script. The tests in `app/src/test/java/com/glowingcat/ocelotedit/plugins/ExamplePluginsTest.java` run these three plugins and are a model for testing your own.
