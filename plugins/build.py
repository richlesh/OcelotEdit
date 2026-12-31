#!/usr/bin/env python3
"""Builds the plugin ZIP files and the list of them that Plugins > Manage Plugins > Get Plugins reads.

For every plugin folder here (a folder with a plugin.json) it writes <id>.zip, and it writes
plugins-index.json with each plugin's name, author, version and description, and the size and SHA-256
of its ZIP. The release workflow attaches all of these files to the GitHub release.

Usage: build.py [--out DIR] [FOLDER ...]
  --out DIR   where to write the files (default: ./dist next to this script)
  FOLDER ...  build only these plugin folders (default: every plugin folder)
"""
import hashlib
import json
import os
import re
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
INDEX_NAME = "plugins-index.json"
SCHEMA = 1
ID = re.compile(r"[A-Za-z0-9][A-Za-z0-9._-]{0,99}$")
# Every ZIP gets the same date, so building twice gives the same file
FIXED_DATE = (2026, 1, 1, 0, 0, 0)


def fail(message):
    sys.exit("build.py: " + message)


def plugin_folders(names):
    if names:
        return [os.path.join(HERE, n) for n in names]
    found = []
    for name in sorted(os.listdir(HERE)):
        path = os.path.join(HERE, name)
        if name != "dist" and os.path.isfile(os.path.join(path, "plugin.json")):
            found.append(path)
    return found


def files_in(folder):
    """The plugin's files, relative, sorted, without hidden files."""
    out = []
    for root, dirs, names in os.walk(folder):
        dirs[:] = sorted(d for d in dirs if not d.startswith(".") and d != "__MACOSX")
        for name in sorted(names):
            if not name.startswith("."):
                out.append(os.path.relpath(os.path.join(root, name), folder).replace(os.sep, "/"))
    return out


def read_manifest(folder):
    path = os.path.join(folder, "plugin.json")
    try:
        with open(path, encoding="utf-8") as f:
            m = json.load(f)
    except (OSError, ValueError) as e:
        fail("%s: cannot read plugin.json: %s" % (folder, e))
    for key in ("id", "name", "script"):
        if not isinstance(m.get(key), str) or not m[key].strip():
            fail("%s: plugin.json has no \"%s\"" % (folder, key))
    if not ID.match(m["id"]):
        fail("%s: \"%s\" is not a valid plugin id" % (folder, m["id"]))
    if "menu" not in m:
        fail("%s: plugin.json has no \"menu\"" % folder)
    if not os.path.isfile(os.path.join(folder, m["script"])):
        fail("%s: the script %s is missing" % (folder, m["script"]))
    return m


def build_zip(folder, target):
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as z:
        for rel in files_in(folder):
            info = zipfile.ZipInfo(rel, date_time=FIXED_DATE)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            with open(os.path.join(folder, rel), "rb") as f:
                z.writestr(info, f.read())


def main(argv):
    out = os.path.join(HERE, "dist")
    names = []
    i = 0
    while i < len(argv):
        if argv[i] == "--out":
            i += 1
            if i >= len(argv):
                fail("--out needs a folder")
            out = os.path.abspath(argv[i])
        else:
            names.append(argv[i])
        i += 1
    os.makedirs(out, exist_ok=True)

    entries = []
    seen = set()
    for folder in plugin_folders(names):
        m = read_manifest(folder)
        if m["id"] in seen:
            fail("the id %s is used by two plugins" % m["id"])
        seen.add(m["id"])
        zip_name = m["id"] + ".zip"
        target = os.path.join(out, zip_name)
        build_zip(folder, target)
        with open(target, "rb") as f:
            data = f.read()
        entries.append({
            "id": m["id"],
            "name": m["name"],
            "version": str(m.get("version", "")),
            "author": str(m.get("author", "")),
            "description": str(m.get("description", "")),
            "file": zip_name,
            "size": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
        })
        print(target)
    entries.sort(key=lambda e: (e["name"].lower(), e["id"]))
    index = os.path.join(out, INDEX_NAME)
    with open(index, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"schema": SCHEMA, "plugins": entries}, f, indent=2, ensure_ascii=False)
        f.write("\n")
    print(index)


if __name__ == "__main__":
    main(sys.argv[1:])
