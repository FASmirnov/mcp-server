#!/usr/bin/env bash
#
# Builds the FAS-Mcp server (Atlassian MCP, read-only).
#
# Usage:
#   ./build.sh              # compile, test, build the shaded jar
#   ./build.sh --skip-tests # build without running tests
#   ./build.sh --native     # additionally create a jpackage app-image
#   ./build.sh --installer  # additionally create platform installer(s)
#                            #   macOS: dmg + pkg
#                            #   Linux: deb + rpm (+ AppImage if appimagetool exists)
#                            #   Windows Git Bash/MSYS: msi + exe
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

RUN_TESTS=1
BUILD_NATIVE=0
BUILD_INSTALLER=0

for arg in "$@"; do
  case "$arg" in
    --skip-tests) RUN_TESTS=0 ;;
    --native)     BUILD_NATIVE=1 ;;
    --installer)  BUILD_INSTALLER=1 ;;
    -h|--help)
      echo "Usage: ./build.sh [--skip-tests] [--native] [--installer]"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

# ---------------------------------------------------------------------------
# Locate a JDK 21+ and Maven.
#
# A locally installed toolchain (./.tools) is preferred so that the build does
# not depend on the state of the host machine.
# ---------------------------------------------------------------------------
find_java_home() {
  if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    echo "$JAVA_HOME"
    return 0
  fi
  for candidate in "$SCRIPT_DIR"/.tools/jdk-*/Contents/Home "$SCRIPT_DIR"/.tools/jdk-*; do
    if [[ -x "$candidate/bin/java" ]]; then
      echo "$candidate"
      return 0
    fi
  done
  if command -v /usr/libexec/java_home >/dev/null 2>&1; then
    local home
    home="$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home 2>/dev/null || true)"
    if [[ -n "$home" && -x "$home/bin/java" ]]; then
      echo "$home"
      return 0
    fi
  fi
  if command -v java >/dev/null 2>&1; then
    local resolved
    resolved="$(cd "$(dirname "$(command -v java)")" && pwd)"
    resolved="$(cd "$resolved/.." && pwd)"
    if [[ -x "$resolved/bin/java" ]]; then
      echo "$resolved"
      return 0
    fi
  fi
  return 1
}

find_maven() {
  if command -v mvn >/dev/null 2>&1; then
    command -v mvn
    return 0
  fi
  for candidate in "$SCRIPT_DIR"/.tools/apache-maven-*/bin/mvn "$SCRIPT_DIR/mvnw"; do
    if [[ -x "$candidate" ]]; then
      echo "$candidate"
      return 0
    fi
  done
  return 1
}

JAVA_HOME_RESOLVED="$(find_java_home || true)"
if [[ -z "$JAVA_HOME_RESOLVED" ]]; then
  echo "ERROR: JDK 21 or newer was not found." >&2
  echo "Set JAVA_HOME or place a JDK into $SCRIPT_DIR/.tools" >&2
  exit 1
fi
export JAVA_HOME="$JAVA_HOME_RESOLVED"
export PATH="$JAVA_HOME/bin:$PATH"

JAVA_VERSION="$("$JAVA_HOME/bin/java" -version 2>&1 | head -n 1 | sed -E 's/.*version "([0-9]+).*/\1/')"
echo "Using JDK:  $JAVA_HOME (major version ${JAVA_VERSION:-unknown})"

MVN="$(find_maven || true)"
if [[ -z "$MVN" ]]; then
  echo "ERROR: Maven was not found." >&2
  echo "Install Maven or place it into $SCRIPT_DIR/.tools" >&2
  exit 1
fi
echo "Using Maven: $MVN"

# Single source of truth for the release version: pom.xml.
# The git tag for a release must be v<VERSION> (e.g. pom 1.0.0 -> tag v1.0.0).
VERSION="$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' "$SCRIPT_DIR/pom.xml" | head -n 1)"
if [[ -z "$VERSION" ]]; then
  echo "ERROR: cannot determine project version from pom.xml" >&2
  exit 1
fi
echo "Project version: $VERSION"

# ---------------------------------------------------------------------------
# Build
# ---------------------------------------------------------------------------
if [[ "$RUN_TESTS" -eq 1 ]]; then
  "$MVN" -B clean verify
else
  "$MVN" -B clean package -DskipTests
fi

JAR="$SCRIPT_DIR/target/fas-mcp-${VERSION}-all.jar"
if [[ ! -f "$JAR" ]]; then
  echo "ERROR: expected artifact not found: $JAR" >&2
  exit 1
fi

