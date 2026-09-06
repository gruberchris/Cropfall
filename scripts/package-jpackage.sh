#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# package-jpackage.sh: Build a native OS application bundle with bundled runtime
# using JDK 25 jpackage.
# ==============================================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
DIST_DIR="${PROJECT_ROOT}/dist"
APP_DIR="${DIST_DIR}/app"
INSTALLER_DIR="${DIST_DIR}/installer"

# Ensure jlink runtime is built
if [[ ! -d "${DIST_DIR}/runtime" || ! -f "${DIST_DIR}/cropfall-client.jar" ]]; then
    echo "=== Running package-jlink.sh first to produce base runtime ==="
    "${SCRIPT_DIR}/package-jlink.sh"
fi

echo "=== [1/2] Creating native desktop app-image with jpackage ==="
rm -rf "${APP_DIR}" "${INSTALLER_DIR}"
mkdir -p "${APP_DIR}" "${INSTALLER_DIR}"

# Prepare input jar directory
JAR_INPUT_DIR="${DIST_DIR}/input-jars"
rm -rf "${JAR_INPUT_DIR}"
mkdir -p "${JAR_INPUT_DIR}"
cp "${DIST_DIR}/cropfall-client.jar" "${JAR_INPUT_DIR}/"

JPACKAGE_JVM_OPTS=("--java-options" "--enable-native-access=ALL-UNNAMED")
if [[ "$(uname -s)" == "Darwin" ]]; then
    JPACKAGE_JVM_OPTS+=("--java-options" "-XstartOnFirstThread")
fi

jpackage \
    --type app-image \
    --name "Cropfall" \
    --app-version "0.1.0" \
    --vendor "Chris Gruber" \
    --input "${JAR_INPUT_DIR}" \
    --main-jar "cropfall-client.jar" \
    --main-class "org.chrisgruber.cropfall.client.main.ClientMain" \
    --runtime-image "${DIST_DIR}/runtime" \
    --dest "${APP_DIR}" \
    "${JPACKAGE_JVM_OPTS[@]}"

echo "=== [2/2] Native app image generated successfully ==="
echo "App binary: ${APP_DIR}/Cropfall/bin/Cropfall"
echo "Test run: ${APP_DIR}/Cropfall/bin/Cropfall --frames 30"
