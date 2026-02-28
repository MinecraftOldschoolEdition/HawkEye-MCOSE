#!/usr/bin/env sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PLUGINS_DIR="${HOME}/Developer/server/plugins"

GRADLEW="${SCRIPT_DIR}/gradlew"
MAVEN_JAR="${SCRIPT_DIR}/target/HawkEye.jar"
GRADLE_JAR="${SCRIPT_DIR}/build/libs/HawkEye.jar"
TARGET_JAR=""

if [ -x "$GRADLEW" ]; then
    echo "Building HawkEye with Gradle wrapper..."
    (cd "$SCRIPT_DIR" && "$GRADLEW" --no-daemon clean jar)

    if [ -f "$GRADLE_JAR" ]; then
        TARGET_JAR="$GRADLE_JAR"
    else
        echo "Error: expected plugin jar was not found at ${GRADLE_JAR}." >&2
        exit 1
    fi
else
    if ! command -v mvn >/dev/null 2>&1; then
        echo "Error: neither Gradle wrapper nor mvn is available in PATH." >&2
        exit 1
    fi

    echo "Gradle wrapper not found, building HawkEye with Maven fallback..."
    (cd "$SCRIPT_DIR" && mvn -DskipTests package)

    if [ -f "$MAVEN_JAR" ]; then
        TARGET_JAR="$MAVEN_JAR"
    else
        echo "Error: expected plugin jar was not found at ${MAVEN_JAR}." >&2
        exit 1
    fi
fi

mkdir -p "$PLUGINS_DIR"
cp -f "$TARGET_JAR" "$PLUGINS_DIR/"

echo "Copied $(basename "$TARGET_JAR") to ${PLUGINS_DIR}"
