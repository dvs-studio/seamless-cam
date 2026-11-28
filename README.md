# Seamless Texture Studio

**Seamless Texture Studio** is a native Android graphics-production application built with Kotlin, Jetpack Compose, CameraX, and OpenGL ES 2.0. It enables 3D artists and game developers to photograph physical surfaces or import existing photos, inspect live repeating tile patterns, eliminate wrap seams, author five PBR material maps with an interactive 3D preview, persist projects locally, and export complete ZIP material packages.

## Core Workspaces

1. **Capture (Default)**: Live CameraX rear-camera feed processed directly on OpenGL ES 2.0 into a `3 × 3` tiled preview (central tile ~70% visual emphasis, subdued outer tiles). Supports 7 aspect ratios (`1:1` default through `9:16`), camera settings, Pause/Resume, expanded `3×3`–`13×13` Seamless Inspection mode with instant `3×3` restoration, and full-resolution `ImageCapture`.
2. **Edit**: Photo Picker & Storage Access Framework import with non-destructive cropping, zoom/pan, `3 × 3` crop preview, and shared seamless & inspection tooling.
3. **PBR Studio**: Interactive OpenGL ES 2.0 3D viewer (`Cube`, `Sphere`, `Plane`) using Cook-Torrance GGX, Schlick Fresnel, studio IBL, tangent-space normal mapping, and steep Parallax Occlusion Mapping (POM). Features an adaptive 4-panel accordion layout (mobile portrait grid vs. tablet/landscape 4-corner workstation), dedicated 2D map editing, individual PNG exports, and full ZIP + `material-settings.json` export.
4. **Projects**: Local project repository storing recent materials, source textures, crop geometry, locked random seeds, and PBR settings for reopening across sessions.

## Build & CI

- **Min SDK**: API 24
- **Compile / Target SDK**: API 36
- **Toolchain**: Java 17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10
- **Automated CI**: `.github/workflows/android.yml` requests `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`, and `bundleRelease`.

**Current verification status:** Android CI run #1 failed at `:app:compileDebugKotlin` due to an out-of-range hexadecimal `Long` literal in `TileableNoise.hash01()`. The signed `HASH_COORDINATE_MULTIPLIER` fix has now been applied to `TileableNoise.kt` and is awaiting verification in the next GitHub Actions CI run. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the compiler output and verification checklist. Read [AGENTS.md](AGENTS.md) before using an AI coding agent, and see [BUILD_AND_RELEASE.md](BUILD_AND_RELEASE.md) and [DEVELOPMENT.md](DEVELOPMENT.md) for build and handover instructions.
