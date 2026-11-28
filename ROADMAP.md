# Roadmap & Known Limitations

## Completed Core Capabilities

- Native Kotlin + Jetpack Compose dark workstation UI with adaptive phone and tablet/foldable PBR layouts.
- Live CameraX `Preview` + full-resolution `ImageCapture` feeding an OpenGL ES 2.0 `3 × 3` tiled preview with ~70% central tile emphasis.
- Pause / Resume lifecycle-safe frame freezing (with FBO live snapshot + full-res capture preservation) and `3×3`–`13×13` inspection mode with instant `3×3` restoration.
- Hybrid GPU/CPU seamless transformation engine: periodic curl, tileable FBM noise, deterministic seed locking, and Levels `0–5` multiscale + iterative seam blending.
- Non-destructive Photo Picker / SAF image import & crop stage.
- Five real PBR map generators (Albedo, Normal, Displacement, Roughness, Metallic), interactive GGX + Parallax 3D viewer, dedicated 2D map editors, local project persistence, individual map export, and full ZIP + `material-settings.json` export.
- 15-test JVM QA suite and GitHub Actions Android CI workflow.

## Known Limitations & Future Enhancements

- **Displacement Geometry**: Under the OpenGL ES 2.0 baseline, geometric vertex tessellation is unavailable; surface depth is rendered via 8-step Steep Parallax Occlusion Mapping (POM), while full-resolution grayscale Displacement maps are exported losslessly for desktop DCC/game engines.
- **Verification Environment**: The project source, Gradle wrapper, and tests were authored in an environment without local Java/Android SDK binaries; live compilation, APK/AAB packaging, and physical device CameraX/GLES verification should be confirmed via the `.github/workflows/android.yml` runner and physical API 24/34+ hardware.
- **Future Work**: On-device instrumented Espresso/CameraX benchmark tests, optional GLES 3.0 hardware tessellation path, and custom HDRI environment presets.
