# Seamless Texture Studio

**Seamless Texture Studio** is a native Android graphics-production application built with Kotlin, Jetpack Compose, CameraX, and OpenGL ES 2.0. It enables 3D artists and game developers to photograph physical surfaces or import photos, inspect repeating tile patterns, eliminate wrap seams, author five PBR material maps with an interactive 3D preview, persist projects locally, and export complete ZIP material packages.

## Core workspaces

1. **Capture:** Live CameraX feed with 3×3 tiled preview, aspect ratios, camera settings, pause/resume, 3×3–13×13 inspection, and full-resolution capture.
2. **Edit:** Photo Picker / SAF import with non-destructive crop, zoom, pan, and shared seamless tooling.
3. **PBR Studio:** OpenGL ES 2.0 Cube/Sphere/Plane viewer using GGX, Schlick Fresnel, studio lighting, tangent-space normals, and POM; five PBR map generators and export.
4. **Projects:** Local project storage for source textures, crop geometry, random seeds, and PBR settings.

## Android build

- Minimum SDK: API 24
- Compile / Target SDK: API 36
- Toolchain: Java 17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10
- CI: `.github/workflows/android.yml` runs JVM tests, lint, debug/release APK builds, release AAB packaging, APK signature checks, and artifact upload.

## Current CI status — 2026-11-29

The earlier Kotlin `Long` literal compile failure is fixed, and run #9 passed the previous 15-test suite. A later feature-upgrade run #10 compiled both Kotlin variants but exposed a Level 5 seam-blending regression in one of 19 tests. The processing correction and a two-axis Level 5 regression test are committed; the new CI run is pending. Do not treat the latest app build as release verified until all tests, lint, APK/AAB packaging, signing checks, and artifact checks pass.

See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md), [BUILD_AND_RELEASE.md](BUILD_AND_RELEASE.md), and [AGENTS.md](AGENTS.md).
