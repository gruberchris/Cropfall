# Cropfall — Full-3D Farming Game (Java 25 LTS + LWJGL 3.4.3 + Vulkan)

Single-player now, server-ready sim. Low-poly 3D farm: plow → plant → water → harvest, coins/XP/levels, wither, atomic saves.

## Quickstart

Run directly using the launcher script (auto-builds if needed):
```sh
./scripts/run.sh
# or with flags: ./scripts/run.sh --frames=300
```

Or build and run manually:
```sh
mvn clean verify
java -XX:+UseG1GC -Xms1g -Xmx1g -jar cropfall-client/target/cropfall-client-*.jar
# macOS: add -XstartOnFirstThread
```

Saves: `~/.cropfall/cropfall.save.json` (+ `.bak`). Automatically migrates legacy `~/.farmville-clone/farm.save.json` if found.

## Controls

| Input | Action |
|---|---|
| Click plot | Select + apply current tool |
| `1`–`5` | Plow / plant wheat / plant carrot / plant pumpkin / harvest |
| `C` | Cycle seed crop |
| `Tab` / `Space` | Cycle selection / smart-act (plow→plant→water→harvest) |
| `H` | Harvest all ready |
| `S` | Open/close market sell panel (sell produce at market price) |
| `E` | Buy the next land ring (expanding cost; farm grows up to 64×64) |
| Arrows / `+` `-` / `R` | Orbit / zoom / reset camera |
| `Esc` | Quit (saves on exit; autosave every 30 s on background thread) |

## Layout

- `cropfall-common/` — pure-Java headless sim (`FarmState` 20 Hz tick + land expansion, `CropType`, `SaveData` v2 with moisture/inventory, atomic `FarmSave`, soak & torture tests). No LWJGL.
- `cropfall-client/` — GLFW `NO_API` + full Vulkan renderer (swapchain, depth, directional day/night lighting, push constants, fixed host-visible mesh buffers, 2-frames-in-flight), procedural 3D crops, orbit `Camera`, `FarmMeshBuilder`, procedural 2D in-game vector HUD (`HudBuilder`), juice & particle effects (`EffectManager`), `SoundManager` (OpenAL, silent fallback).
- `cropfall-server/` — Authoritative game server session logic and NetTank-style ASCII protocol codec (`FarmSession`, `ProtocolCodec`, `FarmMessage`).
- `scripts/` — Automated distribution packaging (`package-jlink.sh`, `package-jpackage.sh`).
- `docs/` — Architecture and packaging documentation (`docs/packaging.md`).

## Packaging & Distribution

Minimal self-contained JRE distribution (via `jlink`):
```sh
./scripts/package-jlink.sh
./dist/cropfall.sh
```

Native OS desktop application bundle (via `jpackage`):
```sh
./scripts/package-jpackage.sh
./dist/app/Cropfall/bin/Cropfall
```
See [docs/packaging.md](file:///home/chris/Projects/JavaProjects/Cropfall/docs/packaging.md) for full details.

## Vulkan notes

- One Vulkan renderer behind a game-owned `Renderer` interface (OpenGL fallback stays possible).
- Extensions: surface extensions + `VK_KHR_portability_enumeration` where present (MoltenVK path);
  device `VK_KHR_portability_subset` enabled when advertised. No validation layers wired —
  use external `VK_LOADER_LAYERS_ENABLE=VK_LAYER_KHRONOS_validation` with a LunarG SDK install.
- Shaders compile at startup via shaderc (GLSL→SPIR-V, Vulkan 1.3 target). No build-time `glslc` needed.
- Dual-pipeline rendering: 3D scene (perspective with depth test & directional sun lighting) + 2D HUD (orthographic overlay with depth test disabled).
- Mailbox present mode preferred, FIFO fallback.
- Allocator: LWJGL default (mimalloc since 3.4.2); per-frame scratch uses `MemoryStack`;
  device-extension queries use heap allocs (RADV exposes 100+ extensions — blows the 64 KiB stack).
- shaderc note: use the `CharSequence` `shaderc_compile_into_spv` overload; the `ByteBuffer`
  overload mis-compiles identical source (spurious EOF parse error in 3.4.3's bundled shaderc).

## Verification (2026-09-06, RADV RENOIR + llvmpipe)

- `mvn clean verify`: 29 unit tests green across all modules (sim, soak 20k ticks, determinism, corrupt saves, atomic crash tolerance, 3D mesh generator, shaders, camera picking, HUD builder, protocol codec, authoritative session).
- Full 3D rendering + 2D HUD verified via screenshot capture: zero Vulkan errors, 800+ FPS, clean shutdown, save-on-exit + autosave logged.
- Minimal custom runtime verified: 88MB JRE runs standalone without system Java.
- Native application bundle verified: standalone executable launches and exits with zero errors.
