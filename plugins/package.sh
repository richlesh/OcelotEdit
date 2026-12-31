#!/bin/sh
# Builds a ZIP for each plugin folder here, and the plugin list, in ./dist (see build.py).
# Usage: ./package.sh                 all plugins
#        ./package.sh sort-lines      one plugin
#        ./package.sh --out /some/dir all plugins, written to /some/dir
exec python3 "$(dirname "$0")/build.py" "$@"
