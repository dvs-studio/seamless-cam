# Conversation & Requirement History — Seamless Texture Studio

This log preserves every user request, clarifying decision, architecture milestone, and verification status across the full development history of **Seamless Texture Studio**.

---

## Session 0 — Initial Native Android Specification (`2026-11-26`, `v1.0.0`)
- **User Specification (`Paste_November_26__2026_-_12_53PM_3541eb21`):**
  - Build a native Android Studio project in Kotlin, Jetpack Compose, CameraX, and OpenGL ES 2.0 (minSdk 24, compile/targetSdk 36) — not a web/PWA replacement.
  - Core workflow: live 3×3 CameraX tiled preview, periodic curl/FBM noise deformation + Levels 0–5 seam blending, pause/inspect (3×3 through 13×13) without auto-resume on exit, non-destructive photo import/crop, five deterministic PBR maps (Albedo, Normal, Displacement, Roughness, Metallic), interactive GGX + Steep POM 3D viewer (Cube/Sphere/Plane), local project storage, and individual/ZIP export.
- **Outcome:** Initial Kotlin/Compose architecture, `processing/core/` pure-JVM pipeline, PBR generators, OpenGL ES 2.0 renderers, and initial JVM test suite created.

---

## Conversation 1 & 2 — Android 14 APK Signing Certificate
- **User Request:** Installing the built main/release APK on Android 14 failed with *"the parser did not find any certificates in the apk"* while the debug APK installed cleanly. Requested a temporary test signing certificate so main/release APKs install cleanly for testing until a production keystore is configured.
- **Clarifying Answers:**
  - *Temporary signing method:* Generate a temporary test certificate in CI (`.github/workflows/android.yml`) and fallback to debug signing in local Gradle (`app/build.gradle.kts`) when production signing secrets are unset.
  - *Installable APKs:* Both debug and main/release APKs must carry valid APK Signature Scheme v2/v3 certificates (`apksigner verify` checked in CI).
- **Outcome:** Added temporary PKCS12 CI signing + Gradle fallback + `apksigner verify` verification step (documented in `BUILD_AND_RELEASE.md` & `ANDROID_COMPATIBILITY.md`).

---

## Conversation 3, 4 & 5 — PBR Lightbox, Orientation Toggle, 3×3 Controls, Orbit & Two-Step Capture
- **User Requests & Clarifying Answers:**
  1. **PBR Control Lightbox:** Make PBR accordion controls open as a **lower-bottom-center lightbox** (`PbrBottomCenterLightbox`) where tapping outside closes it, the **2D preview lives inside the lightbox** (pinch-zoomable with Fit), and the **3D PBR viewport scales cleanly above it** for live previewing on both phones and tablets.
  2. **Orientation Lock Toggle:** Add a top-bar UI button (`MainActivity.kt`) toggling Portrait vs. Sensor Landscape orientation lock cleanly without losing OpenGL/CameraX state.
  3. **3×3 Grid & Capture Mirror Controls:** Move configurable **3×3 border width (`0 px` = borders off)**, **border opacity**, **surrounding tile brightness**, **X mirroring**, **Y mirroring**, quality, flash, timer, and pinch-zoom reset into a dedicated Capture **Options** dialog (`CameraSettingsDialog`), brightening the default surrounding tiles.
  4. **PBR 3D Viewport Top Distortion & Orbit:** Eliminate polar angle locking via an orthonormalized **360° trackball orbit**, mitigate grazing/top-edge UV tearing with horizon-attenuated 8-step Steep POM, support **pinch-to-zoom** out/in, and expose **1×–4× non-destructive UV surface tiling**.
  5. **Two-Step Capture Confirmation:** Enable live CameraX **pinch-to-zoom**, and make the Capture shutter button **pause/freeze the captured frame for 3×3 inspection** (`Retake` or `Proceed to PBR`) before entering the PBR studio.
- **User Approval:** Confirmed plan (*"Proceed"*).

---

