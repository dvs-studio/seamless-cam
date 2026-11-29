# Changelog

## [Unreleased] — 2026-11-29 import, preview and PBR audit handoff

### Documentation
- Added docs/RECOVERY_AND_REPAIR_PLAN.md with source-audited findings and a phased Google AI Studio implementation plan for the exact supplied logo, image formats/phone-gallery import, persistent WIP, CPU/GPU preview parity, pause zoom-out, responsive 2D/3D preview, PBR pre-tiling and map-generation improvements.
- Updated AGENTS.md, AI_STUDIO_HANDOFF.md, README.md, ROADMAP.md, DEVELOPMENT.md, ANDROID_COMPATIBILITY.md, IMAGE_PROCESSING.md, PBR_SYSTEM.md, BUILD_AND_RELEASE.md and BUILD_DIAGNOSTICS.md.
- **Status:** Documentation-only. No Kotlin source, launcher resource, Gradle file or Android workflow YAML was changed. No new fix or build is claimed.

### Findings
- Current launcher foreground is a generic vector; the user's original logo image was not found in the Android resource tree inspected.
- GPU live preview and CPU final/PBR pipeline are not the same algorithm.
- Active imported source is mainly held in ViewModel memory and is not persisted as WIP immediately on import.
- Current image picker is single-result and BitmapFactory/platform decoder support is version-dependent.
- GL upload forces all non-square textures into 512×512.
- Pause/Inspect zoom and repetition coverage are disconnected on gesture input.
- PBR layout, thumbnail crop and GL context restoration need repairs.

## [Unreleased] — 2026-11-29 CI troubleshooting

### Fixed — verified by Android CI run #12
- Fixed Level 5 seam blending so iterative boundary relaxation no longer breaks the periodic equality produced by multiscale seam cross-fading. Opposite left/right and top/bottom samples are re-averaged after each relaxation iteration, preserving the pair average.
- Added `test20_level5MaintainsPeriodicBoundaryEqualityAfterRelaxation` to verify exact Level 5 boundary equality on both axes. The JVM test suite now contains 20 tests.
- Confirmed the prior out-of-range Kotlin `Long` literal correction compiles in both debug and release variants in the 2026-11-29 upgrade run.

### CI investigation
- Android CI run #10 failed at `:app:testDebugUnitTest`: 19 tests completed, one failed (`test05_seamBlendingLevels0To5ReduceBoundaryDiscontinuity`, line 147).
- Debug/release Kotlin compilation and signing validation tasks succeeded; lint analysis began. APK/AAB packaging and APK certificate verification did not complete because Gradle stopped at the unit-test failure.
- Source correction commit `ca9d1a1` and regression-test/documentation commit `0fd4a10` are committed. Android CI run #12 passed the full 20-test, lint, APK/AAB, signature-verification, and artifact-upload pipeline.
- The earlier run #9 passed the prior 15-test suite before the latest feature-upgrade changes.

## [Unreleased] — feature work pending verification

- Added temporary release APK signing for Android 14 testing: local debug-signing fallback when production release secrets are unset, plus ephemeral PKCS12 CI certificate generation and post-build `apksigner verify`.
- Corrected live CameraX feed orientation; added Mirror X/Y, pixel-accurate 3×3 border controls, brighter outer tile default, pinch-to-zoom, and two-step capture review.
- Added top-bar portrait/landscape orientation toggle.
- Reworked the PBR editing lightbox and upgraded the PBR renderer/mesh builder with 360° trackball orbit, horizon-attenuated POM, and 1×–4× UV tiling.
- Fixed the Kotlin hash multiplier using the signed equivalent `HASH_COORDINATE_MULTIPLIER = -7046029254386353131L`.

## [1.0.0] - 2026-11-26

- Initial Android Studio project targeting compile/target SDK 36 and minimum SDK 24 with Gradle 8.13 wrapper.
- Capture workspace with CameraX Preview + ImageCapture and OpenGL ES 2.0 3×3 tiled preview, seven aspect ratios, pause/inspection mode, and full-resolution capture.
- Shared hybrid GPU/CPU seamless transformation engine with periodic curl, tileable FBM noise, deterministic seed lock, and seam blend Levels 0–5.
- Edit workspace with Android Photo Picker, SAF fallback, and non-destructive crop/resize.
- PBR Material Studio with adaptive mobile/tablet layout, dedicated 2D map editors, interactive GGX + POM viewer, and five PBR map generators.
- Local project repository and individual map / full ZIP material export.
- JVM QA suite and Android GitHub Actions workflow.
