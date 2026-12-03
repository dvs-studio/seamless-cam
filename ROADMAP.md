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
- **Verified commit `a33ab4f`:** [Android CI Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143) passed the 34-test suite, lint, debug/release APKs, release AAB, signature verification, and diagnostics upload. That run does not verify later source commits.

See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the exact run IDs and verification checklist.

## Known limitations and future enhancements

- **Displacement geometry:** Under the OpenGL ES 2.0 baseline, geometric vertex tessellation is unavailable; surface depth is rendered via 8-step Steep Parallax Occlusion Mapping, while full-resolution grayscale Displacement maps are exported for desktop DCC/game engines.
- **Device verification:** Physical CameraX/GLES behaviour still requires testing on representative API 24 and API 34+ hardware.
- **Future work:** Instrumented Espresso/CameraX benchmark tests, optional GLES 3.0 hardware path, and custom HDRI environment presets.

## Implemented UI, WIP Recovery & QA Audit Upgrades (2026-11-30, pending Android CI)

- [x] **Pause & Inspection Consistency (`StudioModels.kt`, `StudioViewModel.kt`, `CommonControls.kt`):** Aspect-aware `PauseInspectState.resetView(viewportAspect, tileAspect)` so wide viewports never expose blank edges on reset; `InspectionControlsBar` gates `Create PBR` on canonical readiness.
- [x] **Edit Source/Crop/Canonical Clarity (`EditScreen.kt`):** Added `EditWorkflowStageHeader` (`Source → Crop/Xform → Seamless → PBR` + dimensions + revision), labeled crop-mode 3×3 preview explicitly as `GLSL 3×3 ESTIMATE`, showed `PROCESSING CPU SEAMLESS…` vs `CANONICAL CPU 3×3 • rev N`, and disabled `To PBR` until canonical output is ready.
- [x] **PBR Responsive Workstation & Interactive QA (`PbrScreen.kt`):** Computed `usableCenterWidth` for the 4-corner layout, added a narrow-portrait horizontal quick-map strip, showed `Generating…` / `Stale` / `Current • rN` badges, added Lightbox `Fit` & `1:1` toggles, and upgraded `PreTilingQaDialog` with per-axis pass/fail metrics, tap-to-inspect zoomable 3×3 atlases, and direct per-map `Adjust` / `Regenerate` actions.
- [x] **Projects & Startup WIP Recovery (`ProjectsScreen.kt`, `MainActivity.kt`, `StudioViewModel.kt`):** Added startup `Resume WIP` / `Discard WIP` dialog + active WIP card, search/sort (`Newest` / `Name A–Z`), delete/discard confirmation dialogs, and scrollable `TopWorkspaceBar` tabs with WIP/processing dots.
- [x] **Pure-JVM Verification Expansion (`SeamlessStudioTestSuite.kt`):** Added `test35_pauseInspectResetAndWideLandscapeZeroBlankCoverage` and `test36_wipStageTransitionsAndStaleRevisionRejection` (**36 tests total**).
- [ ] Run fresh Android CI (`./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`) and physical-device checks for CameraX alignment, Photo Picker/SAF formats, gestures, GLES context restoration, and orientation.

## Implemented TopWorkspaceBar Repair, POM Relief, Edit H/V Repeat, PNG Alpha & Perspective Pins (2026-12-01, pending Android CI)

