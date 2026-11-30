# Seamless Texture Studio

**Seamless Texture Studio** is a native Android graphics-production application built with Kotlin, Jetpack Compose, CameraX, and OpenGL ES 2.0. It enables 3D artists and game developers to photograph physical surfaces or import photos, inspect repeating tile patterns, eliminate wrap seams, author five PBR material maps with an interactive 3D preview, persist projects locally, and export complete ZIP material packages.

## Core workspaces

1. **Capture:** Live CameraX feed with 3×3 tiled preview, configurable border/tile controls, X/Y mirror, non-destructive scale/rotate/pan transform, aspect ratios, pause/resume, 3×3–13×13 inspection, and two-step full-resolution capture review.
2. **Edit:** Unrestricted Photo Picker / SAF `*/*` multi-image import (single-open temp spooling + `ImageDecoder`/`BitmapFactory` + EXIF normalization regardless of filename/extension/MIME), shared non-destructive transform & crop, and canonical CPU seamless preview.
3. **PBR Studio:** OpenGL ES 2.0 Cube/Sphere/Plane viewer using GGX, Schlick Fresnel, studio lighting, horizon-attenuated Steep POM, 360° trackball orbit, 1×–4× UV tiling, lower-bottom-center Lightbox controls, five PBR map generators, 3×3 pre-tile QA, and ZIP/PNG export.
4. **Projects:** Atomic local WIP recovery (`WipManifest` + `AtomicFileStore`) and saved project library preserving source textures, transforms, crop geometry, random seeds, and PBR settings.

## Android build

- Minimum SDK: API 24
- Compile / Target SDK: API 36
- Toolchain: Java 17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10
- CI: `.github/workflows/android.yml` runs JVM tests, lint, debug/release APK builds, release AAB packaging, APK signature checks, and artifact upload.

## Current CI status — 2026-11-30

**CI status: Pending fresh GitHub Actions verification (not CI-green on the latest commit)**

- **Historical green baseline:** Android CI run #12 passed on commit `0fd4a10ecfc6b7c1803454ecabc897b988f5811b` with the earlier 20-test suite ([run #12](https://github.com/dvs-studio/seamless-cam/actions/runs/46263774930)). That historical run does **not** verify subsequent source changes.
- **Latest implemented work (pending Android CI):** Fixed CI #17 `test22` seam/signed-gradient QA regression, implemented shared Capture & Edit non-destructive transforms (`ImageTransformEngine`), applied the supplied Stonehenge "S" app logo, added aspect-preserving GLES2 uploads & Pause/Inspect zoom-out coverage, and completed **unrestricted multi-format Edit image decoding** (`test34`, 34 pure-JVM tests total).
- Full chronological history of every user request and design decision is recorded in [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md). For AI coding agents, see [AGENTS.md](AGENTS.md), [AI_STUDIO_HANDOFF.md](AI_STUDIO_HANDOFF.md), [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md), and [BUILD_AND_RELEASE.md](BUILD_AND_RELEASE.md).

