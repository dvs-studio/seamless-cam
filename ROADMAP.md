# Roadmap & Known Limitations

## Completed core capabilities

- Native Kotlin + Jetpack Compose dark workstation UI with portrait/landscape orientation toggle and adaptive phone/tablet PBR layouts.
- Live CameraX preview with pinch-to-zoom, orientation correction, X/Y mirror toggles, 3×3 tiled preview, configurable border width/opacity, and surrounding tile brightness.
- Two-step Capture confirmation with frozen-frame inspection, Retake, and Proceed to PBR.
- Hybrid GPU/CPU seamless transformation engine: periodic curl, tileable FBM noise, deterministic seed locking, and Levels 0–5 multiscale/iterative seam blending.
- Non-destructive Photo Picker / SAF image import and crop.
- Five PBR map generators, lower-bottom-center Lightbox editor, 360° trackball orbit, 1×–4× surface tiling, local project persistence, and ZIP + material-settings export.
- 20-test JVM QA suite plus Android 14 test-signing support; the Level 5 two-axis periodic-boundary regression is covered and passed in Android CI run #12.

## Verified build status

- The Kotlin hash literal compile blocker was fixed; Android CI run #9 passed the previous 15-test suite.
- Android CI run #10 exposed the Level 5 regression: iterative relaxation independently changed opposite boundary pixels after cross-fading.
- Commit [`ca9d1a1`](https://github.com/dvs-studio/seamless-cam/commit/ca9d1a18a2c8f40af0b4a9f4e2e21c9a7584ced2) restores pairwise edge equality after each relaxation pass while preserving each pair's average colour.
- Commit [`0fd4a10`](https://github.com/dvs-studio/seamless-cam/commit/0fd4a10ecfc6b7c1803454ecabc897b988f5811b) adds test20 and updates the handover documentation.
- **Verified:** Android CI run #12 passed the full 20-test, lint, APK, AAB, signature-verification, and artifact-upload pipeline. This is CI verification, not a substitute for physical-device testing or production signing.

See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the exact run IDs and verification checklist.

## Known limitations and future enhancements

- **Displacement geometry:** Under the OpenGL ES 2.0 baseline, geometric vertex tessellation is unavailable; surface depth is rendered via 8-step Steep Parallax Occlusion Mapping, while full-resolution grayscale Displacement maps are exported for desktop DCC/game engines.
- **Device verification:** Physical CameraX/GLES behaviour still requires testing on representative API 24 and API 34+ hardware.
- **Future work:** Instrumented Espresso/CameraX benchmark tests, optional GLES 3.0 hardware path, and custom HDRI environment presets.


## High-priority recovery work

The next implementation task is documented in [RECOVERY_AND_REPAIR_PLAN.md](docs/RECOVERY_AND_REPAIR_PLAN.md):
1. Replace the generic launcher artwork with the exact supplied logo; use the same image in the top bar.
2. Repair phone-gallery image format handling and multi-select import; persist active source and crop as WIP.
3. Make committed Edit preview and PBR use the same canonical CPU-processed source.
4. Fix Pause/Inspect zoom-out and repetition coverage for gesture and button paths.
5. Repair responsive 3D layout, non-cropped 2D thumbnails, non-square GL texture upload and GL lifecycle/context restoration.
6. Add 3×3 pre-tile QA for the source and all five maps before PBR map editing.
7. Add JVM regression coverage for map periodicity, edge gradients, 3×3 atlas, state/revision handling and layout math.

Preserve minSdk 24, SDK 36, JDK17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10 and OpenGL ES 2.0. Keep existing Android workflow unchanged for these changes.

## Added required Capture/Edit capability — manual image adjustment before PBR

- [x] Support manual scale, rotation (quarter-turn and arbitrary angle) and X/Y repositioning in Capture and Edit before PBR handoff.
- [x] Keep the app usable with supported imported images as well as camera captures; do not make transform controls camera-dependent.
- [x] Support unrestricted Android-viewable multi-format image import in Edit (`OpenMultipleDocuments(arrayOf("*/*"))`, single-open temp spooling, `ImageDecoder` + `BitmapFactory` + single-pass `ExifInterface` fallback, and magic-byte probing regardless of filename/extension/MIME).
- [x] Apply Capture adjustments to the full-resolution captured pixels, not only the live preview.
- [x] Use a shared non-destructive transform model/engine, explicit rotation bounds and fit/cover policy, immutable original source, WIP persistence and revision invalidation.
- [x] Ensure the confirmed transformed canonical CPU tile is the exact common source for all five PBR maps and 3D preview.
- [x] Add pure JVM regression tests (`test21`–`test34`, 34 tests total, covering `test22`/`test27`–`test28` signed-gradient QA, `test29`–`test33` transforms, and `test34` unrestricted format inspection) plus [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).
- [ ] Run fresh Android CI (`./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`) and physical-device checks for CameraX alignment, Photo Picker/SAF formats, gestures, and orientation.



