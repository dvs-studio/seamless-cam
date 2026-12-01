# Development Handover Guide

## Architecture summary

Seamless Texture Studio follows unidirectional state flow (`StudioViewModel` -> `StateFlow<StudioUiState>` -> Jetpack Compose screens) backed by decoupled pure-Kotlin processing engines and OpenGL ES 2.0 renderers:

- `model/StudioModels.kt`: immutable serializable states and settings.
- `processing/core/`: pure JVM-testable pixel pipeline (`PixelBuffer`, `CropEngine`, `ImageTransformEngine`, `ImageFormatInspector`, `TileableNoise`, `PeriodicDeformation`, `SeamBlender`, `SeamlessProcessor`). No Android Bitmap dependency in this package.
- `processing/pbr/`: pure JVM-testable PBR map generators.
- `processing/android/BitmapBridge.kt`: single-open seekable temp spooling, unrestricted `ImageDecoder` + `BitmapFactory` fallback decoding, single-pass EXIF normalization, and PixelBuffer conversion.
- `camera/CameraXManager.kt`: CameraX Preview + ImageCapture.
- `gl/SeamlessPreviewRenderer.kt`: OpenGL ES 2.0 live camera and frozen-frame tiled preview.
- `gl/PbrMaterialRenderer.kt` and `gl/PbrMeshBuilder.kt`: interactive GGX/POM viewer.
- `storage/ProjectRepository.kt`: app-private project manifests, source images, and thumbnails.
- `export/MaterialExporter.kt`: map and ZIP export through MediaStore, legacy public directories, and SAF.

## Pause and inspection state machine

- Enabling Inspection pauses the camera and freezes the live OES frame; full-resolution capture is retained for the eventual processing step.
- Exiting Inspection immediately restores 3×3, zoom 1.0, and zero pan while preserving the paused camera state.
- Resume is explicit; leaving Inspection must not silently restart the camera.

## Android CI handover — 2026-11-29

Run #9 ([successful run](https://github.com/dvs-studio/seamless-cam/actions/runs/46203615884)) passed the previous 15-test state after the Kotlin hash literal correction.

The subsequent feature-upgrade run #10 ([failed run](https://github.com/dvs-studio/seamless-cam/actions/runs/46262043201)) compiled debug and release Kotlin successfully but failed one of 19 JVM tests: `test05_seamBlendingLevels0To5ReduceBoundaryDiscontinuity`, line 147. The new Level 5 relaxation pass was independently modifying opposite edges after cross-fading, so it could undo periodic equality.

Implemented in commit [`ca9d1a1`](https://github.com/dvs-studio/seamless-cam/commit/ca9d1a18a2c8f40af0b4a9f4e2e21c9a7584ced2): `SeamBlender` now re-averages left/right and top/bottom boundary pairs after every relaxation iteration, preserving the average colour and exact periodic match. Added test 20 to assert both axes remain equal at Level 5. The suite now has 20 tests.

**Status — verified green:** run #12 passed on commit `0fd4a10` with all 20 JVM tests, lint, debug/release APKs, release AAB, APK signature verification, and artifact upload. See [run #12](https://github.com/dvs-studio/seamless-cam/actions/runs/46263774930) and [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md). Run the full command after any subsequent source change:

```bash
./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
```

Do not report the app as release-ready until all tests, lint, both APK builds, AAB packaging, signature verification, and artifact contents have been checked. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).

## Signing and upgrade identity

Ephemeral CI certificates are temporary test identities. Android in-place upgrades require the same signing key as the installed app. Use a persistent production keystore for real distribution upgrades; uninstall a prior test build when installing a package signed by a different test/debug key. Never store keystores in Git.


## Current source audit — preview and WIP consistency

See [RECOVERY_AND_REPAIR_PLAN.md](RECOVERY_AND_REPAIR_PLAN.md) for the detailed file-specific implementation sequence.

The Edit GPU preview in SeamlessPreviewRenderer.kt uses an approximate GLSL deformation/cross-fade. The PBR transition in StudioViewModel.sendEditTextureToPbrStudio() instead calls the complete CPU SeamlessProcessor and PBR pipeline. Therefore the two workspaces do not currently display one guaranteed identical processed buffer, explaining a seam or visual change on transition.

The required architecture is:
- Preserve original photo in app-private WIP storage at import.
- Keep a distinct current source revision and committed crop/processing parameters.
- Run full CPU SeamlessProcessor once for committed final output.
- Show that exact canonical buffer in final Edit inspection and pass it into all five PBR generators and PBR renderer.
- Make 3×3 atlas previews from that one tile and each map for seam QA; do not use the atlas as a processing input.
- Use revision/request tokens so old import/crop/PBR jobs cannot overwrite the active image.
- Cancellation must discard intermediate buffers, not report a partially filled buffer as successful output.
- GL renderer owns GL resources; preserve CPU copies of the active map set so they can be re-uploaded after context recreation.

## Manual transform state — Capture/Edit to PBR

The current task now includes shared non-destructive image transforms in both Capture and Edit. Trace and preserve this state flow:

