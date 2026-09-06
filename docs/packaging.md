# Distribution & Packaging Guide

This document explains how to build, package, and distribute **Cropfall** as a standalone application using **JDK 25** (`jlink` and `jpackage`).

---

## 1. Overview

Cropfall is engineered with a modular Java architecture:
- **`cropfall-common`**: Pure headless simulation model and atomic persistence engine. Zero graphics or windowing dependencies.
- **`cropfall-client`**: High-performance Vulkan 3D renderer, OpenAL audio, 2D procedural vector HUD, and GLFW input handling.
- **`cropfall-server`**: Authoritative game session logic and NetTank-style ASCII protocol codec.

The build system creates both lightweight standalone JRE bundles (via `jlink`) and native OS application packages (via `jpackage`).

---

## 2. Prerequisites

- **Java Development Kit 25 (LTS)** with `--release 25` support.
- **Apache Maven 3.8+**
- **Vulkan 1.1+ GPU Drivers** (RADV / AMD, NVIDIA, Intel, or `llvmpipe` software rasterizer).
- **ALSA / PulseAudio / PipeWire** (for OpenAL audio).

---

## 3. Packaging with `jlink` (Minimal Custom JRE)

`jlink` strips away unused JDK modules, reducing the Java runtime size from ~300MB+ to under **90MB**.

### Running the Packager:
```bash
./scripts/package-jlink.sh
```

### What this produces:
- `dist/runtime/`: Tailored minimal JRE containing only required modules:
  - `java.base`
  - `java.naming`
  - `java.sql`
  - `java.desktop`
  - `jdk.management`
  - `jdk.unsupported` (required for LWJGL `sun.misc.Unsafe` memory management)
- `dist/cropfall-client.jar`: Shaded uber-jar with all LWJGL 3.4.3 native binaries.
- `dist/cropfall.sh`: Linux/macOS executable launcher script.
- `dist/cropfall.bat`: Windows launcher script.

### Launching:
```bash
./dist/cropfall.sh
```
To run a headless smoke test:
```bash
./dist/cropfall.sh --frames 60
```

---

## 4. Packaging with `jpackage` (Native OS Bundle)

`jpackage` bundles the custom `jlink` JRE and application JAR into an OS-native desktop application directory or installer.

### Running the Packager:
```bash
./scripts/package-jpackage.sh
```

### What this produces:
- `dist/app/Cropfall/`: Native application directory containing:
  - `bin/Cropfall`: Native launcher executable.
  - `lib/`: Shaded application jar and custom runtime image.

### Launching:
```bash
./dist/app/Cropfall/bin/Cropfall
```

---

## 5. Platform Considerations

### Linux
- `--enable-native-access=ALL-UNNAMED` is automatically passed to the JVM to permit LWJGL FFM / JNI native bindings without warnings.
- Vulkan dynamic loader (`libvulkan.so.1`) is discovered from system library paths.

### macOS
- GLFW on macOS requires the window event loop to run on the main thread.
- Both launcher scripts automatically inject `-XstartOnFirstThread` when running under Darwin (`uname -s == Darwin`).

### Windows
- `dist/cropfall.bat` passes required native access flags to `runtime\bin\java.exe`.
- Direct3D 12 via Vulkan compatibility / native Vulkan driver supported.
