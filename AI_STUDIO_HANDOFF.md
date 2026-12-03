# AI Studio Repository Handoff — Seamless Texture Studio

## Repository access

- Repository: https://github.com/dvs-studio/seamless-cam
- Default branch: `main`
- Current baseline when this handoff was written: `0fd4a10ecfc6b7c1803454ecabc897b988f5811b`
- Native project root: repository root (Android Gradle project)

Use the GitHub repository already connected/authorized in the AI Studio workspace. Open or clone **this exact repository**, select `main`, and pull the latest commit before editing. Do not create a replacement project, unrelated fork, detached ZIP copy, or second repository. After work, inspect the diff, commit to the intended branch, and push through the workspace's authenticated Git integration. If the environment only has read access, report that limitation rather than claiming a push succeeded.

A `.git` entry can be either the normal repository-metadata directory or, in a Git linked-worktree/submodule checkout, a special plain-text gitfile containing a `gitdir:` pointer to real repository metadata. That pointer is specific to the actual workspace filesystem and cannot be replaced with a GitHub URL or copied as a portable access token. Do not invent or commit a fake `.git` pointer. AI Studio should open/clone this repository using its authenticated GitHub integration; that connection supplies push/pull access. See the official [Git repository layout documentation](https://git-scm.com/docs/gitrepository-layout.html).

## Required reading order

Before touching source, read these files in full:

1. `AGENTS.md` — mandatory agent rules and architecture boundaries.
2. `README.md` — product purpose and current status.
3. `ROADMAP.md` — completed capabilities and outstanding work.
4. `DEVELOPMENT.md` — architecture and state-flow handover.
5. `BUILD_AND_RELEASE.md` — local build, signing, and CI contract.
6. `ANDROID_COMPATIBILITY.md` — API and device constraints.
7. `IMAGE_PROCESSING.md` and `PBR_SYSTEM.md` — processing/PBR design constraints.
8. `BUILD_DIAGNOSTICS.md` and `CHANGELOG.md` — historical failures, exact fix, and verification history.

Then inspect the actual implementation, tests, Gradle files/version catalog, and `.github/workflows/android.yml`. Treat source and CI logs as authoritative when docs and implementation disagree.

## Corrected processing issue — context for future agents

The 2026-11-29 upgrade introduced a Level 5 seam-blending regression. Level 3 multiscale seam blending produced matching opposite boundary samples, but the later iterative relaxation pass updated opposite sides independently. Different inward neighbours caused left/right and top/bottom boundary values to drift apart.

The source correction is already implemented in:

- `app/src/main/java/com/seamlesstexture/studio/processing/core/SeamBlender.kt`
- Helper: `enforcePeriodicBoundaryEquality(r, g, b, w, h)`
- Applied after each Level 5 relaxation iteration.
- It averages each left/right pair and writes the same average to both pixels; it then does the equivalent for top/bottom pairs. This preserves pair-average colour and keeps corners consistent.
- Do not replace this with one-sided copying, remove the enforcement, or independently relax opposite edge samples.

Regression coverage is in:

- `app/src/test/java/com/seamlesstexture/studio/SeamlessStudioTestSuite.kt`
- `test05_seamBlendingLevels0To5ReduceBoundaryDiscontinuity`
- `test20_level5MaintainsPeriodicBoundaryEqualityAfterRelaxation`

The suite has 20 tests. The original failure and exact reasoning are in `BUILD_DIAGNOSTICS.md`.

## Existing commits and CI evidence

- `ca9d1a18a2c8f40af0b4a9f4e2e21c9a7584ced2` — processing correction.
- `0fd4a10ecfc6b7c1803454ecabc897b988f5811b` — test20 and incident documentation.
- CI run #10 failed the 19-test suite and exposed the regression: https://github.com/dvs-studio/seamless-cam/actions/runs/46262043201
- CI run #11 passed the corrected implementation against the previous 19-test suite: https://github.com/dvs-studio/seamless-cam/actions/runs/46263467968
- CI run #12 passed with the new 20-test suite and all requested build/release checks: https://github.com/dvs-studio/seamless-cam/actions/runs/46263774930

Run #12 completed `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`, and `bundleRelease`; both APKs passed `apksigner verify`; artifact upload succeeded (8 files, 48,622,813 bytes). The CI certificate is temporary and is not a production signing identity.

## Required workflow for the next task

1. Pull latest `main` and record the exact starting commit.
2. Read the required MD files above before planning.
3. Identify the user's actual requested change. Do not assume the prior Level 5 fix needs to be rewritten; it is already implemented and CI-verified.
4. Inspect all affected source and tests before editing. Preserve Kotlin/JVM processing separation, API 24 minimum, SDK 36 compile/target, JDK 17, Gradle 8.13 wrapper, AGP 8.10.1, Kotlin 2.2.10, and OpenGL ES 2.0 baseline unless concrete evidence requires a separately justified change.
5. Make the smallest correct implementation change and add a regression test for each new invariant.
6. Update the relevant project MD files, including this handoff and `BUILD_DIAGNOSTICS.md` when build behaviour or failures change.
7. Run from the repository root:
   ```bash
   ./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
   ```
8. Inspect the GitHub Actions run for the exact pushed commit. Confirm unit tests, lint, both APKs, AAB, signature verification, and artifact contents from actual logs. A successful artifact-upload step alone is not proof of a successful build.
9. Review `git diff`, commit, and push to the connected repository. Report exact commit SHA and CI URL; never claim a push or green build without confirmation.

## Signing warning

Never commit keystores, signing passwords, or private credentials. CI's ephemeral test key changes between runs. Android in-place upgrades require the same signing identity as the installed app; use the established production key for real releases.


## Current source-audited repair handoff

The full implementation contract is [docs/RECOVERY_AND_REPAIR_PLAN.md](docs/RECOVERY_AND_REPAIR_PLAN.md). Read it before any new source changes.

Key issues requiring correction:
- The supplied app logo was not used: current launcher is generic vector and top bar says STS. Recover exact user-provided artwork; ask for re-upload if the attachment is unavailable.
- GPU shader preview differs from CPU SeamlessProcessor/SeamBlender, so a seam can return when the user enters PBR. Make the committed CPU result the single canonical Edit/PBR source.
- Imported image and current crop/processing are primarily in memory; create a persistent WIP immediately after import and restore it after app restart.
- Current picker imports one image and uses BitmapFactory/platform formats; introduce a tested format matrix and robust Photo Picker/SAF, optionally with a bounded multi-import queue.
- GlShaderUtils currently stretches every non-square bitmap to 512×512; fix aspect-preserving GLES2 texture upload and repeat padding.
- Paused zoom controls are hidden until Inspect is toggled; gesture zoom does not update repetition coverage and can expose blank space.
- PbrScreen's workstation breakpoint is too early, mini map previews crop details, and GL context restoration needs explicit handling.
- Add 3×3 pre-tile QA atlases for the canonical source and all five maps, but never feed the flattened atlas into the generators.

This is a documentation handoff. No source fixes are claimed. Keep the previous Level 5 equality correction and all Android build constraints. See BUILD_DIAGNOSTICS.md for the historical run #12 baseline; it does not verify future changes.


## Current audit update — 2026-11-29

Latest baseline: `407ff7fd57799cca2d75f1a0461f8a38e1be7dd5` (commit: https://github.com/dvs-studio/seamless-cam/commit/407ff7fd57799cca2d75f1a0461f8a38e1be7dd5).

The full failed-run history, exact causes, current PBR QA blocker, recommended diagnostics/fix strategy, and source-audited UI upgrade plan are now recorded in [AGENTS.md](AGENTS.md), under **2026-11-29 CI failure audit and current repair queue**. Read that section before any further changes.

### Current CI truth

- Runs #1–#8 repeated one compile error: Kotlin `Long` literal out of range in `TileableNoise.kt`; #9 passed after signed-bit-pattern correction.
- Run #10 failed `test05_seamBlendingLevels0To5ReduceBoundaryDiscontinuity`; #11–#15 passed on their respective commits, with #12 being the historical 20-test/full-build green baseline.
- Run #16 failed test-source compilation because `LANDSCAPE_4_3` did not exist.
- Commit `407ff7f` adds the real `RATIO_4_3` enum value and updates the test reference.
- Run #17 moved beyond the compile blocker but failed `test22_preTiling3x3QaAtlasAndGradientSeamDetection`: 26 tests completed, 1 failed, assertion at `SeamlessStudioTestSuite.kt:497`. The workflow uploaded a diagnostic artifact, but APK signing verification was skipped. The current branch is not green.

### Immediate next action

Diagnose test22 with per-map/per-axis metrics, inspect the failing generator, and correct the periodic algorithm or the QA gradient metric. Do not relax thresholds blindly. In particular, audit `PbrPreTilingQa.maxChannelDiffSigned`: it currently computes absolute channel differences, not signed directional derivatives. Add synthetic gradient tests before recalibrating any threshold.

### UI upgrade recommendations

The Compose UI has been source-audited. The highest-value changes are:
1. A shared, consistent Capture/Edit inspection strip with zoom-out available immediately on pause, shared button/pinch coverage logic, and instant 3×3 restoration without camera auto-resume.
2. A clearer Edit source/crop/canonical-result workflow with explicit processing status and CPU canonical preview authority.
3. PBR responsive breakpoints based on actual usable width, collapsible map panels, full-tile Fit thumbnails, zoomable 2D previews, per-axis numeric QA feedback and revision-aware thumbnail states.
4. Projects library search/sort, WIP resume/discard and delete confirmation/undo.
5. Persistent, compact navigation and accessibility checks for phone portrait/landscape, tablet, foldable, split-screen and larger font settings.

These are recommendations only; no UI source was changed in this audit. Keep implementation ordered behind the active test22 repair unless the user explicitly reprioritizes UI work.

## Added requirement — manual image transform before PBR (Capture + Edit)

This is an addition to the active task, not a replacement for the existing test22/PBR QA repair. Implement the feature in the same repository and current workflow.

The app must be image-agnostic within its explicitly supported decoder formats: a valid imported image must be usable in Edit just as a captured photo is usable in Capture. Before the PBR engine receives a committed source, the user must have manual **scale, rotation and position/pan** controls in both workspaces.

Implementation contract:
1. Capture: provide adjustments while framing and during frozen capture review. Persist the selected transform and apply it to the actual full-resolution ImageCapture result; a transform drawn only over the CameraX preview is insufficient. Keep camera optical zoom and mirror toggles separate.
2. Edit: provide the same adjustment model for gallery/SAF imports without requiring a camera session.
3. Shared controls: scale slider/value, rotation slider/value (including useful 90° steps and arbitrary rotation), pan/position adjustment, Fit/Center and Reset. Gestures are welcome but must write to the same state. Provide a clear preview and explicit confirm/cancel.
4. Data model: immutable original source plus a serializable transform spec (scale, angle, normalized offset and documented pivot/bounds policy). Preview updates must not repeatedly resample the original. Render once from the confirmed transform.
5. Processing order: normalize EXIF/sensor orientation once, apply the confirmed transform, apply crop/aspect framing, run canonical CPU seamless processing, run periodic QA, then generate all five PBR maps. Keep this order shared between Capture and Edit.
6. Edge handling: rotation/scale must not silently stretch the image or create unreviewed black/transparent corners. Define fit/cover and fill policy, show the effect in preview, and preserve reversibility through the original source and transform parameters.
7. Persistence/revisions: save transform in WIP; restore it after app recreation. A transform change invalidates crop, canonical output, QA and all maps. Reject stale worker results.
8. PBR: send only the confirmed transformed canonical single-tile buffer/revision. Never feed the 3×3 QA atlas into map generation.

Before editing, inspect the actual source and current WIP/pipeline implementation. Add a pure JVM transform engine and tests first, then wire Capture/Edit and PBR. Test identity, scaling, arbitrary/quarter-turn rotation, non-square and EXIF images, preview/full-resolution alignment, reset/cancel, persistence, stale-result rejection and all-five-map source revision. Update AGENTS.md, IMAGE_PROCESSING.md, DEVELOPMENT.md, PBR_SYSTEM.md, ROADMAP.md and CHANGELOG.md with the implemented status only after verification. Preserve API 24, Kotlin/JVM core separation, GLES2 and the existing build contract. The active test22 failure remains unresolved until a focused diagnostic and passing regression run prove otherwise.

## Update — 2026-11-30 Run #32 & subsequent UI/WIP/QA audit implementation

- **Full conversation record:** All user requests, clarifying answers, bug audits, and implementation milestones are logged in [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).
- **Verified CI baseline on `a33ab4ffe022c72115ee5e5a823c7269a4822391`:** [Android CI Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143) passed all 34 JVM tests (`test01`–`test34`), lint, debug/release APKs, release AAB, APK signature verification, and diagnostics upload (`NormalMapGenerator` wrap pair averaging, `ImageFormatSupport` WBMP-before-BMP ordering, `PbrPreTilingQa` signed-gradient fixes, `ImageTransformEngine`, Stonehenge "S" logo, and unrestricted `*/*` import).
- **Latest implemented UI/state/QA fixes (now in Kotlin/Compose source, pending fresh Android CI):**
  1. `StudioModels.kt` & `StudioViewModel.kt`: aspect-aware `PauseInspectState.resetView(...)`, startup recoverable WIP decision (`recoverableWipPrompt`, `resumeRecoverableWip`, `discardRecoverableWip`, `discardActiveWip`), and `activeSourceRevision` / `activeCanonicalRevision` / `activePbrRevision` / `generatingMaps` / `isEditCanonicalStale` / `isPbrStaleForSource` tracking.
  2. `EditScreen.kt` & `CommonControls.kt`: `EditWorkflowStageHeader` progression + file/dimension/revision telemetry, explicit `GLSL 3×3 ESTIMATE` badge in crop preview vs `CANONICAL CPU 3×3 • rev N` / `PROCESSING CPU SEAMLESS…`, and canonical readiness gating on `To PBR` / `Create PBR`.
  3. `PbrScreen.kt`: `usableCenterWidth` responsive 4-corner check, narrow-portrait quick-map strip, `Generating…` / `Stale` / `Current • rN` status badges, `Fit` / `1:1` Lightbox toggles, and upgraded `PreTilingQaDialog` (per-axis H/V `✓`/`⚠` metrics, tap-to-inspect zoomable 3×3 atlas dialog, and per-map `Adjust` / `Regenerate` actions).
  4. `ProjectsScreen.kt` & `MainActivity.kt`: startup `RecoverableWipStartupDialog`, active WIP card, project search + sort (`Newest` / `Name A–Z`), explicit delete/discard confirmation dialogs, and scrollable `TopWorkspaceBar` tabs with WIP/processing dots.
  5. `SeamlessStudioTestSuite.kt`: added `test35_pauseInspectResetAndWideLandscapeZeroBlankCoverage` and `test36_wipStageTransitionsAndStaleRevisionRejection` (**36 pure-JVM tests total**).
- **CI status for the new commit:** Pending fresh GitHub Actions verification (`./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease` + `apksigner verify`), as local JDK/Gradle binaries are not present in this container.




## 2026-11-30 — current PBR and three-product handover

Before changing source, read docs/PROJECT_BOUNDARIES.md and the target product's own AGENTS.md. Never share executable code between Android, PBR-WEB and PBR-WINDOWS. The root Vite/AI Studio shell remains separate from PBR-WEB.

Android feature extraction map:
- PBR controls and per-map preview: app/src/main/java/com/seamlesstexture/studio/ui/screens/PbrScreen.kt
- State, revisions, WIP save/restore and project save/load: app/src/main/java/com/seamlesstexture/studio/viewmodel/StudioViewModel.kt
- Serialized settings: app/src/main/java/com/seamlesstexture/studio/model/StudioModels.kt
- Generator dispatcher: app/src/main/java/com/seamlesstexture/studio/processing/pbr/PbrPipeline.kt
- Map algorithms: AlbedoProcessor.kt, NormalMapGenerator.kt, HeightMapGenerator.kt, RoughnessMapGenerator.kt, MetallicMapGenerator.kt under processing/pbr/
- GLES2 preview: app/src/main/java/com/seamlesstexture/studio/gl/PbrMaterialRenderer.kt
- Geometry/UV/tangent basis: app/src/main/java/com/seamlesstexture/studio/gl/PbrMeshBuilder.kt
- Current ZIP export: app/src/main/java/com/seamlesstexture/studio/export/MaterialExporter.kt
- Project storage: app/src/main/java/com/seamlesstexture/studio/storage/ProjectRepository.kt

The Android redesign source commits are b474a6eb51d6987b1c7ba667330b166c712b0be1, 5bab7b9cbf04c1e8c3ea09dbad1e48f5788ce9f9, 2049b0f5705de0f43c42a218998c7d6aa8a4fdbc, 55efb8b80a2362a92da7b4ccd99930fd49686bbe and 57bfdd649d2fd29c555123cb0704126e8c5beeb2. The first N-panel CI run reported AnimatedVisibility receiver and nested maxHeight scope errors; 55efb8b80a2362a92da7b4ccd99930fd49686bbe replaces those calls with progress-driven graphicsLayer motion. Verify the latest commit's CI head SHA and device testing before marking complete.

MatCap and equirectangular HDRI, full undo/redo, shared .ssmat, workspace presets and before/after comparison are target work, not existing Android features. Read docs/CROSS_PLATFORM_PBR_SPEC.md for precise meaning and platform constraints.

## Update — 2026-12-01 TopWorkspaceBar CI Compile Repair & Displacement / Tile-Editing Upgrades

- **CI #56/#57 Compile Fix (`MainActivity.kt`):** Removed the stray closing brace in `TopWorkspaceBar()` after the screen-rotation `IconButton`, keeping Appearance and About inside the inner toolbar `Row` without touching JDK 17 / Gradle 8.13 / AGP 8.10.1 / Kotlin 2.2.10 / signing.
- **Implemented Spec (`docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md`):**
  1. `PbrMaterialRenderer.kt`, `PbrScreen.kt`, `StudioModels.kt`, `StudioViewModel.kt`: Restored calibrated GLES2 `parallaxOcclusionMap()` (removed `0.08f` scaling), added On/Off toggle, live Relief Amount & Midpoint sliders isolated from `HeightMapGenerator` regeneration, `Low`/`Med`/`High` adaptive constant-bound GLES2 ray-marching, zero bypass, shared `fract(uv)`, preview height resolution badge, and persistent POM-vs-geometry tooltip.
  2. `PixelBuffer.kt`, `SeamBlender.kt`, `AlbedoProcessor.kt`, `PbrPreTilingQa.kt`, `SeamlessPreviewRenderer.kt`, `EditScreen.kt`: Added Edit-only `Repeat H` / `Repeat V` switches (`1..5`) decoupled from `pbrUvTiling`; added premultiplied-alpha bilinear/Catmull-Rom resampling and end-to-end RGBA preservation/QA; added configurable Checker/Grey/Dark/Light preview backdrop and JPEG Albedo alpha warning.
  3. `PerspectivePinEngine.kt`, `SeamlessProcessor.kt`, `MaterialExporter.kt`, `EditScreen.kt`: Implemented convex/non-crossing 4-corner planar homography rectification with interactive `48.dp` handles, zoom/pan, Undo/Redo, Before/After, Fit, Reset, Lock Aspect + numeric W×H, transparent-outside fill toggle, planar caveat tooltip, and no silent seam blending.
  4. `SeamlessStudioTestSuite.kt`: Extended pure-JVM suite to **42 tests** (`test37`–`test42`).
- **Scope:** Only the main Android project (`app/` and root/Android `.md` docs) was modified per `docs/PROJECT_BOUNDARIES.md`. `PBR-WEB/` and `PBR-WINDOWS/` remain untouched.
- **CI Status:** Pending fresh GitHub Actions verification (`./gradlew --no-daemon clean :app:compileDebugKotlin :app:compileReleaseKotlin testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease` + `apksigner verify`).

## Update — 2026-12-02 Blender Importer, Canonical `.ssmat`/`.zip`, Sphere FBO Thumbnail & Edit Paint Layers

- **Strict Boundary Compliance:** Implemented independent per-product updates in `blender-addon/`, `app/`, `PBR-WEB/`, and `PBR-WINDOWS/` with zero shared executable code and zero edits to root Vite `src/`.
- **Blender Add-on (`blender-addon/`):** Built `blender-addon/dist/seamless_studio_importer.zip` (`19,973` bytes) and passed **6/6** Python unit tests (`python3 -m unittest discover -s blender-addon/tests -v`). Live Blender 3.0–3.6+ GUI import test remains pending.
- **Android Companion (`app/`):** Implemented `CanonicalPackageCodec` (`MaterialExporter.kt`, formatted with `Locale.US`), off-screen GLES2 RGBA 360° sphere thumbnail capture (`PbrMaterialRenderer.kt`), `EditLayerEngine.kt` layer stack/Lock/Eraser/Clone Stamp/persistence, and repaired CI `#46859233578` by adding `PixelBuffer.deepCopy()` and positive-validated periodic `PixelBuffer.resized()` (`test43`–`test50`, **50 pure-JVM tests total**). `MainActivity.kt` `TopWorkspaceBar()` and `parallaxOcclusionMap()` remain intact. Fresh Android CI (`:app:compileDebugKotlin`, `:app:compileReleaseKotlin`, `testDebugUnitTest`, `lintDebug`, APK/AAB assembly, and `apksigner verify`) and physical device checks remain pending.
- **`PBR-WEB` (`PBR-WEB/`):** Added Edit Paint Layers, Lock, Eraser, Clone Stamp, IndexedDB WIP persistence, and `.json` project persistence; passed **12/12** Node tests (`node PBR-WEB/tests/pbr-core.test.mjs`), `node --check`, and clean `build-single-file.mjs` rebuild (`iconMasks=49`, `dataSlots=0`, `httpUrls=0`, byte-identical `PBR-WEB/index.html` === `PBR-WEB/dist/Seamless-Studio-PBR.html`). Browser `file://` WebGL2 checks remain pending.
- **`PBR-WINDOWS` (`PBR-WINDOWS/`):** Added `Services/EditLayerEngine.cs`, layer/brush UI in `MainWindow.xaml` / `MainWindow.xaml.cs` / `MainViewModel.cs` (`DisplayTitle` binding), `.ssproj.json` persistence, and composite PBR handoff. XAML XML, `.cs` balance, and `preview.js` (`node --check`) verified; Windows `.NET 10` MSBuild & WebView2 runtime tests remain pending.
