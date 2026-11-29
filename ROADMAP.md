# Roadmap & Known Limitations

## Completed core capabilities

- Native Kotlin + Jetpack Compose dark workstation UI with portrait/landscape orientation toggle and adaptive phone/tablet PBR layouts.
- Live CameraX preview with pinch-to-zoom, orientation correction, X/Y mirror toggles, 3×3 tiled preview, configurable border width/opacity, and surrounding tile brightness.
- Two-step Capture confirmation with frozen-frame inspection, Retake, and Proceed to PBR.
- Hybrid GPU/CPU seamless transformation engine: periodic curl, tileable FBM noise, deterministic seed locking, and Levels 0–5 multiscale/iterative seam blending.
- Non-destructive Photo Picker / SAF image import and crop.
- Five PBR map generators, lower-bottom-center Lightbox editor, 360° trackball orbit, 1×–4× surface tiling, local project persistence, and ZIP + material-settings export.
- 19-test JVM QA suite plus Android 14 test-signing support; a Level 5 two-axis regression test has now been added, bringing the suite to 20.

## Outstanding build verification

- The Kotlin hash literal compile blocker was fixed; Android CI run #9 passed the previous 15-test suite.
- Android CI run #10 compiled debug and release Kotlin but failed one test: Level 5 seam blending did not preserve the edge continuity established by Level 3 because iterative relaxation independently changed opposite boundary pixels.
- The correction in commit [`ca9d1a1`](https://github.com/dvs-studio/seamless-cam/commit/ca9d1a18a2c8f40af0b4a9f4e2e21c9a7584ced2) restores pairwise edge equality after each relaxation pass and adds a Level 5 test for both axes.
- **Status: awaiting a fresh successful CI run.** Do not call the app release-build verified until all 20 tests, lint, APK/AAB packaging, signature verification, and artifact checks pass.

See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the exact run IDs and verification checklist.

## Known limitations and future enhancements

- **Displacement geometry:** Under the OpenGL ES 2.0 baseline, geometric vertex tessellation is unavailable; surface depth is rendered via 8-step Steep Parallax Occlusion Mapping, while full-resolution grayscale Displacement maps are exported for desktop DCC/game engines.
- **Device verification:** Physical CameraX/GLES behaviour still requires testing on representative API 24 and API 34+ hardware.
- **Future work:** Instrumented Espresso/CameraX benchmark tests, optional GLES 3.0 hardware path, and custom HDRI environment presets.
