# OcelotEdit example plugins

Ten plugins that show how plugins are written. Each is a folder with a `plugin.json`, a `main.js`, and, if it asks for input, a dialog file in `dialogs/`. The Plugin Developer Guide in `UserGuide.textbundle` explains every part.

| Folder | Plugin | Shows |
|--------|--------|-------|
| `sort-lines` | Sort Lines | One command with a dialog that has a choice and three check boxes |
| `text-case` | Text Case | A submenu of commands with no dialog |
| `comments` | Comments | `lines` and `selection` modes, and choosing the behavior from `context.syntax` |
| `quotes` | Quotes | Text processing that leaves code and tags alone |
| `line-numbers` | Line Numbers | A dialog with number and text fields, and a command that refuses to change text it does not understand |
| `duplicate-lines` | Duplicate Lines | A dialog of check boxes |
| `zap-gremlins` | Zap Gremlins | Radio buttons, check boxes and a text field in one dialog |
| `whitespace` | Whitespace | Two dialogs and a command without one, in one submenu |
| `line-wrap` | Line Wrap | A submenu where one command has a dialog (a number) and one does not |
| `insert` | Insert | Insert mode (results go at the caret), separators in a submenu, and dialogs that pick a file or folder |

## Use one

Copy its folder into the plugins folder (`~/.config/glowingcat/ocelotedit/plugins`; on Windows `.config\glowingcat\ocelotedit\plugins` in your user folder). The Plugins menu shows it the next time it opens.

Or install it from the app: **Plugins > Manage Plugins... > Get Plugins...** lists the plugins published with the newest release.

To build the ZIP files and the list yourself:

```sh
./package.sh                  # a ZIP for every plugin, and plugins-index.json, in ./dist
./package.sh sort-lines       # one plugin
./package.sh --out /some/dir  # somewhere else
```

`package.sh` runs `build.py` (Python 3). Each ZIP is named after the plugin's `id`, and `plugins-index.json` lists each plugin's id, name, version, author and description, and the size and SHA-256 of its ZIP. The release workflow runs the same script and attaches the files to the release. Get Plugins reads them from the newest release.

## Write one

Start from the closest example, change `id` in `plugin.json` (it must be unique), and edit the script. The tests in `app/src/test/java/com/glowingcat/ocelotedit/plugins/ExamplePluginsTest.java` run these plugins and are a model for testing your own.

## Try the files before publishing

Build them, serve the folder on your own computer, and put its address in **Settings > Plugins repo URL** (only https, or `127.0.0.1` and `localhost` over http, are accepted):

```sh
./package.sh
cd dist && python3 -m http.server 8000
```

Set the **Plugins repo URL** to `http://127.0.0.1:8000/`, then open **Plugins > Manage Plugins... > Get Plugins...**. Set it back to `https://github.com/richlesh/OcelotEdit/releases/latest` (or clear the field) when you are done.

The address is followed like GitHub's: a redirect to `.../releases/tag/<tag>` becomes `.../releases/download/<tag>/`, and any other address is used as the folder. In the folder a `plugins/` folder is tried first and then the folder itself.
