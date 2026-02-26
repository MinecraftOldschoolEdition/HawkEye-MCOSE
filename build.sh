#!/usr/bin/env sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PLUGINS_DIR="${HOME}/Developer/server/plugins"
TARGET_JAR="${SCRIPT_DIR}/target/HawkEye.jar"

if ! command -v mvn >/dev/null 2>&1; then
    echo "Error: mvn is not available in PATH." >&2
    exit 1
fi

echo "Building HawkEye..."
(cd "$SCRIPT_DIR" && mvn -DskipTests package)

if [ ! -f "$TARGET_JAR" ]; then
    echo "Error: expected plugin jar was not found at ${TARGET_JAR}." >&2
    exit 1
fi

mkdir -p "$PLUGINS_DIR"
cp -f "$TARGET_JAR" "$PLUGINS_DIR/"

echo "Copied $(basename "$TARGET_JAR") to ${PLUGINS_DIR}"
