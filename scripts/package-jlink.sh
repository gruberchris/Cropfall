#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# package-jlink.sh: Produce a minimal, self-contained JRE runtime + launcher
# for Cropfall using JDK 25 jlink.
# ==============================================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
DIST_DIR="${PROJECT_ROOT}/dist"
RUNTIME_DIR="${DIST_DIR}/runtime"
APP_JAR="${PROJECT_ROOT}/cropfall-client/target/cropfall-client-0.1.0-SNAPSHOT.jar"

echo "=== [1/4] Building cropfall shaded artifact ==="
cd "${PROJECT_ROOT}"
mvn clean package -DskipTests

if [[ ! -f "${APP_JAR}" ]]; then
    echo "ERROR: Artifact ${APP_JAR} not found after maven package." >&2
    exit 1
fi

echo "=== [2/4] Detecting required JDK modules ==="
MODULES=$(jdeps --ignore-missing-deps --print-module-deps "${APP_JAR}" 2>/dev/null || echo "java.base,java.naming,java.sql,jdk.unsupported")
# Add desktop (for native image loaders) and management
EXTRA_MODULES="java.desktop,jdk.management"
ALL_MODULES="${MODULES},${EXTRA_MODULES}"
echo "Required modules: ${ALL_MODULES}"

echo "=== [3/4] Creating minimal JRE with jlink ==="
rm -rf "${DIST_DIR}"
mkdir -p "${DIST_DIR}"

jlink \
    --add-modules "${ALL_MODULES}" \
    --strip-debug \
    --no-header-files \
    --no-man-pages \
    --output "${RUNTIME_DIR}"

cp "${APP_JAR}" "${DIST_DIR}/cropfall-client.jar"

echo "=== [4/4] Generating cross-platform launch scripts ==="

# Unix launch script
cat <<'EOF' > "${DIST_DIR}/cropfall.sh"
#!/usr/bin/env bash
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAVA_BIN="${DIR}/runtime/bin/java"

VM_OPTS=("--enable-native-access=ALL-UNNAMED")

# macOS GLFW requirement: main thread initialization
if [[ "$(uname -s)" == "Darwin" ]]; then
    VM_OPTS+=("-XstartOnFirstThread")
fi

exec "${JAVA_BIN}" "${VM_OPTS[@]}" -jar "${DIR}/cropfall-client.jar" "$@"
EOF
chmod +x "${DIST_DIR}/cropfall.sh"

# Windows batch script
cat <<'EOF' > "${DIST_DIR}/cropfall.bat"
@echo off
set "DIR=%~dp0"
"%DIR%runtime\bin\java.exe" --enable-native-access=ALL-UNNAMED -jar "%DIR%cropfall-client.jar" %*
EOF

echo "Standalone package created at: ${DIST_DIR}"
echo "Test run: ${DIST_DIR}/cropfall.sh --frames 30"
