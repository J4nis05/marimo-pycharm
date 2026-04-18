#!/bin/sh
set -e

APP_HOME=$(cd "$(dirname "$0")" >/dev/null 2>&1 && pwd -P)
GRADLE_VERSION=9.2.1
DIST_URL=https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip
GRADLE_HOME_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}"
DIST_DIR="${GRADLE_HOME_DIR}/wrapper/dists/gradle-${GRADLE_VERSION}-bin"
ZIP_FILE="$DIST_DIR/gradle-${GRADLE_VERSION}-bin.zip"
GRADLE_BIN="$DIST_DIR/gradle-${GRADLE_VERSION}/bin/gradle"
JDK_DIR="${GRADLE_HOME_DIR}/jdks/temurin-21-codex"
JDK_TAR="$JDK_DIR/temurin-21.tar.gz"

if ! command -v javac >/dev/null 2>&1 && [ ! -x "${JAVA_HOME:-}/bin/javac" ]; then
  mkdir -p "$JDK_DIR"
  if [ ! -x "$JDK_DIR/bin/javac" ]; then
    if [ ! -f "$JDK_TAR" ]; then
      curl -fsSL -o "$JDK_TAR" "https://api.adoptium.net/v3/binary/latest/21/ga/linux/x64/jdk/hotspot/normal/eclipse"
    fi
    tar -xzf "$JDK_TAR" -C "$JDK_DIR" --strip-components=1
  fi
  export JAVA_HOME="$JDK_DIR"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

if [ ! -x "$GRADLE_BIN" ]; then
  mkdir -p "$DIST_DIR"
  if [ ! -f "$ZIP_FILE" ]; then
    curl -fsSL -o "$ZIP_FILE" "$DIST_URL"
  fi
  unzip -q -o "$ZIP_FILE" -d "$DIST_DIR"
fi

exec "$GRADLE_BIN" "$@"
