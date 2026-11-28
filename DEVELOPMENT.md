# Development Handover Guide

## Architecture Summary

Seamless Texture Studio follows a clean unidirectional state flow (`StudioViewModel` -> `StateFlow<StudioUiState>` -> Jetpack Compose screens) backed by decoupled pure-Kotlin processing engines and OpenGL ES 2.0 renderers:

- `model/StudioModels.kt`: Immutable serializable states (`CropSpec`, `SeamlessParams`, `PauseInspectState`, `PbrMaterialSettings`, `ExportConfig`, `SavedProjectRecord`).
- `processing/core/`: Pure JVM-testable pixel pipeline (`PixelBuffer`, `CropEngine`, `TileableNoise`, `PeriodicDeformation`, `SeamBlender`, `SeamlessProcessor`). Zero `android.graphics.Bitmap` dependency inside `core/` so all mathematical & image tests execute on JVM.
- `processing/pbr/`: Pure JVM-testable PBR map generators (`AlbedoProcessor`, `NormalMapGenerator`, `HeightMapGenerator`, `RoughnessMapGenerator`, `MetallicMapGenerator`, `PbrPipeline`).
- `processing/android/BitmapBridge.kt`: EXIF-aware bitmap decoding (`inSampleSize` memory protection) and `PixelBuffer` marshaling.
- `camera/CameraXManager.kt`: CameraX `Preview` (bound to GL `SurfaceTexture`) + `ImageCapture` (`HIGHEST_AVAILABLE_STRATEGY`).
- `gl/SeamlessPreviewRenderer.kt`: OpenGL ES 2.0 renderer handling both live `GL_TEXTURE_EXTERNAL_OES` camera streams and static/frozen `GL_TEXTURE_2D` snapshots, including FBO frame freezing on Pause and single-texture `N × N` repetition inspection.
- `gl/PbrMaterialRenderer.kt` & `gl/PbrMeshBuilder.kt`: OpenGL ES 2.0 3D viewer (`Cube`, `Sphere`, `Plane` with tangent/bitangent attributes) running GGX PBR + Parallax Occlusion Mapping.
- `storage/ProjectRepository.kt`: App-private project manifests (`project.json`) + `source.png` + `thumb.png`.
- `export/MaterialExporter.kt`: Individual map PNG/JPEG export and full ZIP packaging via `MediaStore` (API 29+), legacy public directories (API 24–28), and Storage Access Framework.

## Pause vs. Inspection State Machine

`PauseInspectState` keeps `isCameraPaused` and `isInspectionEnabled` strictly separated:

- Enabling Inspection automatically sets `isCameraPaused = true`, snapshots the live OES frame into an offscreen FBO texture, and triggers a background full-resolution `ImageCapture` into `pausedFullResFile` so `Use Frame` always processes full sensor resolution.
- Unchecking Inspection calls `exitInspectionInstantRestore()`, immediately resetting `repetitionCount = 3`, `zoom = 1.0f`, `pan = 0`, and `isInspectionEnabled = false` while preserving `isCameraPaused = true` and the frozen texture.
- Selecting `Resume` explicitly clears `isCameraPaused` and resumes `SurfaceTexture.updateTexImage()` without rebinding CameraX.

## Current Build Handover — 2026-11-28

The latest checked-in source revision has not yet passed CI. The recorded failure is a Kotlin compiler rejection in `processing/core/TileableNoise.kt`, not a Gradle/Android SDK setup problem.

In `hash01()`, the x-coordinate multiplier `0x9E3779B97F4A7C15L` is larger than the signed `Long` range. The intended 64-bit pattern is representable by the signed literal `-0x61C8864680B583EBL` (decimal `-7046029254386353131L`), which is already used for the y-coordinate multiplier. Proposed replacement:

```kotlin
var h = seed xor
    (x.toLong() * -0x61C8864680B583EBL) xor
    (y.toLong() * -0x61C8864680B583EBL)
```

This correction (`private const val HASH_COORDINATE_MULTIPLIER = -7046029254386353131L`) has now been applied to `TileableNoise.kt`, but has not yet been validated by a successful Android CI run because JDK/Android SDK are not installed in the authoring container. Do not mark tests or release artifacts as verified until the next GitHub Actions workflow run completes and passes.

After the correction, run `./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`. Confirm the 15 JVM tests, lint, debug/release APKs, and release AAB. The failed run stopped at main Kotlin compilation, so it did not demonstrate whether those later checks pass.

See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the run/job IDs, exact log message, complete diagnosis, and follow-up verification checklist. AI agents must also follow [AGENTS.md](AGENTS.md).
