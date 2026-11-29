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

**CI status: PASSED**

Android CI run #12 passed on commit `0fd4a10ecfc6b7c1803454ecabc897b988f5811b`. The 20-test JVM suite, lint, debug/release APK builds, release AAB, both APK signature checks, and artifact upload all completed successfully. See [run #12](https://github.com/dvs-studio/seamless-cam/actions/runs/46263774930) and [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md). CI used an ephemeral test certificate; production signing and physical-device testing remain separate checks.

For AI coding agents, start with [AGENTS.md](AGENTS.md) and follow [AI_STUDIO_HANDOFF.md](AI_STUDIO_HANDOFF.md) for the repository access and task handoff procedure. See [BUILD_AND_RELEASE.md](BUILD_AND_RELEASE.md) for reproducible validation.


## Current repair handoff

The next priority is the logo that the user supplied, robust phone-gallery import, persistent active-image WIP, paused inspection zoom-out, final-preview/PBR seam parity, responsive 2D/3D previews and PBR pre-tiling. The current GL uploader also stretches non-square textures.

The source audit, file-by-file recommendations, implementation sequence, regression tests and Android build constraints are in [RECOVERY_AND_REPAIR_PLAN.md](docs/RECOVERY_AND_REPAIR_PLAN.md). These are outstanding recommendations, not completed source fixes.
