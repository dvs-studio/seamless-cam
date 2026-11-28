# Changelog

## [Unreleased]

### Fixed (Pending CI Verification)
- Replaced the out-of-range x-coordinate hexadecimal `Long` literal (`0x9E3779B97F4A7C15L`) in `TileableNoise.hash01()` with `private const val HASH_COORDINATE_MULTIPLIER = -7046029254386353131L`, preserving the exact 64-bit hash pattern.
- Updated handover and diagnostic documentation to record the applied source fix while keeping CI status unverified until the next workflow run passes.

## [1.0.0] - 2026-11-26

### Added
- Native Android Studio project targeting compile/target SDK 36 and minimum SDK 24 with Gradle 8.13 wrapper.
- Capture workspace with CameraX `Preview` + `ImageCapture`, live `3 × 3` OpenGL ES 2.0 tiled preview, 7 aspect ratios (`1:1` default), settings dialog, countdown, and dedicated shutter.
- Pause & Seamless Inspection mode (`3×3` through `13×13` repetitions on a single frozen texture, pinch/button zoom, pan, instant `3×3` restoration, and full-res `Use Frame`).
- Shared hybrid GPU/CPU Seamless Transformation Engine (periodic curl, tileable FBM noise, seed lock, before/after split, and Seam Blend Levels `0–5`).
- Edit workspace with Android Photo Picker, SAF fallback, and non-destructive crop & resize stage.
- PBR Material Studio with adaptive 4-panel mobile portrait and 4-corner tablet/foldable layouts, dedicated 2D map editors, interactive GGX + POM 3D viewer (`Cube`, `Sphere`, `Plane`), and all five PBR map generators.
- Local project repository (`Projects` tab) for saving and reopening materials across sessions.
- Individual PNG/JPEG map export and complete ZIP material package export (`material-settings.json` + all 5 maps + optional source/preview).
- 15 automated JVM QA unit tests and `.github/workflows/android.yml` CI workflow.
