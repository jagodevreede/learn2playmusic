#!/usr/bin/env bash
# Build a self-contained desktop app with jpackage for the host OS:
#   macOS  -> Learn2PlayMusic.app + DMG
#   Linux  -> Learn2PlayMusic app image + tar.gz
# Build on Windows uses scripts/package-windows.ps1 instead.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

APP_NAME="Learn2PlayMusic"
DISPLAY_NAME="Learn2Play Music"
BUNDLE_ID="com.learn2playmusic.desktop"
# macOS rejects CFBundleVersion values whose first component is 0, and
# jpackage accepts only 1-3 numeric components for the bundle version.
APP_VERSION="${APP_VERSION:-1.0.0}"
# The artifact filename can carry a snapshot suffix (e.g. 1.0.0-SNAPSHOT)
# while the app bundle itself keeps the numeric APP_VERSION.
ARTIFACT_VERSION="${ARTIFACT_VERSION:-$APP_VERSION}"
SKIP_TESTS="${SKIP_TESTS:-0}"
SKIP_ARCHIVE="${SKIP_ARCHIVE:-${SKIP_DMG:-0}}"

OS="$(uname -s)"
ARCH="$(uname -m)"
case "$OS:$ARCH" in
  Darwin:x86_64)
    PLATFORM="osx-x86_64"
    ;;
  Darwin:arm64 | Darwin:aarch64)
    PLATFORM="osx-aarch64"
    ;;
  Linux:x86_64 | Linux:amd64)
    PLATFORM="linux-x86_64"
    ;;
  Linux:aarch64 | Linux:arm64)
    PLATFORM="linux-aarch64"
    ;;
  *)
    echo "error: unsupported platform '$OS $ARCH' (supported: macOS x86_64/aarch64, Linux x86_64/aarch64)." >&2
    exit 1
    ;;
esac

for tool in mvn java jpackage jar tar; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "error: '$tool' is required (use JDK 23+, which includes jpackage)." >&2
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

JPACKAGE_ARGS=(
  --type app-image
  --name "$APP_NAME"
  --app-version "$APP_VERSION"
  --vendor "Learn2Play Music"
  --description "Saxophone practice with MusicXML sheet music"
  --copyright "Copyright 2026 Learn2Play Music"
  --input "$INPUT_DIR"
  --main-jar "desktop-${DESKTOP_VERSION}.jar"
  --main-class com.learn2playmusic.desktop.Main
  --dest "$OUT_DIR"
  --module-path "$MODULES_DIR"
  --add-modules javafx.controls,javafx.swing,java.desktop,java.logging,java.prefs,java.xml,java.naming,jdk.unsupported
  --java-options "--enable-native-access=ALL-UNNAMED,javafx.graphics"
)
if [[ "$OS" == "Darwin" ]]; then
  JPACKAGE_ARGS+=(
    --mac-package-identifier "$BUNDLE_ID"
    --mac-package-name "$DISPLAY_NAME"
    --mac-app-category education
    --resource-dir "$RESOURCE_DIR"
  )
fi

echo "Building $APP_NAME app image for $PLATFORM..."
jpackage "${JPACKAGE_ARGS[@]}"

if [[ "$OS" == "Darwin" ]]; then
  APP_IMAGE="$OUT_DIR/$APP_NAME.app"
else
  APP_IMAGE="$OUT_DIR/$APP_NAME"
fi
echo "App image: $APP_IMAGE"

if [[ "$SKIP_ARCHIVE" != "1" ]]; then
  if [[ "$OS" == "Darwin" ]]; then
    echo "Building DMG..."
    jpackage \
      --type dmg \
      --app-image "$APP_IMAGE" \
      --name "$APP_NAME" \
      --app-version "$APP_VERSION" \
      --dest "$OUT_DIR" \
      --mac-package-identifier "$BUNDLE_ID" \
      --mac-package-name "$DISPLAY_NAME"
    BUILT_ARCHIVE="$OUT_DIR/$APP_NAME-${APP_VERSION}.dmg"
    ARCHIVE="$OUT_DIR/$APP_NAME-${PLATFORM}-${ARTIFACT_VERSION}.dmg"
    mv "$BUILT_ARCHIVE" "$ARCHIVE"
  else
    echo "Building Linux archive..."
    ARCHIVE="$OUT_DIR/$APP_NAME-${PLATFORM}-${ARTIFACT_VERSION}.tar.gz"
    tar -C "$OUT_DIR" -czf "$ARCHIVE" "$APP_NAME"
  fi
  echo "Artifact: $ARCHIVE"
fi
