#!/usr/bin/env python3
"""Sets the document types of the OcelotEdit app bundle.

jpackage writes a private type for .txt. This replaces it with the system's plain-text type, which
OcelotEdit opens by default, and lists the other text and image types at the Alternate rank: files of
those types can be dropped on the icon and OcelotEdit shows in their Open With menu, but it never
becomes their default.

Usage: patch_info_plist.py OcelotEdit.app/Contents/Info.plist
"""
import plistlib
import sys

DEFAULT_TYPES = ["public.plain-text"]

ALTERNATE_TYPES = [
    "public.text",          # any text, including source code, JSON, YAML, XML, INI, properties
    "public.source-code",
    "public.script",
    "public.json",
    "public.xml",
    "public.image",         # PNG, JPEG, GIF, TIFF, BMP, ICO, ICNS, SVG, WebP...
    "public.svg-image",
    "com.adobe.pdf",
    "com.adobe.postscript",
    "com.adobe.encapsulated-postscript",
]


def main(path):
    with open(path, "rb") as f:
        info = plistlib.load(f)
    info["CFBundleDocumentTypes"] = [
        {
            "CFBundleTypeName": "Text Document",
            "CFBundleTypeRole": "Editor",
            "LSHandlerRank": "Default",
            "LSItemContentTypes": DEFAULT_TYPES,
        },
        {
            "CFBundleTypeName": "Text, Image and Document Files",
            "CFBundleTypeRole": "Editor",
            "LSHandlerRank": "Alternate",
            "LSItemContentTypes": ALTERNATE_TYPES,
        },
    ]
    # The private .txt type that jpackage declared is no longer used
    info.pop("UTExportedTypeDeclarations", None)
    with open(path, "wb") as f:
        plistlib.dump(info, f)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