echo
echo "Build succeeded."
echo "  Executable jar: $JAR"
echo "  Size:           $(du -h "$JAR" | cut -f1)"
echo
echo "Run with: java -jar target/fas-mcp-${VERSION}-all.jar"

# ---------------------------------------------------------------------------
# jpackage helpers.
# ---------------------------------------------------------------------------
os_name="$(uname -s)"
icon_dir="$SCRIPT_DIR/src/main/resources/installer"

icon_for_type() {
  case "$1" in
    dmg|pkg)       printf '%s\n' "icon.icns" ;;
    deb|rpm|appimage) printf '%s\n' "icon.png" ;;
    msi|exe)       printf '%s\n' "icon.ico" ;;
    *)             printf '\n' ;;
  esac
}

icon_for_os() {
  case "$os_name" in
    Darwin)                 icon_for_type dmg ;;
    Linux)                  icon_for_type deb ;;
    MINGW*|MSYS*|CYGWIN*)   icon_for_type msi ;;
    *)                      printf '\n' ;;
  esac
}

run_jpackage() {
  local jtype="$1"
  local jdest="$2"
  shift 2

  local icon_name
  icon_name="$(icon_for_type "$jtype")"

  local -a cmd
  cmd=("$JAVA_HOME/bin/jpackage" \
    --type "$jtype" \
    --name "FAS-Mcp" \
    --input "$SCRIPT_DIR/target" \
    --main-jar "fas-mcp-${VERSION}-all.jar" \
    --main-class com.fas.mcp.application.Application \
    --dest "$jdest" \
    --java-options "-Dfile.encoding=UTF-8" \
    --java-options "-Dfas.mcp.ui=true" \
    --java-options "-Xmx512m" \
    --vendor "FAS" \
    --app-version "$VERSION" \
    --description "FAS-Mcp: read-only MCP server for Jira, Confluence, Bitbucket and GitLab" \
    --copyright "Copyright (c) 2026 FAS")

  if [[ -n "$icon_name" && -f "$icon_dir/$icon_name" ]]; then
    cmd+=(--icon "$icon_dir/$icon_name")
  fi
  if [[ $# -gt 0 ]]; then
    cmd+=("$@")
  fi
  "${cmd[@]}"
}

# ---------------------------------------------------------------------------
# macOS pkg post-processing: jpackage always emits scaling="none" for the
# installer background, which shows our image at native size in the corner.
# Rewrite the Distribution to scale it proportionally to the pane instead.
# ---------------------------------------------------------------------------
postprocess_pkg_installer() {
  local pkg_path="$1"
  local work
  work="$(mktemp -d)"
  if ! pkgutil --expand "$pkg_path" "$work/expanded"; then
    echo "WARNING: pkgutil --expand failed for $pkg_path; background left unscaled." >&2
    rm -rf "$work"
    return 0
  fi
  local dist_xml="$work/expanded/Distribution"
  if [[ ! -f "$dist_xml" ]]; then
    echo "WARNING: Distribution not found in $pkg_path; skipping post-processing." >&2
    rm -rf "$work"
    return 0
  fi
  sed -i '' 's/scaling="none"/scaling="proportionalToFit"/g' "$dist_xml"

  # productbuild cannot embed bundle-style component packages, so flatten
  # each expanded component package first.
  local pkgs_dir="$work/pkgs"
  mkdir -p "$pkgs_dir"
  local name base
  for comp in "$work"/expanded/*.pkg; do
    [[ -d "$comp" ]] || continue
    name="$(basename "$comp")"
    if ! pkgutil --flatten "$comp" "$pkgs_dir/$name"; then
      echo "WARNING: pkgutil --flatten failed for $name; keeping original installer." >&2
      rm -rf "$work"
      return 0
    fi
  done

  local rebuilt="$work/FAS-Mcp-rebuilt.pkg"
  if ! productbuild --distribution "$dist_xml" \
      --resources "$work/expanded/Resources" \
      --package-path "$pkgs_dir" "$rebuilt"; then
    echo "WARNING: productbuild failed for $pkg_path; keeping original installer." >&2
    rm -rf "$work"
    return 0
  fi
  mv "$rebuilt" "$pkg_path"
  rm -rf "$work"
}

# ---------------------------------------------------------------------------
# Optional native distribution via jpackage (bundled JRE, no Java required).
# ---------------------------------------------------------------------------
if [[ "$BUILD_NATIVE" -eq 1 ]]; then
  if [[ ! -x "$JAVA_HOME/bin/jpackage" ]]; then
    echo "ERROR: jpackage is not available in $JAVA_HOME/bin" >&2
    exit 1
  fi

  DIST="$SCRIPT_DIR/dist"
  rm -rf "$DIST"
  mkdir -p "$DIST"

  echo
  echo "Creating native distribution with jpackage (this may take a few minutes)..."
  run_jpackage app-image "$DIST"

  echo "Native distribution created in: $DIST"
fi

# ---------------------------------------------------------------------------
# Optional platform installers via jpackage.
# Installers must be built on the target OS.
# ---------------------------------------------------------------------------
if [[ "$BUILD_INSTALLER" -eq 1 ]]; then
  if [[ ! -x "$JAVA_HOME/bin/jpackage" ]]; then
    echo "ERROR: jpackage is not available in $JAVA_HOME/bin" >&2
    exit 1
  fi

  INSTALLER_DIST="$SCRIPT_DIR/dist/installers"
  rm -rf "$INSTALLER_DIST"
  mkdir -p "$INSTALLER_DIST"

  case "$os_name" in
    Darwin)                 installer_types=(dmg pkg) ;;
    Linux)                  installer_types=(deb rpm) ;;
    MINGW*|MSYS*|CYGWIN*)   installer_types=(msi exe) ;;
    *)
      echo "ERROR: unsupported OS for installer build: $os_name" >&2
      exit 1
      ;;
  esac

  built=0
  for type in "${installer_types[@]}"; do
    extra_args=()
    case "$type" in
      dmg)
        extra_args=(--mac-package-name "FAS-Mcp" --mac-app-category "Utility")
        ;;
      pkg)
        extra_args=(--mac-package-name "FAS-Mcp" --mac-app-category "Utility"
          --resource-dir "$SCRIPT_DIR/src/main/resources/jpackage")
        ;;
      deb)
        extra_args=(--linux-package-name fas-mcp --linux-deb-maintainer "FAS" --linux-menu-group "Utility")
        ;;
      rpm)
        extra_args=(--linux-rpm-package-name fas-mcp --linux-menu-group "Utility")
        ;;
      msi|exe)
        extra_args=(--win-dir-chooser --win-menu --win-shortcut)
        ;;
    esac

    echo
    echo "Creating $type installer (this may take a few minutes)..."
    if [[ ${#extra_args[@]} -gt 0 ]]; then
      if run_jpackage "$type" "$INSTALLER_DIST" "${extra_args[@]}"; then
        built=$((built + 1))
      else
        echo "WARNING: $type installer failed; see jpackage output above." >&2
      fi
    else
      if run_jpackage "$type" "$INSTALLER_DIST"; then
        built=$((built + 1))
      else
        echo "WARNING: $type installer failed; see jpackage output above." >&2
      fi
    fi

    if [[ "$type" == "pkg" ]]; then
      pkg_file="$(ls -t "$INSTALLER_DIST"/*.pkg 2>/dev/null | head -1)"
      if [[ -n "$pkg_file" ]]; then
        postprocess_pkg_installer "$pkg_file"
      fi
    fi
  done

  # AppImage is not a jpackage type; it is assembled from the app-image output
  # by scripts/make_appimage.sh when appimagetool is installed.
  if [[ "$os_name" == "Linux" ]]; then
    if command -v appimagetool >/dev/null 2>&1; then
      APPIMAGE_SRC="$SCRIPT_DIR/dist/appimage"
      rm -rf "$APPIMAGE_SRC"
      mkdir -p "$APPIMAGE_SRC"
      echo
      echo "Creating app-image for AppImage packaging..."
      if run_jpackage app-image "$APPIMAGE_SRC"; then
        app_dir=""
        for candidate in "$APPIMAGE_SRC"/*; do
          if [[ -d "$candidate" ]]; then
            app_dir="$candidate"
            break
          fi
        done
        if [[ -n "$app_dir" && -x "$SCRIPT_DIR/scripts/make_appimage.sh" ]]; then
          arch="$(uname -m)"
          "$SCRIPT_DIR/scripts/make_appimage.sh" "$app_dir" "$INSTALLER_DIST/FAS-Mcp-${arch}.AppImage" "$icon_dir/icon.png"
          built=$((built + 1))
        else
          echo "WARNING: app-image output not found; AppImage was not created." >&2
        fi
      else
        echo "WARNING: app-image for AppImage packaging failed." >&2
      fi
    else
      echo "NOTE: appimagetool not found; skipping AppImage. Install appimagetool to enable it." >&2
    fi
  fi

  if [[ "$built" -eq 0 ]]; then
    echo "ERROR: no installer was built." >&2
    exit 1
  fi

  echo
  echo "Installers created in: $INSTALLER_DIST"
  find "$INSTALLER_DIST" -maxdepth 1 -type f -print
fi
