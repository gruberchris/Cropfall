#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# run.sh: Convenient development launcher for Cropfall.
# Builds the client artifact if missing or requested, then runs with optimized JVM flags.
# ==============================================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
APP_JAR="${PROJECT_ROOT}/cropfall-client/target/cropfall-client-0.1.0-SNAPSHOT.jar"

REBUILD=0
GAME_ARGS=()

for arg in "$@"; do
    case "$arg" in
        --build|-b)
            REBUILD=1
            ;;
        --clean)
            echo "=== Cleaning and building Cropfall ==="
            cd "${PROJECT_ROOT}"
            mvn clean package -DskipTests
            REBUILD=0
            ;;
        *)
            GAME_ARGS+=("$arg")
            ;;
    esac
done

if [[ "${REBUILD}" -eq 1 || ! -f "${APP_JAR}" ]]; then
    echo "=== Building Cropfall shaded artifact ==="
    cd "${PROJECT_ROOT}"
    mvn package -DskipTests
fi

if [[ ! -f "${APP_JAR}" ]]; then
    echo "ERROR: Artifact ${APP_JAR} not found after build." >&2
    exit 1
fi

JVM_OPTS=(
    "--enable-native-access=ALL-UNNAMED"
    "-XX:+UseG1GC"
    "-Xms512m"
    "-Xmx2g"
)

# macOS GLFW requirement: event loop must run on the main thread
if [[ "$(uname -s)" == "Darwin" ]]; then
    JVM_OPTS+=("-XstartOnFirstThread")
fi

echo "=== Launching Cropfall ==="
exec java "${JVM_OPTS[@]}" -jar "${APP_JAR}" ${GAME_ARGS[@]+"${GAME_ARGS[@]}"}
