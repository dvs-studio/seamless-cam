# Seamless Texture Studio

**Seamless Texture Studio** is a native Android graphics-production application built with Kotlin, Jetpack Compose, CameraX, and OpenGL ES 2.0. It enables 3D artists and game developers to photograph physical surfaces or import photos, inspect repeating tile patterns, eliminate wrap seams, author five PBR material maps with an interactive 3D preview, persist projects locally, and export complete ZIP material packages.

## Core workspaces

1. **Capture:** Live CameraX feed with 3×3 tiled preview, configurable border/tile controls, X/Y mirror, non-destructive scale/rotate/pan transform, aspect ratios, pause/resume, aspect-aware 3×3–13×13 inspection, and two-step full-resolution capture review.
2. **Edit:** Unrestricted Photo Picker / SAF `*/*` multi-image import (single-open temp spooling + `ImageDecoder`/`BitmapFactory` + EXIF normalization regardless of filename/extension/MIME), shared non-destructive transform & crop, clear `Source → Crop → Seamless → PBR` status tracking, GLSL estimate vs. canonical CPU preview separation, and canonical CPU readiness gating.
3. **PBR Studio:** OpenGL ES 2.0 Cube/Sphere/Plane viewer using GGX, Schlick Fresnel, studio lighting, horizon-attenuated Steep POM, 360° trackball orbit, 1×–4× UV tiling, lower-bottom-center Lightbox controls (`Fit`/`1:1` + pinch zoom), narrow-screen quick selector, Generating/Stale/Current revision indicators, five PBR map generators, interactive zoomable 3×3 pre-tile QA (`Adjust`/`Regenerate` per map), and ZIP/PNG export.
4. **Projects:** Startup Resume/Discard WIP decision, atomic local WIP recovery (`WipManifest` + `AtomicFileStore`), searchable/sortable project library with confirmation dialogs, preserving source textures, transforms, crop geometry, random seeds, and PBR settings.

## Android build

- Minimum SDK: API 24
- Compile / Target SDK: API 36
- Toolchain: Java 17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10
- CI: `.github/workflows/android.yml` runs JVM tests, lint, debug/release APK builds, release AAB packaging, APK signature checks, and artifact upload.

## Current CI status — 2026-11-30

**CI status: Pending fresh GitHub Actions verification for the latest UI/WIP/QA source updates**

- **Latest verified CI baseline:** [Android CI Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143) passed on commit `a33ab4ffe022c72115ee5e5a823c7269a4822391` with 34 JVM tests (`test01`–`test34`), lint, debug/release APKs, release AAB, `apksigner verify`, and diagnostics artifact upload. That run verifies its exact commit only and does **not** verify subsequent source changes.
- **New source updates (pending fresh Android CI):** Executed the UI/state audit upgrades across `PauseInspectState`/`StudioViewModel` (aspect-aware `resetView`, startup WIP `Resume WIP` / `Discard WIP` flow without starter clobbering, revision/stale/`generatingMaps` tracking), `EditScreen` (stage progression bar, `GLSL 3×3 ESTIMATE` vs `CANONICAL CPU` clarity, readiness gating), `PbrScreen` (`usableCenterWidth` workstation breakpoint, narrow portrait quick-map strip, Lightbox `Fit`/`1:1`, per-axis QA metrics, zoomable 3×3 QA atlas inspector & per-map `Adjust`/`Regenerate`), `ProjectsScreen` (Active WIP banner, search/sort, delete/discard confirmation), `MainActivity` (startup WIP dialog & scrollable tab bar), plus pure-JVM regression tests `test35`–`test36` (**36 tests total**).
- Full chronological history of every user request and design decision is recorded in [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md). For AI coding agents, see [AGENTS.md](AGENTS.md), [AI_STUDIO_HANDOFF.md](AI_STUDIO_HANDOFF.md), [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md), and [BUILD_AND_RELEASE.md](BUILD_AND_RELEASE.md).

