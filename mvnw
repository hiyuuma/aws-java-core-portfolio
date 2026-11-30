#!/bin/sh
set -e

if [ -n "$MAVEN_HOME" ] && [ -x "$MAVEN_HOME/bin/mvn" ]; then
  exec "$MAVEN_HOME/bin/mvn" "$@"
fi

if command -v mvn >/dev/null 2>&1; then
  exec mvn "$@"
fi

WRAPPER_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/.mvn/wrapper"
MAVEN_VERSION="3.9.9"
MAVEN_DIR="$WRAPPER_DIR/apache-maven-$MAVEN_VERSION"
ARCHIVE="$WRAPPER_DIR/apache-maven-$MAVEN_VERSION-bin.tar.gz"
URL="https://archive.apache.org/dist/maven/maven-3/$MAVEN_VERSION/binaries/apache-maven-$MAVEN_VERSION-bin.tar.gz"

if [ ! -x "$MAVEN_DIR/bin/mvn" ]; then
  mkdir -p "$WRAPPER_DIR"
  echo "Maven $MAVEN_VERSION を $WRAPPER_DIR に取得します" >&2
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL "$URL" -o "$ARCHIVE"
  elif command -v wget >/dev/null 2>&1; then
    wget -q "$URL" -O "$ARCHIVE"
  else
    echo "mvn、curl、wget のいずれも見つかりません" >&2
    exit 1
  fi
  tar -xzf "$ARCHIVE" -C "$WRAPPER_DIR"
  rm -f "$ARCHIVE"
fi

exec "$MAVEN_DIR/bin/mvn" "$@"
