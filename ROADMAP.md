# Roadmap & Known Limitations

## Completed Core Capabilities

- Native Kotlin + Jetpack Compose dark workstation UI with top-bar Portrait/Landscape orientation toggle and adaptive phone/tablet PBR layouts.
- Live CameraX `Preview` (with pinch-to-zoom, corrected Y orientation, X/Y mirror toggles) + full-resolution `ImageCapture` feeding an OpenGL ES 2.0 `3 × 3` tiled preview with configurable border width (`0 px`–`12 px`), border opacity, and surrounding tile brightness.
- Two-step Capture confirmation (Shutter pauses/stages frozen shot for 3×3 or `N×N` inspection before Retake or Proceed to PBR) plus Pause/Resume lifecycle-safe frame freezing.
- Hybrid GPU/CPU seamless transformation engine: periodic curl, tileable FBM noise, deterministic seed locking, and Levels `0–5` multiscale + iterative seam blending with exact midpoint edge convergence.
- Non-destructive Photo Picker / SAF image import & crop stage.
- Five PBR map generators (Albedo, Normal, Displacement, Roughness, Metallic), Lower-Bottom-Center Lightbox modal with embedded 2D preview and tap-outside dismissal while dynamically scaling the 3D stage, unrestricted `360°` trackball orbit, `1×`–`4×` surface tiling control, pinch-to-zoom-out, local project persistence, and full ZIP + `material-settings.json` export.
- 19-test JVM QA suite (`SeamlessStudioTestSuite.kt`) and temporary/fallback release APK signing configuration for Android 14 installation.

## Outstanding Build Verification

- **Android CI is pending verification.** The latest recorded run ([Android CI #1](https://github.com/dvs-studio/seamless-cam/actions/runs/46166248665)) failed at `:app:compileDebugKotlin` on `TileableNoise.kt:64:40 Value out of range`.
- The `HASH_COORDINATE_MULTIPLIER` (`-7046029254386353131L`) fix in `TileableNoise.kt` as well as temporary Android 14 signing, Capture Options, two-step shutter review, PBR lightbox, and `360°` renderer updates have been applied in source and await execution of tests, lint, signature verification, and APK/AAB packaging tasks in the next GitHub Actions workflow run.
- Do not describe the application as CI-green or release-build verified until the workflow passes and produces the expected artifacts.

See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the exact verification sequence.

## Known Limitations & Future Enhancements

- **Displacement Geometry**: Under the OpenGL ES 2.0 baseline, geometric vertex tessellation is unavailable; surface depth is rendered via 8-step Steep Parallax Occlusion Mapping (POM), while full-resolution grayscale Displacement maps are exported losslessly for desktop DCC/game engines.
- **Verification Environment**: The project source and tests require a successful Android CI build before release readiness is confirmed. Physical device CameraX/GLES behavior must also be checked on representative API 24/34+ hardware.
- **Future Work**: On-device instrumented Espresso/CameraX benchmark tests, optional GLES 3.0 hardware tessellation path, and custom HDRI environment presets.
