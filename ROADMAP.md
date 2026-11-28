# Roadmap & Known Limitations

## Completed Core Capabilities

- Native Kotlin + Jetpack Compose dark workstation UI with adaptive phone and tablet/foldable PBR layouts.
- Live CameraX `Preview` + full-resolution `ImageCapture` feeding an OpenGL ES 2.0 `3 × 3` tiled preview with ~70% central tile emphasis.
- Pause / Resume lifecycle-safe frame freezing (with FBO live snapshot + full-res capture preservation) and `3×3`–`13×13` inspection mode with instant `3×3` restoration.
- Hybrid GPU/CPU seamless transformation engine: periodic curl, tileable FBM noise, deterministic seed locking, and Levels `0–5` multiscale + iterative seam blending.
- Non-destructive Photo Picker / SAF image import & crop stage.
- Five PBR map generators (Albedo, Normal, Displacement, Roughness, Metallic), interactive GGX + Parallax 3D viewer, dedicated 2D map editors, local project persistence, individual map export, and full ZIP + `material-settings.json` export.
- 15-test JVM QA suite is present in the repository.

## Outstanding Build Verification

- **Android CI is currently blocked at Kotlin compilation.** The latest recorded run ([Android CI #1](https://github.com/dvs-studio/seamless-cam/actions/runs/46166248665)) reports `TileableNoise.kt:64:40 Value out of range`.
- The x-coordinate hash multiplier in `TileableNoise.hash01()` is written as `0x9E3779B97F4A7C15L`, outside the signed `Long` range. Its equivalent signed bit-pattern literal is `-0x61C8864680B583EBL`, already used for the y-coordinate multiplier.
- The documented `HASH_COORDINATE_MULTIPLIER` (`-7046029254386353131L`) correction has now been applied in `TileableNoise.kt`, and awaits execution of tests, lint, and all APK/AAB packaging tasks in the next CI run. The earlier failed run does not validate those downstream tasks.
- Do not describe the application as CI-green or release-build verified until the workflow passes and produces the expected artifacts.

See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the proposed patch and exact verification sequence.

## Known Limitations & Future Enhancements

- **Displacement Geometry**: Under the OpenGL ES 2.0 baseline, geometric vertex tessellation is unavailable; surface depth is rendered via 8-step Steep Parallax Occlusion Mapping (POM), while full-resolution grayscale Displacement maps are exported losslessly for desktop DCC/game engines.
- **Verification Environment**: The project source and tests require a successful Android CI build before release readiness is confirmed. Physical device CameraX/GLES behavior must also be checked on representative API 24/34+ hardware.
- **Future Work**: On-device instrumented Espresso/CameraX benchmark tests, optional GLES 3.0 hardware tessellation path, and custom HDRI environment presets.