- Capture preview/frozen review and Edit imported-image preview expose the same scale, rotation and position controls.
- The transform model is independent of CameraX optical zoom/mirror settings and independent of the crop model.
- Keep original pixels immutable. Store transform parameters in WIP; derive preview from original + parameters and render the confirmed final transform once.
- Apply camera transform to the actual full-resolution ImageCapture result, not only the preview. Apply EXIF normalization once for imported sources.
- On confirm, the same transformed source revision flows through crop, canonical CPU SeamlessProcessor, QA and all five PBR maps.
- On transform edits, invalidate dependent work and reject stale results using the existing revision/request-token architecture.

Implement the transform engine in pure processing/core Kotlin and test it without Android dependencies before Compose integration. Device validation is required for CameraX preview/capture alignment; JVM tests alone cannot establish this.

**2026-11-30 implementation status (pending Android CI):** Both the shared `ImageTransformEngine` workflow (`test29`–`test33`), the `test22` / signed-slope PBR QA repair (`test27`–`test28`), and unrestricted `*/*` + magic-byte-probed multi-format Edit image importing (`test34`, 34 JVM tests total) are now implemented in Kotlin/Compose. Full chronological context is logged in [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).



## Current Android CI status — 2026-11-30

[Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143) passed on `a33ab4ffe022c72115ee5e5a823c7269a4822391`: 34 JVM tests, lint, debug/release APK builds, release AAB, APK signature verification and artifact upload. This is CI verification, not physical-device validation or production signing. Re-run the canonical Gradle workflow after every later source change.

### Post-Run #32 UI, WIP Recovery & QA State Updates (pending fresh Android CI)

- `StudioUiState` now tracks `activeSourceRevision`, `activeCanonicalRevision`, `activePbrRevision`, `generatingMaps`, `isEditCanonicalStale`, `isPbrStaleForSource`, `editSourceDimensions`, `editCanonicalDimensions`, and `recoverableWipPrompt` (`resumeRecoverableWip()` / `discardRecoverableWip()` / `discardActiveWip()`).
- `PauseInspectState.resetView(viewportAspect, tileAspect)` keeps paused/inspect view resets aspect-covered on wide and portrait screens (`test35`).
- `EditScreen`, `PbrScreen`, `ProjectsScreen`, and `MainActivity` implement the full MD audit checklist (stage progression, `GLSL 3×3 ESTIMATE` vs canonical CPU readiness gating, `usableCenterWidth` PBR breakpoint, narrow-portrait map strip, Lightbox `Fit`/`1:1`, zoomable 3×3 QA inspector + per-map `Adjust`/`Regenerate`, project search/sort, and delete/WIP confirmations; **36 pure-JVM tests total**).


## Three-product repository layout

Android remains the native Kotlin/Compose app and owns app/, root Gradle files, gradle/, wrapper and Android workflow. PBR-WEB and PBR-WINDOWS are independent project roots with their own agent instructions, project maps, architecture docs, feature indexes, code bookmarks, PBR engine docs, UI guides, file-format docs, security docs, tests and changelogs.

PBR-WEB uses plain HTML/CSS/JavaScript and a Node built-in one-file packaging script. It has no GitHub workflow. All code and assets must be embedded in the final local HTML file.

PBR-WINDOWS uses C#/.NET WPF. WPF owns native menus, file access, controls, accessibility, project I/O and window layout. A local WebView2/WebGL surface is the first preview renderer. Its HTML/JS assets live inside PBR-WINDOWS and are not loaded from PBR-WEB. The Windows workflow is manual-only, disabled by default and never publishes a release automatically.

Shared material format and PBR behaviour are documentation contracts only. See docs/PROJECT_BOUNDARIES.md, docs/CROSS_PLATFORM_PBR_SPEC.md and docs/SHARED_MATERIAL_FORMAT.md.


## Android CI compile repair & displacement / tile-editing implementation — 2026-12-01 (Pending Android CI)

- **MainActivity.kt compile fix:** Removed the extra closing brace after the screen-rotation `IconButton` in `TopWorkspaceBar()` so Appearance and About remain inside the inner toolbar `Row`. Toolchain (`JDK 17`, `Gradle 8.13`, `AGP 8.10.1`, `Kotlin 2.2.10`) and signing configuration remain unchanged.
- **Pure-JVM pipeline additions (`processing/core/`):** Added `PerspectivePinEngine` (convex/non-crossing quad validation, closed-form 3×3 planar homography solver, inverse premultiplied-alpha Catmull-Rom bicubic / bilinear rectification) and upgraded `PixelBuffer` / `SeamBlender` / `AlbedoProcessor` / `PbrPreTilingQa` for fringe-free premultiplied RGBA preservation and opposite-edge alpha QA.
- **Preview & PBR state (`StudioModels.kt`, `StudioViewModel.kt`, GLES2 renderers):** Added `PbrReliefSettings` (`enabled`, `depthAmount`, `midpoint`, `Low`/`Med`/`High` adaptive POM shader quality, isolated from `HeightMapGenerator` map regeneration) and `EditTilePreviewSettings` (`repeatHorizontal`, `repeatVertical`, `tileCountX`/`tileCountY` 1–5, `background`, `checkerScale`, isolated from `pbrUvTiling`).
- **Verification:** `SeamlessStudioTestSuite.kt` now covers **42 pure-JVM tests** (`test01`–`test42`). Fresh GitHub Actions Android CI verification (`./gradlew --no-daemon clean :app:compileDebugKotlin :app:compileReleaseKotlin testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease` + `apksigner verify`) is required after pushing. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).
