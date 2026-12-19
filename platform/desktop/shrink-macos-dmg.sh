#!/usr/bin/env bash
# Builds a DMG from an already-packaged ADOKTL.app with unused payload removed.
#   usage: shrink-macos-dmg.sh <ADOKTL.app> <output.dmg>
# Removes the Skiko runtime jar left over after Compose unpacked this OS's dylib
# into Contents/app, plus LWJGL native jars for other platforms/architectures.
set -euo pipefail

APP_DIR="$1"
OUT_DMG="$2"
APPDIR="$APP_DIR/Contents/app"

rm -f "$APPDIR"/skiko-awt-runtime-*.jar

ARCH="$(uname -m)"
for f in "$APPDIR"/lwjgl*natives*.jar; do
    [ -e "$f" ] || continue
    base="$(basename "$f")"
    if [ "$ARCH" = "arm64" ]; then
        case "$base" in
            *natives-macos-arm64*) ;;
            *) rm -f "$f" ;;
        esac
    else
        case "$base" in
            *natives-macos-arm64*) rm -f "$f" ;;
            *natives-macos*) ;;
            *) rm -f "$f" ;;
        esac
    fi
done

# Drop classpath entries whose jar was removed above.
python3 - "$APPDIR/ADOKTL.cfg" <<'PY'
import pathlib
import sys

cfg = pathlib.Path(sys.argv[1])
appdir = cfg.parent
prefix = "app.classpath=$APPDIR/"
lines = cfg.read_text().splitlines()
kept = [
    line for line in lines
    if not (line.startswith(prefix) and not (appdir / line[len(prefix):]).exists())
]
cfg.write_text("\n".join(kept) + "\n")
PY

rm -f "$OUT_DMG"
hdiutil create -quiet -ov -volname ADOKTL -srcfolder "$APP_DIR" -format UDZO "$OUT_DMG"
