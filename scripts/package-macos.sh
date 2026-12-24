#!/usr/bin/env bash
# Build a self-contained macOS application image and DMG with jpackage.
# Run on macOS with JDK 21+ (which includes jpackage); the app is built for
# the host architecture (Intel Mac -> x86_64, Apple Silicon -> aarch64).
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

APP_NAME="Learn2PlayMusic"
DISPLAY_NAME="Learn2Play Music"
BUNDLE_ID="com.learn2playmusic.desktop"
# macOS rejects CFBundleVersion values whose first component is 0, and
# jpackage accepts only 1-3 numeric components for the bundle version.
APP_VERSION="${APP_VERSION:-1.0.0}"
# The DMG filename can carry a snapshot suffix (e.g. 1.0.0-SNAPSHOT) while
# the bundle itself keeps the numeric APP_VERSION.
ARTIFACT_VERSION="${ARTIFACT_VERSION:-$APP_VERSION}"
SKIP_TESTS="${SKIP_TESTS:-0}"
SKIP_DMG="${SKIP_DMG:-0}"

if [[ "$(uname -s)" != "Darwin" ]]; then
  echo "error: this script builds the macOS app and must be run on macOS." >&2
  exit 1
fi
for tool in mvn java jpackage jar; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "error: '$tool' is required (use JDK 21+, which includes jpackage)." >&2
    exit 1
  fi
done

OUT_DIR="$ROOT_DIR/target/package"
INPUT_DIR="$OUT_DIR/input"
MODULES_DIR="$OUT_DIR/javafx-modules"
RESOURCE_DIR="$ROOT_DIR/packaging/macos"

DESKTOP_VERSION="$(mvn -q -pl desktop help:evaluate -Dexpression=project.version -DforceStdout)"
CORE_VERSION="$(mvn -q -pl core help:evaluate -Dexpression=project.version -DforceStdout)"

rm -rf "$OUT_DIR"
mkdir -p "$INPUT_DIR" "$MODULES_DIR"

MVN_ARGS=(
  -q -pl desktop -am package dependency:copy-dependencies
  "-DincludeScope=runtime"
  "-DoutputDirectory=$INPUT_DIR"
)
if [[ "$SKIP_TESTS" == "1" ]]; then
  MVN_ARGS+=(-DskipTests)
fi
echo "Building jars and collecting runtime dependencies..."
mvn "${MVN_ARGS[@]}"

cp "$ROOT_DIR/core/target/core-${CORE_VERSION}.jar" "$INPUT_DIR/"
cp "$ROOT_DIR/desktop/target/desktop-${DESKTOP_VERSION}.jar" "$INPUT_DIR/"

# Maven resolves both each JavaFX module jar and an empty classifier-less
# placeholder. Put the real modular jars on the runtime image's module path
# and keep JavaFX off the application classpath.
shopt -s nullglob
for jar in "$INPUT_DIR"/javafx-*.jar; do
  if jar tf "$jar" | grep -qx 'module-info.class'; then
    mv "$jar" "$MODULES_DIR/"
  else
    rm -f "$jar"
  fi
done
shopt -u nullglob
if ! compgen -G "$MODULES_DIR/javafx-*.jar" >/dev/null; then
  echo "error: no modular JavaFX jars found among Maven dependencies." >&2
  exit 1
fi

echo "Building $APP_NAME.app for $(uname -m)..."
jpackage \
  --type app-image \
  --name "$APP_NAME" \
  --app-version "$APP_VERSION" \
  --vendor "Learn2Play Music" \
  --description "Saxophone practice with MusicXML sheet music" \
  --copyright "Copyright 2026 Learn2Play Music" \
  --input "$INPUT_DIR" \
  --main-jar "desktop-${DESKTOP_VERSION}.jar" \
  --main-class com.learn2playmusic.desktop.Main \
  --dest "$OUT_DIR" \
  --module-path "$MODULES_DIR" \
  --add-modules javafx.controls,javafx.swing,java.desktop,java.logging,java.prefs,java.xml,java.naming,jdk.unsupported \
  --java-options "--enable-native-access=ALL-UNNAMED,javafx.graphics" \
  --mac-package-identifier "$BUNDLE_ID" \
  --mac-package-name "$DISPLAY_NAME" \
  --mac-app-category education \
  --resource-dir "$RESOURCE_DIR"

echo "App bundle: $OUT_DIR/$APP_NAME.app"

if [[ "$SKIP_DMG" != "1" ]]; then
  echo "Building DMG..."
  jpackage \
    --type dmg \
    --app-image "$OUT_DIR/$APP_NAME.app" \
    --name "$APP_NAME" \
    --app-version "$APP_VERSION" \
    --dest "$OUT_DIR" \
    --mac-package-identifier "$BUNDLE_ID" \
    --mac-package-name "$DISPLAY_NAME"
  BUILT_DMG="$OUT_DIR/$APP_NAME-${APP_VERSION}.dmg"
  DMG_PATH="$OUT_DIR/$APP_NAME-${ARTIFACT_VERSION}.dmg"
  if [[ "$BUILT_DMG" != "$DMG_PATH" ]]; then
    mv "$BUILT_DMG" "$DMG_PATH"
  fi
  echo "DMG: $DMG_PATH"
fi