- [x] **CI Compile Repair (`MainActivity.kt`):** Removed stray brace in `TopWorkspaceBar()` after rotation `IconButton` (CI runs #56/#57), preserving JDK 17 / Gradle 8.13 / AGP 8.10.1 / Kotlin 2.2.10 / signing.
- [x] **Restored Calibrated GLES2 POM Relief (`PbrMaterialRenderer.kt`, `PbrScreen.kt`, `StudioModels.kt`, `StudioViewModel.kt`):** Removed `0.08f` hidden multiplier, added On/Off switch, Relief Amount, Midpoint, `Low`/`Med`/`High` adaptive ray-march steps, exact zero bypass, preview height resolution indicator, and persistent POM-vs-geometry tooltip isolated from CPU height-map regeneration.
- [x] **Edit Independent H/V Repeat & PNG Alpha Preservation (`PixelBuffer.kt`, `SeamBlender.kt`, `AlbedoProcessor.kt`, `PbrPreTilingQa.kt`, `SeamlessPreviewRenderer.kt`, `EditScreen.kt`, `PbrScreen.kt`):** Independent `Repeat H` / `Repeat V` switches (`1..5`) decoupled from `pbrUvTiling`; fringe-free premultiplied RGBA resampling & QA; Checker/Grey/Dark/Light backdrop; JPEG Albedo alpha warning.
- [x] **4-Corner Planar Perspective Pins (`PerspectivePinEngine.kt`, `SeamlessProcessor.kt`, `EditScreen.kt`, `StudioViewModel.kt`):** Convex/non-crossing homography validator, 3×3 solver, inverse bicubic rectifier, 48.dp handles, zoom/pan, Undo/Redo, Before/After, Fit, Reset, Lock Aspect + numeric W×H, transparent-outside toggle, planar caveat tooltip, and no silent blending.
- [x] **Pure-JVM Verification (`SeamlessStudioTestSuite.kt`):** Extended suite to **42 tests** (`test37`–`test42`); awaiting fresh GitHub Actions Android CI run.

## 2026-11-30 — next cross-platform phase

Android source changes committed: persistent Perspective/Orthographic camera and FOV; responsive single N-panel with dual-trigger landscape edges; per-tab centred 2D map preview; five material themes; image-skin toggle/opacity/custom accent; About dialogue; adaptive launcher mapping. They still require a fresh successful CI result for the exact head commit and physical device validation.

Next engineering phase:
- MatCap and equirectangular environment preview modes across all three products.
- Roughness-aware HDRI prefiltering and explicit resource budgets.
- Versioned .ssmat interchange project with portable texture paths and metadata.
- Full undo/redo command history; safe autosave; workspace presets; preview lighting presets; before/after comparison; advanced-control collapse; persistent tooltips.
- Web and Windows independent implementations validated against Android output fixtures, not shared executable source.

PBR-WEB is direct-development only with one-file offline output and no GitHub Actions. PBR-WINDOWS is a WPF app with a manual Windows workflow disabled by default.


## Edit-mode layer painting tools — 2026-12-02 (implemented in source; cross-platform & external runtime gates noted)

See [docs/EDIT_LAYER_TOOLS_SPEC.md](docs/EDIT_LAYER_TOOLS_SPEC.md):

- [x] **Android / SEAMLESS-CAM:** Added `EditLayerEngine.kt` layer editor in Edit mode (`EditScreen.kt`, `StudioViewModel.kt`, `ProjectRepository.kt`) with layer stack, create/rename/duplicate/delete/reorder, visibility, and lock/unlock controls (`test47`, `PixelBuffer.deepCopy()` / `PixelBuffer.resized()` CI compile repair + `test49`–`test50`, pending Android CI).
- [x] **Android / SEAMLESS-CAM:** Added brush eraser clearing alpha on the selected unlocked layer while preserving other layers and immutable original source (`test48`, pending Android CI).
- [x] **Android / SEAMLESS-CAM:** Added clone-stamp brush with source-point selection, stable per-stroke offset sampling, adjustable size/hardness/opacity, explicit Active vs Visible Composite modes, and seamless edge wrapping (`test48`, pending Android CI).
- [x] **Android / SEAMLESS-CAM:** Integrated paint/erase/clone strokes with undo/redo, WIP/project layer persistence, and canonical visible-layer composite handoff at Edit-to-PBR (`PbrScreen.kt`, `StudioViewModel.kt`).
- [x] **Windows / PBR-WINDOWS:** Implemented `Services/EditLayerEngine.cs`, `MainViewModel.cs` layer/brush bindings, `MainWindow.xaml` & `MainWindow.xaml.cs` layer CRUD, lock guards, eraser, wrap-aware clone stamp, `.ssproj.json` persistence, and visible-composite PBR handoff (pending external `.NET 10` Windows build/runtime).
- [x] **Web / PBR-WEB:** Implemented `EditLayerStack`, Lock, Eraser, Clone Stamp, IndexedDB WIP persistence, editable JSON project save/restore, `pointercancel` rollback, and canvas reticles (`pbr-core.js`, `app.js`, `index.template.html`; verified by 12/12 Node unit tests & single-file build; browser GPU check pending).
- [ ] Run fresh Android CI (`./gradlew --no-daemon clean :app:compileDebugKotlin :app:compileReleaseKotlin testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`), Windows `.NET 10` build/WebView2 runtime, and desktop/mobile `file://` Chromium/Firefox acceptance checks.


## Shared .ssmat / .zip package unification and Blender importer — 2026-12-02 (implemented in source & unit-tested on Web/Blender; external Blender/Android CI gates pending)

- [x] Finalized canonical ZIP package contract so `.ssmat` and `.zip` share identical internal `manifest.json` + semantic paths regardless of extension rename.
- [x] Implemented `blender-addon/` (`seamless_studio_importer/`) with single `.ssmat`/`.zip` selector, batch import, ZIP-signature/security validation, canonical manifest + legacy Android ZIP readers, generic thumbnail fallback, channel reassignment review UI, Principled BSDF wiring, and optional Image Titan adapter; built `blender-addon/dist/seamless_studio_importer.zip` and passed 6/6 Python unit tests.
- [x] Updated Android exporter & importer (`MaterialExporter.kt`, `ProjectRepository.kt`, `StudioViewModel.kt`) to write `.ssmat` and `.zip` via one canonical writer, embed optional legacy compatibility entries, and read both canonical + legacy ZIPs (`test43`–`test45`, pending Android CI).
- [x] Added off-screen GLES2 RGBA 360° sphere thumbnail capture in `PbrMaterialRenderer.kt` with transparent background, vertical row flip (`test46`), GL state restoration, resource cleanup, and non-blocking export fallback.
- [ ] Run external release gates: Blender 3.0–3.6+ GUI import verification, fresh Android CI suite (`test01`–`test50`), and physical Android low-memory & recent device off-screen FBO thumbnail capture tests.

Full implementation brief: [docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md](docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md).

