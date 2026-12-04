## [Unreleased] — 2026-12-04 Android release signing-key workflow

- Added manual-only `.github/workflows/generate-android-signing-key.yml` to generate a password-protected RSA-3072 JKS keystore and a Base64 backup artifact. The password is supplied only through the `RELEASE_KEYSTORE_PASSWORD` repository secret; the workflow never commits the private key or deletes itself.
- Added the `use_release_signing` checkbox to manual Android CI dispatch. Checked means load the saved signing identity from repository secrets; unchecked and automatic push/PR builds continue to use an ephemeral CI test key.
- Added early validation for missing/invalid signing secrets and release APK SHA-256 certificate fingerprint matching against the selected keystore.
- Documented secret setup, secure backup, manual generation and release signing in `BUILD_AND_RELEASE.md`, `BUILD_DIAGNOSTICS.md` and `AGENTS.md`.
- **Verification pending:** workflow files are committed, but no fresh Actions run has yet exercised keystore generation or production signing. Repository secrets must be configured by the owner before the checkbox can be used successfully.

## [Unreleased] — 2026-12-03 Android CI PixelBuffer Compile Recovery & Periodic Resize Test Correction

- **Android CI diagnosis:** Run [#126](https://github.com/dvs-studio/seamless-cam/actions/runs/47096603060) on `991facd` confirms both debug and release Kotlin compilation pass after the PixelBuffer API repair. The workflow then failed because one new JVM test assertion in `test49_pixelBufferDeepCopyAndResizedPeriodicAlphaOwnership` incorrectly expected exact alpha at an interpolated pixel centre (line 1704).
- **Test correction (`SeamlessStudioTestSuite.kt`):** Replaced the invalid zero-alpha and first/last-pixel-column equality assumptions with checks against the canonical periodic bilinear sampler at target pixel-centre UVs, bounded alpha preservation, and equivalent-UV periodicity (`u` vs `u + 1`, including negative UV wrap). Production PixelBuffer sampling code was not changed.
- **Verification status:** Run #126 reached `lintDebug`, debug/release APK assembly and release AAB assembly, but the workflow remains failed due to the unit test; APK signature verification was skipped. A fresh full Android CI run is required to verify this correction.

# Changelog

## [Unreleased] — 2026-12-02 Blender Importer, Canonical `.ssmat`/`.zip` Unification, FBO Sphere Thumbnail & Cross-Platform Edit Paint Layers

- **Blender Material Package Importer (`blender-addon/`):** Implemented installable Blender 3.0–3.6+ add-on (`seamless_studio_importer/{archive_reader.py,preview_helper.py,image_titan_adapter.py,material_builder.py,__init__.py}`, `tools/build_addon_zip.py`), packaged `blender-addon/dist/seamless_studio_importer.zip` (`19,973` bytes), and passed all **6** Python archive/node tests (`python3 -m unittest discover -s blender-addon/tests -v`). Supports unified `.ssmat`/`.zip` selection, batch import, canonical manifest + legacy Android ZIP parsing (insensitive to `.ssmat`/`.zip` extension renames), traversal/SHA-256 checks, fallback thumbnail, channel review/reassignment, Principled BSDF node wiring, and optional Image Titan integration. Live Blender GUI testing remains pending.
- **Android Companion (`app/` — pending external Android CI & physical device checks):**
  - Implemented `EditLayerEngine.kt` + Edit layer stack UI (`EditScreen.kt`), Layer Lock guards, alpha-clearing Eraser, wrap-aware Clone Stamp (`Active`/`Composite`), Undo/Redo, WIP/project layer persistence (`ProjectRepository.kt`, `StudioViewModel.kt`), and canonical visible-layer composite handoff to PBR (`PbrScreen.kt`).
  - Fixed Android CI `#46859233578` Kotlin compile regression by adding `PixelBuffer.deepCopy()` and `PixelBuffer.resized(targetWidth, targetHeight)` directly on `PixelBuffer` (with positive-dimension validation, independent `IntArray` ownership, periodic bilinear sampling, and premultiplied alpha preservation) and updated `CanonicalPackageCodec.sha256Hex` in `MaterialExporter.kt` to format with `Locale.US`.
  - Added canonical `.ssmat`/`.zip` package unification (`CanonicalPackageCodec` in `MaterialExporter.kt`, `ProjectRepository.kt`, `StudioViewModel.kt`) writing identical canonical packages for both extensions plus legacy compatibility, and off-screen GLES2 RGBA 360° sphere thumbnail capture (`PbrMaterialRenderer.kt`) with transparent background, GL state restoration, resource cleanup, and non-blocking export fallback.
  - Extended `SeamlessStudioTestSuite.kt` with `test43`–`test50` (**50 pure-JVM tests total**). Left `MainActivity.kt` `TopWorkspaceBar()` and `parallaxOcclusionMap()` untouched.
- **PBR-WEB (`PBR-WEB/` — verified by Node unit tests & single-file build; browser GPU pending):** Added `EditLayerStack`, Lock, Eraser, wrap-aware Clone Stamp (`src/pbr-core.js`), pointer/touch painting + `pointercancel` rollback + canvas reticles + exact inverse crop/transform coordinate mapping + IndexedDB WIP persistence + editable `.json` project save/load (`src/app.js`, `src/index.template.html`, `src/app.css`). Expanded `tests/pbr-core.test.mjs` to **12 passing tests** and rebuilt deterministic byte-identical `PBR-WEB/index.html` === `PBR-WEB/dist/Seamless-Studio-PBR.html` with `49` embedded icon masks (`dataSlots=0`, `httpUrls=0`), resolving the `iconMasks=0` packaging caveat.
- **PBR-WINDOWS (`PBR-WINDOWS/` — pending external `.NET 10` Windows build & WebView2 runtime):** Added `Services/EditLayerEngine.cs` (BGRA32 layer stack, Lock guards, premultiplied flattening, Eraser, wrap-aware Clone Stamp, `.ssproj.json` serialization), `MainViewModel.cs` layer/brush bindings (`DisplayTitle`), and `MainWindow.xaml` / `MainWindow.xaml.cs` painting reticle, `Esc` cancel, `Ctrl+Z`/`Ctrl+Y`, Clone source picking, and visible-composite WebView2 handoff (`App.xaml`/`MainWindow.xaml` XML verified; `Assets/Preview/preview.js` passes `node --check`).

## [Unreleased] — 2026-12-01 TopWorkspaceBar Compile Repair, POM Relief, Edit H/V Repeat, PNG Alpha & Perspective Pins (pending Android CI)

- **Android CI Compile Repair (`MainActivity.kt`):** Removed the stray closing brace in `TopWorkspaceBar()` after the screen-rotation `IconButton` (CI runs #56/#57 at line 425), keeping logo, rotation, Appearance, and About actions inside the inner toolbar `Row` while preserving JDK 17 / Gradle 8.13 / AGP 8.10.1 / Kotlin 2.2.10 / signing.
- **PBR Displacement / POM Restoration (`PbrMaterialRenderer.kt`, `PbrScreen.kt`, `StudioModels.kt`, `StudioViewModel.kt`):** Eliminated the hidden `heightScale * 0.08f` multiplier; kept GLES2 `parallaxOcclusionMap()`; added calibrated `PbrReliefSettings` (`enabled`, `depthAmount`, `midpoint`, `quality`: `Low` 6–12 / `Med` 10–20 / `High` 16–32 adaptive steps), exact zero-relief bypass, linear hit interpolation, grazing clamp, shared `fract(uv)` across all 5 PBR maps, preview height resolution indicator, and persistent POM-vs-true-geometry tooltip without triggering CPU height-map regeneration.
- **Edit Independent H/V Repeat & PNG Alpha Preservation (`PixelBuffer.kt`, `SeamBlender.kt`, `AlbedoProcessor.kt`, `PbrPreTilingQa.kt`, `SeamlessPreviewRenderer.kt`, `EditScreen.kt`, `PbrScreen.kt`):** Added Edit-only `Repeat H` (`1..5`) / `Repeat V` (`1..5`) switches decoupled from `pbrUvTiling`; clamped disabled axes in GLSL; added `Checker` / `Grey` / `Dark` / `Light` preview backdrop + checker scale; preserved RGBA alpha end-to-end with premultiplied-alpha bilinear & Catmull-Rom bicubic resampling (preventing black/white halos); added JPEG Albedo export warning for transparent sources.
- **4-Corner Perspective Pins (`PerspectivePinEngine.kt`, `SeamlessProcessor.kt`, `MaterialExporter.kt`, `EditScreen.kt`, `StudioViewModel.kt`):** Added pure-JVM convex/non-crossing homography validator, closed-form 3×3 solver, and inverse premultiplied bicubic rectifier with interactive `48.dp` corner pins, zoom/pan, Undo/Redo, Before/After, Fit, Reset, Lock Aspect + numeric W×H, transparent-outside toggle, planar caveat tooltip, and no silent seam blending.
- **Tests (`SeamlessStudioTestSuite.kt`):** Added `test37`–`test42` (**42 pure-JVM tests total**), awaiting fresh GitHub Actions Android CI verification.

## [Unreleased] — 2026-11-30 UI, WIP Recovery & QA Audit Upgrades (pending Android CI after Run #32)

- **Pause / Inspect & Reset Coverage (`StudioModels.kt`, `StudioViewModel.kt`, `CommonControls.kt`):** Added `PauseInspectState.resetView(viewportAspect, tileAspect)` so resetting inspection/paused views recomputes required repetition counts across wide/tall screen aspect ratios without exposing blank edges; added `useFrameEnabled` gating to `InspectionControlsBar`.
- **Edit Stage Clarity & Readiness Gating (`EditScreen.kt`, `StudioViewModel.kt`):** Added `EditWorkflowStageHeader` (`Source → Crop/Xform → Seamless → PBR`, original filename, format, dimensions, and revisions), labeled crop-mode 3×3 preview explicitly as `GLSL 3×3 ESTIMATE`, showed `PROCESSING CPU SEAMLESS…` vs `CANONICAL CPU 3×3 • rev N`, and gated `To PBR` / `Create PBR` on canonical CPU completion.
- **PBR Workstation, Revision States & Interactive QA (`PbrScreen.kt`, `StudioViewModel.kt`):** Computed `usableCenterWidth` for the 4-corner workstation layout, added a narrow-portrait horizontal quick-map strip, tracked `generatingMaps` / `activePbrRevision` / `isPbrStaleForSource`, added Lightbox `Fit` & `1:1` quick toggles, and upgraded `PreTilingQaDialog` with per-axis H/V `✓`/`⚠` numeric stats, tap-to-inspect zoomable 3×3 QA atlases, and direct per-map `Adjust` & `Regenerate` buttons.
- **Startup WIP Decision & Project Library Safety (`MainActivity.kt`, `ProjectsScreen.kt`, `StudioViewModel.kt`):** Added startup `RecoverableWipStartupDialog` (`Resume WIP` / `Discard WIP`) without letting background starter generation overwrite saved WIP files, added Active WIP card + Search + Sort (`Newest` / `Name A–Z`) + explicit delete/discard confirmation dialogs in `ProjectsScreen`, and made `TopWorkspaceBar` tabs horizontally scrollable with WIP/processing indicator dots.
- **Tests (`SeamlessStudioTestSuite.kt`):** Added `test35_pauseInspectResetAndWideLandscapeZeroBlankCoverage` and `test36_wipStageTransitionsAndStaleRevisionRejection` (**36 pure-JVM tests total**, pending fresh GitHub Actions verification following Run #32 on `a33ab4f`).

## [Unreleased] — 2026-11-30 test22 QA repair, Capture/Edit transform & unrestricted multi-format import (pending Android CI)

### Unrestricted Multi-Format Image Editing & Conversation Log
- Removed pre-decode container restrictions in `ImageFormatInspector` (`ImageFormatSupport.kt`): added magic-byte detection for `ICO`, `WBMP`, `TIFF/DNG`, and extended `HEIF`/`AVIF` brands, ignored misleading `"application/octet-stream"` / `"*/*"` MIME fallbacks, enforced `shouldAttemptPlatformDecode(...) == true` unconditionally, and added `resolveFormatWithDecoderMime` so Android platform decoders determine decodability by actual file content regardless of file extension or filename.
- Upgraded `BitmapBridge.decodeUriDetailed` to spool each `content://` URI once into a seekable temporary cache file (cleaned up in `finally`), decode with API 28+ `ImageDecoder` and fall back automatically to `BitmapFactory` + single-pass `ExifInterface` orientation normalization (plus `Canvas` fallback in `ensureArgb8888`).
- Updated `EditScreen` (`OpenMultipleDocuments(arrayOf("*/*"))` for *"Browse Files (Any Name / Format)"*, toolbar `Files`, and Photo Picker fallback) and hardened `StudioViewModel.importMultiplePhotos` so trailing invalid items in a mixed batch do not discard earlier valid images from active Edit WIP promotion.
- Added [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md) logging every user conversation, clarifying decision, audit finding, and milestone (`Session 0` through `Conversation 11`).

### PBR QA & Seam Continuity Repair
- Fixed unblended-edge wrap leakage in `PeriodicDeformation.applyPeriodicDeformation(wrapEdges = false when seamBlendLevel > 0)` before `SeamBlender` runs, and fixed the high-frequency multiscale cross-fade weight in `SeamBlender.applyMultiscaleSeamBlend` (`strength = 0.8f` → `1.0f`) to eliminate the 1px boundary V-cusp (`test22`).
- Replaced unsigned `abs()` difference logic in `PbrPreTilingQa` (`maxChannelSignedSlopeDiff`) with true signed per-channel entering-vs-exiting edge derivatives, added `PbrQaReport.formatDetailedSummary()` printing H/V `maxValueDelta`, `meanValueDelta`, and signed `maxGradientDelta` across all six buffers, and calibrated the signed gradient threshold (`36.0f`) to cover genuine periodic 2-octave FBM noise while rejecting V-cusps and slope reversals.
- Added `test27`–`test28` verifying signed gradient V-cusp/RGB-kink failure, equal-slope smooth wave passes, source dimension/revision consistency, and strict 3×3 atlas isolation from PBR map generators.

### Shared Non-Destructive Image Transform (Capture & Edit)
- Added `ImageTransformSpec`, `TransformFillPolicy` (`COVER_FILL`, `FIT_MIRROR`, `FIT_CLAMP`), and pure-JVM `ImageTransformEngine` (`applyTransform`, single-pass `applyTransformAndCrop`, analytical `computeMinimumCoverScale`) in `processing/core/`.
- Integrated `ImageTransformSpec` into `SeamlessProcessor`, `SeamlessPreviewRenderer` (live GLES2 shader + uncropped frozen FBO snapshot), `MaterialExporter`, `WipManifest`/`SavedProjectRecord` persistence, `StudioViewModel` revision invalidation/cancellation, `CaptureScreen` (live + frozen review + full-res `ImageCapture`), and `EditScreen` (sliders, ±90° turn buttons, `Crop Frame` / `Transform` gesture toggle, `Reset`/`Original`/`Cancel`/`Confirm`).
- Expanded `SeamlessStudioTestSuite.kt` to 34 pure-JVM tests (`test27`–`test34`, including `test34_unrestrictedFormatInspectionIgnoresExtensionAndWrongMime`). Android CI (`./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`) has **not** run in this container and remains pending.


## [Unreleased] — 2026-11-29 implementation pending Android CI verification

### Branding & Gallery Import
- Replaced the generic vector launcher foreground with the user's exact Stonehenge "S" logo artwork across adaptive (`drawable-nodpi/ic_launcher_foreground.png` + `mipmap-anydpi-v26`), legacy `mdpi`–`xxxhdpi` square/round mipmaps, `MainActivity` top bar (`drawable-nodpi/app_logo.png` without placeholder "STS" text), and the web workspace preview (`index.html`, `src/App.tsx`).
- Added API-aware image container detection (`ImageFormatInspector`, API 28+ `ImageDecoder`, API 24–27 `BitmapFactory` + `ExifInterface`) and multi-photo phone-gallery selection (`PickMultipleVisualMedia` + `OpenMultipleDocuments` fallback) with sequential import queue reporting (`ImportBatchReportDialog`).

### Persistence, Processing & Inspection
- Added persistent WIP recovery (`WipManifest` + `AtomicFileStore` `.tmp`-then-rename storage) and `RevisionGuard` stale-job cancellation across Capture, Edit, and PBR; async procedural starter generation never overwrites an imported or restored project.
- Unified Edit post-crop preview and PBR input on the canonical CPU `SeamlessProcessor` output (`bypassSeamless` shader mode + `Before`/`After` raw comparison) and propagated `CancellationException` on cancel.
- Fixed Pause/Inspection zoom-out tile coverage (`PauseInspectState.computeRequiredRepetitionCount`, `applyZoomAndPan`, `fitGrid`) across both button and pinch/pan gesture paths.

### OpenGL ES 2.0, PBR & QA
- Added aspect-preserving GLES2 uploads (`GlTextureLayout` POT periodic gutters, `GL_MAX_TEXTURE_SIZE` and NPOT capability queries) plus `GLSurfaceView` `LifecycleEventObserver` resume/pause handling and GL context loss re-upload in `PbrMaterialRenderer` and `SeamlessPreviewRenderer`.
- Added independent 3×3 PBR Pre-Tiling QA diagnostics (`PbrPreTilingQa` value + edge-gradient continuity across all 5 maps, never fed back into map generators), linear-light `AlbedoProcessor` levels clamping, resolution-aware `NormalMapGenerator` gradients, `ContentScale.Fit` on thumbnails, responsive `PbrScreen` breakpoints, and 2D pinch-zoom/pan inside the Lightbox.
- Expanded `SeamlessStudioTestSuite.kt` with JVM regression tests `test21`–`test26` (26 tests total). Pending fresh Android CI execution of `./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`.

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

- Replaced launcher and in-app branding with the custom Stonehenge "S" app logo across adaptive icons (`mipmap-anydpi-v26` + `#5CCBEB` sky background + feathered `drawable-nodpi/ic_launcher_foreground.png`), legacy `mdpi`–`xxxhdpi` square/round mipmaps, `MainActivity` top-bar badge (`drawable-nodpi/app_logo.png`), and the web workspace preview (`index.html`, `src/App.tsx`).
- Updated `SeamlessPreviewRenderer.evalSeamless` so vertical wrap blending averages left/right opposites before vertical mixing, preserving four-corner symmetry in the live GPU preview.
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

## [Unreleased] — required Capture/Edit transform feature specified (2026-11-29)

### Planned — documentation handoff only
- Added a required shared, non-destructive image transform workflow to the active task: manual scale, rotation and position adjustment in both Capture and Edit before PBR handoff.
- Specified full-resolution Capture alignment, imported-image support, EXIF/sensor orientation handling, explicit fit/cover/fill bounds, immutable originals, WIP persistence, revision invalidation and a single transformed canonical source for all five PBR maps.
- Added implementation sequence and JVM/device acceptance tests. **No Kotlin source or UI implementation is claimed by this documentation update.** The existing test22 PBR QA failure remains an active blocker.


## 2026-11-30 — Android CI Run #32 green; 34-test Capture/Edit and PBR suite

- Fixed WBMP MIME classification ordering so WBMP is not caught by the generic BMP substring check.
- Corrected the transform revision regression test to compare pre-transform and post-transform revisions.
- Corrected the synthetic periodic-gradient QA fixture amplitude without relaxing production QA thresholds.
- Reconciled opposite normal-map output boundary pairs using their channel-wise average to maintain equal wrap samples.
- Verified [Android CI Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143): all 34 JVM tests, lint, debug/release APK builds, release AAB, APK signing verification and artifact upload succeeded.
- CI/test signing is not production signing. Physical-device CameraX/GLES/SAF validation remains outstanding.


## 2026-11-30 — Android N-panel, appearance, About and desktop project foundations

### Android
- Added saved Perspective/Orthographic camera mode and adjustable FOV.
- Replaced the four-corner PBR workspace with one responsive N-panel, dual edge triggers in supported landscape, and a bottom sheet in portrait.
- Added per-map centred 2D preview with fit, zoom/pan, checkerboard and pixel dimensions.
- Added five theme tokens, interface artwork setting, accent input and About contact actions.
- Fixed adaptive launcher mapping to the supplied PNG with a unique drawable resource name.
- These source changes require current CI verification and physical-device checks.

### Cross-platform project layout
- Added root project boundary and shared PBR/material-format documentation.
- Added PBR-WEB as an independent direct-development project with a single-file offline HTML build.
- Added PBR-WINDOWS as an independent WPF project with manual-only, disabled-by-default workflow.
- No shared executable code is permitted between the three products.


## 2026-12-01 — Android CI #56/#57 Kotlin syntax investigation

- Investigated two consecutive failed Android CI runs: [#56](https://github.com/dvs-studio/seamless-cam/actions/runs/46629350662) and [#57](https://github.com/dvs-studio/seamless-cam/actions/runs/46632667537).
- Both fail debug and release Kotlin compilation with `MainActivity.kt:425:1 — Syntax error: Expecting a top level declaration`.
- Root cause identified: an extra closing brace after the screen-rotation `IconButton` in `TopWorkspaceBar()`, prematurely closing the inner toolbar `Row` before the Appearance and About buttons. Introduced in commit `5bab7b9`.
- Recommended source fix and exact verification sequence are recorded in `BUILD_DIAGNOSTICS.md`, `BUILD_AND_RELEASE.md`, `DEVELOPMENT.md` and `AGENTS.md`.
- **Documentation-only update:** Kotlin source and workflow YAML have not been changed. CI remains failing until the redundant brace is removed and a fresh run passes.


## 2026-12-02 — Android CI compile investigation

- Investigated [Android CI run #46859233578](https://github.com/dvs-studio/seamless-cam/actions/runs/46859233578), commit `bd6cc1d9ca7dbf12ba622d6347abf06ac8d2a1e0`.
- Confirmed five unresolved Kotlin references caused by Edit-layer code calling `PixelBuffer.deepCopy()` and `PixelBuffer.resized()`, while `PixelBuffer.kt` currently provides `copy()` and `resizeBilinear()`.
- Documented the minimal compatibility-alias repair, periodic-resize and alpha-preservation requirements, regression tests and debug/release verification sequence in `BUILD_DIAGNOSTICS.md` and `AGENTS.md`.
- **Documentation only:** Kotlin source and Gradle/workflow configuration have not been changed; the current Android CI remains failed pending source repair and a fresh successful run.
