#!/usr/bin/env bash
#
# Packages a jpackage app-image directory into an AppImage.
#
# Usage: make_appimage.sh <app-image-dir> <output.AppImage> <icon.png>
#
set -euo pipefail

APP_DIR="$1"
OUTPUT="$2"
ICON="$3"
APP_NAME="FAS-Mcp"
DESKTOP_NAME="fas-mcp"

if [[ ! -d "$APP_DIR" ]]; then
  echo "ERROR: app-image directory not found: $APP_DIR" >&2
  exit 1
fi
if [[ ! -f "$ICON" ]]; then
  echo "ERROR: icon not found: $ICON" >&2
  exit 1
fi

STAGE_ROOT="$(mktemp -d)"
APPDIR="$STAGE_ROOT/AppDir"
trap 'rm -rf "$STAGE_ROOT"' EXIT
mkdir -p "$APPDIR"
cp -a "$APP_DIR"/. "$APPDIR"/

BIN=""
for candidate in "$APPDIR"/bin/*; do
  if [[ -f "$candidate" && -x "$candidate" ]]; then
    BIN="$candidate"
    break
  fi
done
if [[ -z "$BIN" ]]; then
  echo "ERROR: no executable found in $APPDIR/bin" >&2
  exit 1
fi
BIN_NAME="$(basename "$BIN")"

cat > "$APPDIR/AppRun" <<EOF
#!/bin/sh
HERE="\$(dirname "\$(readlink -f "\$0")")"
exec "\$HERE/bin/$BIN_NAME" "\$@"
EOF
chmod +x "$APPDIR/AppRun"

mkdir -p "$APPDIR/usr/share/icons/hicolor/512x512/apps" \
         "$APPDIR/usr/share/icons/hicolor/128x128/apps"
cp "$ICON" "$APPDIR/usr/share/icons/hicolor/512x512/apps/${DESKTOP_NAME}.png"
cp "$ICON" "$APPDIR/usr/share/icons/hicolor/128x128/apps/${DESKTOP_NAME}.png"

cat > "$APPDIR/${DESKTOP_NAME}.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=${APP_NAME}
Exec=AppRun
Icon=${DESKTOP_NAME}
Terminal=false
Categories=Utility;
EOF

APPIMAGETOOL_BIN="${APPIMAGETOOL:-$(command -v appimagetool || true)}"
if [[ -z "$APPIMAGETOOL_BIN" ]]; then
  echo "ERROR: appimagetool not found. Install it or set APPIMAGETOOL." >&2
  exit 1
fi

export ARCH="${ARCH:-$(uname -m)}"
"$APPIMAGETOOL_BIN" "$APPDIR" "$OUTPUT"
echo "AppImage created: $OUTPUT"
