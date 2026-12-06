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

# JDK 23+ prints terminally-deprecation warnings for LWJGL's use of
# sun.misc.Unsafe::objectFieldOffset (MemoryBackendUnsafeLegacy). Silence them;
# the flag does not exist on older JVMs, so probe the major version first.
java_major="$(java -version 2>&1 | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/' || true)"
if [[ "${java_major}" =~ ^[0-9]+$ ]] && (( java_major >= 23 )); then
    JVM_OPTS+=("--sun-misc-unsafe-memory-access=allow")
fi

# macOS GLFW requirement: event loop must run on the main thread
if [[ "$(uname -s)" == "Darwin" ]]; then
    JVM_OPTS+=("-XstartOnFirstThread")

    # Homebrew installs Vulkan's loader outside default search paths, so LWJGL
    # fails with UnsatisfiedLinkError for libvulkan.1.dylib. We pass the dir via
    # -Djava.library.path (a JVM arg) because macOS SIP strips DYLD_* env vars
    # from children of protected binaries like Terminal.app, so exporting
    # DYLD_FALLBACK_LIBRARY_PATH never reaches java in a normal user session.
    for vulkan_dir in /opt/homebrew/lib /usr/local/lib; do
        if [[ -f "${vulkan_dir}/libvulkan.1.dylib" ]]; then
            JVM_OPTS+=("-Djava.library.path=${vulkan_dir}")
            break
        fi
    done
fi

echo "=== Launching Cropfall ==="
exec java "${JVM_OPTS[@]}" -jar "${APP_JAR}" ${GAME_ARGS[@]+"${GAME_ARGS[@]}"}
