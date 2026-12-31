#!/bin/sh
# Builds a ZIP for each plugin folder here, in ./dist. The files go at the top level of the ZIP.
# Usage: ./package.sh            all plugins
#        ./package.sh sort-lines one plugin
cd "$(dirname "$0")" || exit 1
mkdir -p dist
if [ $# -gt 0 ]; then dirs="$*"; else dirs=$(ls -d */ | grep -v '^dist/$'); fi
for d in $dirs; do
  d=${d%/}
  [ -f "$d/plugin.json" ] || { echo "skipping $d: no plugin.json"; continue; }
  rm -f "dist/$d.zip"
  (cd "$d" && zip -q -r -X "../dist/$d.zip" . -x '.*' -x '__MACOSX/*') && echo "dist/$d.zip"
done