## Conversation 6, 7, 8, 9 & 10 — App Logo Recovery, MD Audit Fixes, `test22` PBR QA Repair & Non-Destructive Capture/Edit Transform
- **User Requests:**
  - Supplied exact Stonehenge **"S"** artwork (`Gemini_Generated_Image_xwzz9hxwzz9hxwzz_4a304a74.jpg`) as the real app launcher & top-bar logo (replacing the generic vector and `"STS"` badge).
  - Directed the agent to read **all `.md` files** (`AGENTS.md`, `AI_STUDIO_HANDOFF.md`, `README.md`, `ROADMAP.md`, `DEVELOPMENT.md`, `BUILD_AND_RELEASE.md`, `ANDROID_COMPATIBILITY.md`, `IMAGE_PROCESSING.md`, `PBR_SYSTEM.md`, `BUILD_DIAGNOSTICS.md`, `CHANGELOG.md`, `docs/RECOVERY_AND_REPAIR_PLAN.md`) and execute the logged bug fixes, QA repairs, and required feature additions.
- **Bugs, Audits & Features Executed:**
  1. **Launcher & Top-Bar Logo (`app_logo.png`, `ic_launcher_foreground.png`, `MainActivity.kt`, web preview):** Applied the exact supplied Stonehenge "S" artwork across adaptive icons (`#5CCBEB` sky), legacy mipmaps, top app bar, and web workspace.
  2. **CI Build & Level 5 Boundary History (`BUILD_DIAGNOSTICS.md`):** Preserved `TileableNoise.HASH_COORDINATE_MULTIPLIER = -7046029254386353131L` (fixes CI #1–#8), `SeamBlender.enforcePeriodicBoundaryEquality` (fixes CI #10, verified in CI #12), and `AspectRatioOption.RATIO_4_3` (fixes CI #16).
  3. **Active CI #17 `test22` & Signed-Gradient `PbrPreTilingQa` Repair:**
     - Fixed `PeriodicDeformation.applyPeriodicDeformation(wrapEdges = (seamBlendLevel == 0))` so raw unblended crops do not smear across opposite edges before `SeamBlender` runs.
     - Fixed `SeamBlender.applyMultiscaleSeamBlend` high-frequency cross-fade `strength = 1.0f` (removing the 1px `0.5f` vs `0.4f` V-cusp discontinuity that broke `Normal` map gradient continuity).
     - Replaced `PbrPreTilingQa.maxChannelDiffSigned` (which mistakenly subtracted unsigned `abs()` values) with true signed per-channel edge slope comparison (`maxChannelSignedSlopeDiff`), calibrated the signed gradient limit (`36.0f` for 2-octave Nyquist FBM noise in `Roughness`), and added `PbrQaReport.formatDetailedSummary()`.
     - Added `test27` (signed V-cusp / RGB-kink / equal-slope checks) and `test28` (dimension/revision parity & strict 3×3 atlas isolation from map generators).
  4. **Pause/Inspect, Canonical Parity, GLES2 Non-Square Layout & WIP Recovery:**
     - Unified post-crop Edit preview & PBR source on the canonical CPU `SeamlessProcessor` output (`bypassSeamless = true` + `Before`/`After` raw comparison) and propagated `CancellationException`.
     - Connected `PauseInspectState.computeRequiredRepetitionCount` across both button and pinch/pan gesture paths (`test24`), allowed zoom-out immediately on pause, and kept instant 3×3 restoration without camera auto-resume.
     - Added aspect-preserving `GlTextureLayout` POT periodic gutters (`test21`), GL context loss re-upload, responsive `PbrScreen` breakpoints, `ContentScale.Fit` map thumbnails, and atomic `WipManifest` + `RevisionGuard` recovery (`test25`).
  5. **Shared Non-Destructive Image Transform Before PBR (Capture & Edit):**
     - Implemented `ImageTransformSpec`, `TransformFillPolicy` (`COVER_FILL`, `FIT_MIRROR`, `FIT_CLAMP`), pure-JVM single-pass `ImageTransformEngine` (no black corners, no aspect stretch, no cumulative resampling), GLES2 live shader uniforms (`SeamlessPreviewRenderer`), full-resolution capture transform (`StudioViewModel.processFullResolutionCaptureFile`), `ImageTransformControlsPanel` in `CaptureScreen` & `EditScreen` (sliders, ±90° turn buttons, multi-touch Crop vs. Transform gestures, `Reset`/`Original`/`Cancel`/`Confirm`), WIP/project persistence, and tests `test29`–`test33`.

---

## Conversation 11 — Unrestricted Multi-Format Image Support & Conversation MD Documentation (`2026-11-30`)
- **User Request:**
  - *"Update the relevant MD files and verify that you've added multi image format support for image editing regardless of naming or file format (usually all image format that Android can view should be supported without restriction) if not complete that side and add every conversation into the conversation MD files and the relevant MD files."*
- **Code Audit Findings & Fixes Completed:**
  1. **Removed Pre-Decode Container Restrictions (`ImageFormatSupport.kt` & `BitmapBridge.kt`):** Previously `BitmapBridge.decodeUriDetailed` rejected `UNKNOWN` containers upfront before attempting Android's platform decoders, only tried `ImageDecoder` on API 28+ without falling back to `BitmapFactory`, and opened `ContentProvider` URIs up to 4 times. Updated `ImageFormatInspector` to detect additional formats (`ICO`, `WBMP`, `TIFF/DNG`, extended `HEIF`/`AVIF` brands, ignore `application/octet-stream` / wrong MIME hints) and keep `shouldAttemptPlatformDecode(...) == true` unconditionally. Updated `BitmapBridge.decodeUriDetailed` to spool each `content://` URI **once** to a seekable temp cache file (cleaned up in `finally`), decode with `ImageDecoder` (API 28+) **with automatic fallback to `BitmapFactory` + single-pass `ExifInterface`** + safe `Canvas` `ARGB_8888` conversion, and resolve final format names from the decoder's `mimeType` / `outMimeType`.
  2. **Unrestricted File Picker in `EditScreen.kt`:** Updated SAF `OpenMultipleDocuments` calls (`Browse Files (Any Name / Format)`, `Files`, and Photo Picker fallback) from `arrayOf("image/*")` to `arrayOf("*/*")` so image files stored without extensions or with generic provider MIME types (`application/octet-stream`) can always be picked and decoded by content.
  3. **Multi-Import Promotion Resilience (`StudioViewModel.kt`):** Updated `importMultiplePhotos` so if a batch contains trailing unreadable/non-image files, the last *successfully decoded* image still promotes to the active Edit WIP while earlier valid items save to Projects (keeping RAM bounded to 1 active bitmap at a time).
  4. **Unit Test Coverage (`SeamlessStudioTestSuite.kt`):** Added `test34_unrestrictedFormatInspectionIgnoresExtensionAndWrongMime` (34 tests total).
  5. **Documentation Sync:** Created this `CONVERSATION_HISTORY.md` and updated `README.md`, `AI_STUDIO_HANDOFF.md`, `ANDROID_COMPATIBILITY.md`, `BUILD_AND_RELEASE.md`, `BUILD_DIAGNOSTICS.md`, `CHANGELOG.md`, `DEVELOPMENT.md`, `IMAGE_PROCESSING.md`, `PBR_SYSTEM.md`, `ROADMAP.md`, and `AGENTS.md`.

---

## Conversation 12 — Run #32 Verification & Full MD Audit Fixes Execution (`2026-11-30`)
- **CI Milestone (External User Commit `a33ab4ffe022c72115ee5e5a823c7269a4822391`):**
  - [Android CI Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143) **PASSED** across all 34 JVM tests (`test01`–`test34`), `lintDebug`, `assembleDebug`, `assembleRelease`, `bundleRelease`, `apksigner verify`, and diagnostics artifact upload (incorporating `NormalMapGenerator` wrap edge-pair averaging, `ImageFormatSupport` WBMP-before-BMP detection, and calibrated synthetic QA test bounds).
- **User Request:**
  - *"read all the md files and execute the fixes"*
- **Executed Audit Fixes & Upgrades:**
  1. **Pause / Inspect & Reset Aspect Coverage (`StudioModels.kt`, `StudioViewModel.kt`, `CommonControls.kt`):** Added `PauseInspectState.resetView(viewportAspect, tileAspect)` so `resetInspectionView()` recomputes repetition counts for wide landscape and portrait ratios without exposing blank edges; added `useFrameEnabled` readiness gating to `InspectionControlsBar`.
  2. **Edit Stage Clarity & Canonical Readiness (`EditScreen.kt`, `StudioViewModel.kt`):** Added `EditWorkflowStageHeader` (`Source → Crop/Xform → Seamless → PBR`, original filename, detected format, dimensions, source revision), explicitly labeled crop-mode 3×3 preview as `GLSL 3×3 ESTIMATE`, surfaced `PROCESSING CPU SEAMLESS…` vs `CANONICAL CPU 3×3 • rev N`, and gated `To PBR` / `Create PBR` while CPU canonical output is stale/computing.
  3. **PBR Responsive Breakpoint, Revision Telemetry & Interactive 3×3 QA (`PbrScreen.kt`, `StudioViewModel.kt`):** Measured `usableCenterWidth` for the 4-corner layout, added a compact horizontal quick-map strip on narrow portrait widths (`< 400.dp`), tracked `generatingMaps`, `activePbrRevision`, and `isPbrStaleForSource` badges, added Lightbox `Fit` & `1:1` quick-zoom toggles, and upgraded `PreTilingQaDialog` with per-axis H/V `✓`/`⚠` numeric stats, tap-to-inspect zoomable 3×3 QA atlases (`Fit` / `2×` / `4×` + pinch/pan), and per-map `Adjust` & `Regenerate` buttons.
  4. **Startup WIP Decision & Project Library Safety (`MainActivity.kt`, `ProjectsScreen.kt`, `StudioViewModel.kt`):** Replaced silent auto-restore with a non-destructive `RecoverableWipStartupDialog` (`Resume WIP` vs `Discard WIP`) while never letting the background starter clobber saved WIP on disk; added Active WIP banner, Search + Sort (`Newest` / `Name A–Z`), and explicit Delete / Discard WIP confirmation dialogs in `ProjectsScreen`; made `TopWorkspaceBar` horizontally scrollable with WIP/processing dots.
  5. **Regression Tests (`SeamlessStudioTestSuite.kt`):** Added `test35_pauseInspectResetAndWideLandscapeZeroBlankCoverage` and `test36_wipStageTransitionsAndStaleRevisionRejection` (**36 pure-JVM tests total**).
  6. **Documentation Sync:** Updated `README.md`, `ROADMAP.md`, `AI_STUDIO_HANDOFF.md`, `BUILD_DIAGNOSTICS.md`, `CHANGELOG.md`, `DEVELOPMENT.md`, and this `CONVERSATION_HISTORY.md`.

---

## Conversation 13 — CI #56/#57 Compile Repair, POM Relief Restoration, Edit H/V Repeat, PNG Alpha & Perspective Pins (`2026-12-01`)
- **User Requests & Spec Context:**
  - Read all `.md` files (including `AGENTS.md`, `BUILD_DIAGNOSTICS.md`, `docs/PROJECT_BOUNDARIES.md`, and `docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md`) and execute the Android-targeted bug fixes and feature upgrades cleanly without modifying `PBR-WEB/` or `PBR-WINDOWS/`.
- **Fixes & Features Implemented (Android Project):**
  1. **`MainActivity.kt` CI Compile Repair (#56/#57):** Removed the stray `}` after the screen-rotation `IconButton` in `TopWorkspaceBar()` so Appearance and About remain inside the inner toolbar `Row`, leaving JDK 17 / Gradle 8.13 / AGP 8.10.1 / Kotlin 2.2.10 / signing unchanged.
  2. **PBR Displacement / POM Restoration (`PbrMaterialRenderer.kt`, `PbrScreen.kt`, `StudioModels.kt`, `StudioViewModel.kt`):** Removed hidden `heightScale * 0.08f` attenuation; retained GLES2 `parallaxOcclusionMap()`; added calibrated `PbrReliefSettings`, On/Off toggle, live Depth Amount & Midpoint sliders isolated from `HeightMapGenerator` regeneration, `Low`/`Med`/`High` adaptive constant-bound GLES2 ray-march samples, exact zero-relief bypass, grazing clamp, shared `fract(uv)` across all 5 channels, preview height resolution indicator, and persistent POM-vs-geometry disclaimer.
  3. **Edit-Mode Independent H/V Repeat & PNG Alpha Preservation (`PixelBuffer.kt`, `SeamBlender.kt`, `AlbedoProcessor.kt`, `PbrPreTilingQa.kt`, `SeamlessPreviewRenderer.kt`, `EditScreen.kt`, `PbrScreen.kt`):** Added independent `Repeat H` / `Repeat V` switches (`tileCountX`/`tileCountY` 1–5) clamped on disabled axes and isolated from `pbrUvTiling`; fixed alpha-wiping across resampling (premultiplied-alpha bilinear + Catmull-Rom bicubic), `SeamBlender`, `AlbedoProcessor`, and `PbrPreTilingQa`; added configurable `Checkerboard` / `Grey` / `Dark` / `Light` backdrop + checker scale and JPEG Albedo transparency warning.
  4. **Four-Corner Perspective Pins (`PerspectivePinEngine.kt`, `SeamlessProcessor.kt`, `MaterialExporter.kt`, `EditScreen.kt`, `StudioViewModel.kt`):** Implemented pure-JVM homography validation, 3×3 solver, and inverse bicubic rectifier with interactive `48.dp` corner handles, quad/grid overlay, zoom/pan, Undo/Redo, Before/After, Fit, Reset, Lock Aspect + numeric W×H, transparent-outside fill toggle, planar caveat tooltip, and no silent seam blending.
  5. **Tests & Doc Cleanup (`SeamlessStudioTestSuite.kt`, root/`docs/` `.md`):** Extended pure-JVM suite to **42 tests** (`test37`–`test42`); removed stray `undefined` line-1 prefixes from `.md` files and synced Android docs/changelogs.

---

## Conversation 14 — PBR-WEB Complete Rebuild, Nano Banana 2.1 Icons, PBR-WINDOWS Upgrades & Full Verification (`2026-12-01`)
- **User Requests:**
  - Read all `.md` files across the repository and complete all remaining bug fixes and outstanding tasks documented in the respective `.md` files (`PBR-WEB/`, `PBR-WINDOWS/`, and docs).
- **Executed Implementations:**
  1. **`PBR-WEB/` Pixel Engine & `.ssmat` (`src/pbr-core.js`):** Implemented zero-DOM Android-parity `makeBaseColor`, `makeHeight`, `makeNormal` (Scharr/Sobel, OpenGL `+Y` / DirectX `-Y`, periodic edge equality), `makeRoughness`, `makeMetallic` (`TileableNoise` FBM), zero-safe `finiteNumber` parameter handling, premultiplied-alpha bilinear/Catmull-Rom bicubic resampling, cosine `blendSeams`, convex/non-crossing `validateQuad` / `solveHomography` / `rectifyPerspectivePins`, `evaluateEdgeQa`, cooperative cancellable `scheduleChunkedMaps`, and Stored-ZIP `.ssmat` reader/writer enforcing `docs/SHARED_MATERIAL_FORMAT.md` security bounds.
  2. **`PBR-WEB/` WebGL2 Renderer (`src/gl-preview.js`) & UI (`src/index.template.html`, `src/app.css`, `src/app.js`):** Built two-workspace UI (`Edit Tile` & `PBR Studio`) supporting multi-format image import (`image/*` magic-byte + dimension checks up to 2K working size), independent Edit H/V repeat (`1..5`), Checkerboard/Grey/Dark/Light backdrops, draggable Perspective Pins, `Sphere`/`Cube`/`Plane` + `Perspective`/`Orthographic`, calibrated adaptive `parallaxOcclusionMap()`, view-space MatCap & HDRI preview controls, real Fit/1:1/pan/zoom, contrast-aware `--accent`/`--accent-fg`, collapsible inspector, Undo/Redo, Export All PNGs, and autosave recovery.
  3. **`PBR-WEB/` Nano Banana 2.1 Icons & Single-File Build:** Generated 40 monochrome tool glyphs via `generate_image`, converted and validated each to `128x128` RGBA transparent PNG masks (`assets/icons/*.png`), fixed a false-positive JS `revokeObjectURL(url)` match in `tools/build-single-file.mjs`, and built deterministic byte-identical `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html`.
  4. **`PBR-WEB/tests/pbr-core.test.mjs`:** Added and ran 9 unit test suites covering all algorithms, zero-value edge cases, premultiplied alpha, Perspective Pins, Edge QA, `.ssmat` ZIP security, and chunked cancellation (**all 9 passed**).
  5. **`PBR-WINDOWS/` Upgrades:** Completed C#/XAML/WebView2 JS implementation (`PerspectivePinEngine.cs`, `PreviewMessage.cs`, `PreviewBridge.cs`, `MainViewModel.cs`, `MainWindow.xaml`, `MainWindow.xaml.cs` with `EditTileImage`-aligned pin handles and expanded multi-format MIME checks, plus `Assets/Preview/preview.js` with `Sphere`/`Cube`/`Plane`, `Persp`/`Ortho`, view-space MatCap, and calibrated POM).
  6. **Documentation Cleanup:** Cleaned stray `undefined` headers and updated `FEATURE_INDEX.md`, `CODE_BOOKMARKS.md`, `CHANGELOG.md`, `PBR_ENGINE.md`, `ARCHITECTURE.md`, `TESTING.md`, and `COMPLETION_AUDIT_AND_REBUILD_PLAN.md` across `PBR-WEB/` and `PBR-WINDOWS/`.

---

## Conversation 15 — Blender Importer Add-on, Canonical `.ssmat`/`.zip` Unification, Sphere FBO Thumbnail, Edit Paint Layers & `PBR-WEB` Icon Rebuild (`2026-12-02`)
- **User Requests:**
  - Read all `.md` files and complete every assigned project and outstanding task (`docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md`, `docs/SHARED_MATERIAL_FORMAT.md`, `docs/EDIT_LAYER_TOOLS_SPEC.md`, and `PBR-WEB` standalone icon packaging repair), strictly preserving `docs/PROJECT_BOUNDARIES.md` (zero shared executable code across Android/Windows/Web; zero changes to root Vite `src/`).
- **Executed Implementations:**
  1. **Blender Material Package Importer (`blender-addon/`):** Implemented `seamless_studio_importer/{archive_reader.py,preview_helper.py,image_titan_adapter.py,material_builder.py,__init__.py}` + `tools/build_addon_zip.py` + `tests/test_importer.py` + `README.md`. Supports unified `.ssmat`/`.zip` selection, batch import, canonical manifest + legacy Android ZIP parsing across extension renames, traversal/SHA-256 validation, neutral fallback icon, channel reassignment UI, Principled BSDF wiring, and optional Image Titan integration adapter. Built `blender-addon/dist/seamless_studio_importer.zip` (`19,973` bytes) and passed all **6** Python tests.
  2. **Android Companion (`app/` — pure-JVM tests `test43`–`test48`, pending external Android CI & device checks):**
     - Added `CanonicalMaterialPackage.kt`, updated `MaterialExporter.kt` / `ProjectRepository.kt` / `StudioViewModel.kt` to write `.ssmat` and `.zip` via one canonical writer and import both canonical + legacy ZIPs regardless of extension rename.
     - Added off-screen GLES2 RGBA 360° sphere thumbnail capture (`PbrMaterialRenderer.kt`) with transparent background, vertical row flip (`test46`), GL state restoration, resource cleanup, and non-blocking export fallback.
     - Added `EditLayerEngine.kt` + Edit layer stack/Lock/Eraser/Clone Stamp UI (`EditScreen.kt`), Undo/Redo, WIP/project layer persistence (`ProjectRepository.kt`, `StudioViewModel.kt`), and canonical visible-layer composite handoff to PBR (`PbrScreen.kt`). Left `MainActivity.kt` `TopWorkspaceBar()` and `parallaxOcclusionMap()` untouched.
  3. **`PBR-WEB` (`PBR-WEB/`):** Added pure-JS RGBA `EditLayerStack`, Lock guards, Eraser, wrap-aware Clone Stamp (`src/pbr-core.js`), pointer/touch strokes + `pointercancel` rollback + canvas reticles + exact inverse affine coordinate mapping + IndexedDB WIP autosave + editable project `.json` persistence (`src/app.js`, `src/index.template.html`, `src/app.css`). Expanded `tests/pbr-core.test.mjs` to **12 passing tests** and ran `node PBR-WEB/tools/build-single-file.mjs` cleanly, restoring all **49** embedded icon masks (`dataSlots=0`, `httpUrls=0`) in byte-identical `PBR-WEB/index.html` === `PBR-WEB/dist/Seamless-Studio-PBR.html`.
  4. **`PBR-WINDOWS` (`PBR-WINDOWS/`):** Added `Services/EditLayerEngine.cs` (BGRA32 layer stack, Lock, Eraser, wrap-aware Clone Stamp, `.ssproj.json` serialization), updated `ViewModels/MainViewModel.cs` (including `DisplayTitle` binding), and updated `MainWindow.xaml` / `MainWindow.xaml.cs` (toolbar Undo/Redo/Save/Load, brush strip, pointer reticle `BrushOverlayCanvas`, `Esc` cancellation, `Ctrl+Z`/`Ctrl+Y`, Clone source picking, visible-composite WebView2 handoff; fixed `ToggleLayerLock_Click` undo label polarity).

## Conversation 16 — Android CI `#46859233578` `PixelBuffer` Compile Repair & Static Cross-Check (`2026-12-02`)
- **User Request:**
  - Read all `.md` files (incorporating the new `2026-12-02` Android CI `#46859233578` diagnostics in `AGENTS.md`, `BUILD_DIAGNOSTICS.md`, `CHANGELOG.md`, and `README.md`) and execute every task.
- **Root Cause & Executed Repairs (`app/`):**
  1. **Added Missing `PixelBuffer` Compatibility Methods (`PixelBuffer.kt`):** Added `fun deepCopy(): PixelBuffer = copy()` and `fun resized(targetWidth: Int, targetHeight: Int): PixelBuffer = resizeBilinear(targetWidth, targetHeight)` directly inside `class PixelBuffer`, adding `require(targetWidth > 0 && targetHeight > 0)` validation inside `resizeBilinear()` while preserving periodic bilinear sampling, same-size independent `copy()`, and premultiplied-alpha preservation. Resolves all five compiler errors in `EditLayerEngine.kt` (`:97`, `:162`, `:186`, `:313`) and `StudioViewModel.kt` (`:3046`).
  2. **Lint & Cross-File Kotlin Verification (`MaterialExporter.kt`, `app/src/`):** Hardened `CanonicalPackageCodec.sha256Hex` with `Locale.US` and `it.toInt() and 0xFF`; audited all 35 Kotlin files for brace/paren balance, `Icons.Default.*` imports, and ViewModel/UI cross-references with zero remaining unresolved symbols.
  3. **Pure-JVM Regression Tests (`SeamlessStudioTestSuite.kt`):** Added `test49_pixelBufferDeepCopyAndResizedPeriodicAlphaOwnership` and `test50_editLayerStackDuplicateDeepCopyResizeAndManifestPersistence` (**50 tests total**), covering independent `IntArray` ownership, same-size resize independence, target dimensions, periodic border symmetry, alpha preservation, non-positive dimension rejection, `EditLayerStack` duplication/deep-copy/resize, and `WipManifest` / `SavedProjectRecord` persistence round-trips.
  4. **Documentation Sync:** Updated `AGENTS.md`, `BUILD_DIAGNOSTICS.md`, `README.md`, `CHANGELOG.md`, `ROADMAP.md`, `AI_STUDIO_HANDOFF.md`, and `CONVERSATION_HISTORY.md` honestly without claiming Android CI green prematurely.

---

## Current Build Verification Status
- **Verified Android CI Baseline (`a33ab4f` / `5e0f4174`):** [Android CI Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143) passed 34 pure-JVM tests; [CI #46770815229](https://github.com/dvs-studio/seamless-cam/actions/runs/46770815229) passed on `5e0f4174`. CI run `#46859233578` (`bd6cc1d9`) failed `:app:compileDebugKotlin` and `:app:compileReleaseKotlin` due to missing `PixelBuffer.deepCopy()` / `PixelBuffer.resized()`.
- **Latest Android Changes (50 tests, `test01`–`test50`):** `PixelBuffer` compatibility repair + static cross-checks completed; `./gradlew --no-daemon clean :app:compileDebugKotlin :app:compileReleaseKotlin testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`, `apksigner verify`, and physical-device checks remain **pending a fresh GitHub Actions run and device test** (JDK 17 / Android SDK unavailable in container).
- **`blender-addon/`:** `python3 blender-addon/tools/build_addon_zip.py` built `blender-addon/dist/seamless_studio_importer.zip` (`19,973` bytes) and `python3 -m unittest discover -s blender-addon/tests -v` **passed all 6 unit tests**. Interactive Blender 3.0–3.6+ GUI import test remains **pending on a Blender host**.
- **`PBR-WEB` Build & Tests:** All **12** Node unit tests (`node PBR-WEB/tests/pbr-core.test.mjs`), JS syntax checks (`node --check` on `pbr-core.js`, `gl-preview.js`, `app.js`), and deterministic single-file builds (`PBR-WEB/index.html` === `PBR-WEB/dist/Seamless-Studio-PBR.html`, `sha256: be2b290cd1ff2695341b01395772be9055c10cc7e76776345f4760c1ff0e3850`, `iconMasks=49`, `dataSlots=0`, `httpUrls=0`) **passed**. Offline `file://` Chromium/Firefox WebGL2 runtime test remains **pending on a browser host**.
- **`PBR-WINDOWS`:** `Assets/Preview/preview.js` passed `node --check`; `App.xaml` and `MainWindow.xaml` passed XML parsing; `.cs` files passed brace/paren balance verification. `.NET 10` (`net10.0-windows`) WPF compilation and WebView2 runtime test remain **pending on a Windows/.NET 10 SDK host**.
