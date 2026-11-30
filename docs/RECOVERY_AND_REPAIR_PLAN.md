# Seamless Texture Studio — Recovery, Preview and PBR Repair Plan

**Audience:** Google AI Studio and future repository coding agents  
**Audit baseline:** \`main\` at \`945d4f82e6ea89373bf647f85e73f0b91a4eacb0\` (29 November 2026)  
**Status:** Source-audited recommendations and implementation contract. This document does not claim that any new source repair has been implemented.

## 1. First instruction: use the user's actual supplied logo

The current Android launcher does not use the image the user supplied. The app presently uses a generic vector drawing in \`app/src/main/res/drawable/ic_launcher_foreground.xml\`; the in-app top workspace bar in \`MainActivity.kt\` also displays the text “STS” rather than the user's artwork.

The original logo image was not found in the inspected Android resource tree. The file \`public/assets/aistudio/Paste_November_26__2026_-_12_53PM_3541eb21\` was inspected and is a text-based original application specification, not a raster/vector logo.

**Google AI Studio must locate the exact original image attached by the user in the earlier design conversation and use that image. Do not invent, redraw, generically reinterpret, or silently substitute a new logo.** If the original upload is not available in the AI Studio workspace, ask the user to attach it again before changing the identity assets.

When the correct image is available:
1. Prepare launcher-safe foreground artwork without changing the logo's identity, aspect ratio or proportions.
2. Generate all required launcher densities and adaptive-icon foreground/background resources.
3. Update both regular and round launcher resource references.
4. Replace the “STS” text in the Compose top bar with the actual logo image, preserving aspect ratio and accessible description.
5. Validate adaptive masks (circle, squircle and rounded square), transparency, small-size legibility, light/dark launcher backgrounds and APK packaging.
6. Keep the application name unchanged unless the user separately requests a rename.

Acceptance: launcher, top bar and branding preview use the exact user-supplied logo.

## 2. Product and build boundaries

This is a native Android application. Preserve the existing separation:
- Kotlin + Jetpack Compose UI.
- CameraX live capture.
- OpenGL ES 2.0 rendering as the required baseline.
- Pure JVM-testable processing in \`processing/core/\`.
- Android bitmap/content-URI integration in \`processing/android/\`.
- PBR map algorithms in \`processing/pbr/\`.
- GL renderers in \`gl/\`.
- ViewModel/state orchestration in \`viewmodel/\`.
- Project persistence in \`storage/\`.
- Existing five-map material ZIP/export contract.

Do not convert the app to a website, PWA, React, C++/NDK, GLES 3 or Vulkan. Do not put Android framework dependencies into \`processing/core/\`. Preserve API 24 installation compatibility.

## 3. Source-audited findings

These findings describe the code inspected at the audit baseline. Re-check latest source/line numbers before editing.

| Priority | Source | Finding | Required direction |
|---|---|---|---|
| P0 | \`app/src/main/res/drawable/ic_launcher_foreground.xml\`; \`MainActivity.kt\` | Generic launcher vector and “STS” label replace the supplied logo. | Recover the exact user attachment and use it for launcher and in-app identity. |
| P0 | \`gl/SeamlessPreviewRenderer.kt\`; \`processing/core/SeamlessProcessor.kt\`; \`processing/core/SeamBlender.kt\` | The live GLSL preview is an approximation; PBR preparation uses the full CPU algorithm. They are not pixel-equivalent. | One committed canonical CPU source must drive final Edit preview, PBR generation and the PBR renderer. Keep GPU approximation for live capture only. |
| P0 | \`viewmodel/StudioViewModel.kt\`; \`storage/ProjectRepository.kt\` | Imported source/crop/current processing mostly live in ViewModel memory. Import does not immediately create a recoverable WIP project. | Persist immutable source and WIP manifest immediately after import, then autosave committed crop/processing/PBR state. |
| P0 | \`ui/screens/EditScreen.kt\`; \`BitmapBridge.kt\` | Picker returns one image per result; decoder relies on BitmapFactory and platform codecs. Some gallery-provider formats may fail. | Robust single/multiple Photo Picker and SAF import with API-aware decoder, format matrix, queue and clear errors. |
| P1 | \`gl/GlShaderUtils.kt:77-92\` | All non-512-square textures are resized to 512×512, distorting non-square source maps. | Preserve aspect ratio with GLES2-compatible periodic allocation and matching UV scale. |
| P1 | \`model/StudioModels.kt\`; \`StudioViewModel.kt\`; \`ui/components/CommonControls.kt\`; \`gl/SeamlessPreviewRenderer.kt\` | Pause and Inspect are separate; zoom controls are hidden unless Inspect is enabled. Gesture zoom does not update repetition count; renderer can reveal blank space when zooming out. | Make zoom-out available during pause and derive repetition coverage for both gesture and button paths. |
| P1 | \`ui/screens/PbrScreen.kt\` | Four-corner mode activates at 720dp (600dp landscape) and reserves large fixed side widths; the center viewer can be squeezed. | Use measured compact/medium/expanded layouts; activate four-corner mode only when the full layout fits. |
| P1 | \`ui/screens/PbrScreen.kt\` | Mini map previews use 40dp and \`ContentScale.Crop\`, cutting off texture edges. | Use Fit, responsive dimensions, full-tile inspection and zoom/pan. |
| P1 | \`StudioViewModel.kt\` | Async starter texture, imports, preview jobs and PBR regeneration lack complete latest-request/revision guards. Old work may publish after a newer selection. | Add source and operation revision IDs; discard stale results. |
| P1 | \`processing/core/SeamlessProcessor.kt\`; \`PeriodicDeformation.kt\` | Cancellation can return an intermediate/partially computed buffer as if it were a valid result. | Propagate cancellation; never publish partial pixels as completed output. |
| P2 | \`PbrMaterialRenderer.kt\`; \`PbrScreen.kt\`; \`CommonControls.kt\` | GL texture state/lifecycle/context recreation is not explicitly owned and restored across every Compose lifecycle event. | Explicit pause/resume/dispose; retain last valid map data and re-upload after GL context recreation. |
| P2 | \`processing/pbr/*\`; existing tests | Five generators exist, but seam checks largely focus on source or selected scalar properties, not all five map boundaries and gradients. | Add map-wise periodic edge and gradient QA, pre-tile inspection and deterministic tests. |

## 4. Image import and phone gallery compatibility

### 4.1 Two separate requirements

Do not confuse *multi-format compatibility* with *multiple selection*.

The app must support the image formats it explicitly documents, and it should be able to import more than one selected file in a controlled queue if multiple selection is enabled. Keep one active texture selected for editing at a time. Multi-select should populate project items/import queue; it must not mix pixels from different photographs into one texture.

Required entry points:
- One image: \`PickVisualMedia\` with ImageOnly.
- Multiple images: \`PickMultipleVisualMedia\` where supported.
- File/document fallback: \`OpenDocument\` with \`image/*\`.
- Multiple documents: \`OpenMultipleDocuments\` with \`image/*\`.
- Keep a visible “Browse Files” fallback even when Photo Picker is available.

Use a sequential or tightly bounded queue. Do not decode many high-resolution photographs into memory at once. Each item must report its own success/failure; one unsupported file must not cancel the rest of the queue.

### 4.2 Real format support matrix

Do not claim “all image formats” unless tested. At minimum, test JPEG/JPG, PNG and WebP on the API 24 baseline. HEIF/HEIC and AVIF depend on Android version/device codec availability and need API-specific test coverage. Use ImageDecoder on API 28+ only for formats actually supported by that system. Keep BitmapFactory fallback on API 24–27. Where a required format is not available on older supported Android versions, either add a maintained compatible decoder (after reviewing API compatibility, licence, binary size and memory use) or report unsupported format clearly.

Decoder requirements:
1. Use MIME type and content metadata as hints, not proof of format.
2. Handle \`content://\` URIs, null MIME types, provider exceptions, null streams, missing access grants and corrupted files.
3. Read bounds/metadata first and downsample for preview; never decode a huge original solely to draw a thumbnail.
4. Apply EXIF orientation exactly once. Avoid ImageDecoder + ExifInterface double-rotation.
5. Preserve transparency where present and use ARGB_8888 for the pixel-processing buffer.
6. Enforce dimensions/memory limits suitable for API 24 low-RAM devices.
7. Preserve original file bytes or an immutable app-private copy separately from orientation-normalized processing pixels.
8. Give the user a specific decoder error, including unsupported format versus unreadable provider content.

Use URI grants correctly. When SAF grants persistable read permission, retain it while the source is active. Prefer copying the selected original into app-private WIP/project storage so the active work is not dependent on a temporary URI remaining valid. Do not request broad storage access to read a user-selected image.

## 5. Persistent active texture / Work In Progress (WIP)

The imported image must remain the active project through Edit, pause/inspection, PBR generation, map editing, app tab changes and process recreation.

Create an explicit WIP record with:
- Stable project/source ID and source revision.
- Original unmodified source file in app-private storage.
- Original filename, MIME/format, dimensions and orientation metadata.
- CropSpec and confirmed crop revision.
- SeamlessParams, seed and seed-lock state.
- PBR settings, selected geometry, UV tiling and material title.
- Current stage: imported, cropping, seamless prepared, PBR generated, map editing, saved.
- Paths/references to derived canonical source, maps and 3×3 QA previews, each marked with the revision that produced it.
- Last successful checkpoint and safe interrupted-processing status.

Persist immediately after successful import. Save committed changes after crop confirmation, after processing is complete, and after PBR setting regeneration completes. Avoid writing every gesture frame; debounce interactive changes and save stable checkpoints.

Use atomic file writes (temporary output then rename). A crash during processing must not replace the last valid source/manifest with a half-written result. On startup, offer to resume the last recoverable WIP or start a new project. Never present partially written maps as complete.

The async procedural starter texture in \`StudioViewModel.seedInitialProceduralTexture()\` is an empty-project placeholder only. Before publishing it, verify that no real imported/captured WIP is active. It must never replace a user image.

## 6. One canonical image-to-PBR pipeline

There must not be two different “final” textures depending on which workspace the user is viewing.

Required committed pipeline:
1. Immutable original source.
2. Non-destructive crop geometry applied once to a cropped working buffer.
3. Full CPU \`SeamlessProcessor\` processing: periodic deformation/noise, followed by seam blending Levels 0–5.
4. Validate periodic seam values and local gradients.
5. Generate all five PBR maps from exactly the same canonical single-tile buffer and source/parameter revision.
6. Build a 3×3 preview atlas/contact sheet from the canonical base and each map for inspection.
7. Enter the PBR editor using those exact five map buffers and the canonical source revision.
8. PBR 3D preview renders the same map revision. UV tiling 1×–4× changes display repetition only and never destructively bakes repeated pixels into the source or export.
9. Export either the immutable source plus complete processing settings, or the exact canonical map set; never mix a stale thumbnail/map with a newer source.

### 6.1 GPU preview versus CPU final

The current Edit/Capture GPU shader in \`SeamlessPreviewRenderer.kt\` is not the same algorithm as the CPU \`SeamlessProcessor\`:
- shader path uses its own deformation formulas and a simpler edge cross-fade/stabilization;
- CPU path uses \`PeriodicDeformation\` and \`SeamBlender\`, including multiscale frequency blending and iterative Level 4/5 relaxation.

This mismatch is a likely reason a seam appears or changes when moving to PBR. Do not state that the two are pixel-equivalent today.

Keep the GPU shader for low-latency camera feedback. Once a capture/import is committed, generate the canonical CPU result and show that actual result as the processed Edit preview; pass that exact same buffer into PBR. Either port/test the full CPU algorithm to GLES2 or explicitly label the live GPU output as an estimate and make the CPU result authoritative for final inspection/export.

Preserve the Level 5 correction in \`SeamBlender.kt\`: opposite left/right and top/bottom edge pairs are averaged after each iterative relaxation pass. Do not remove, weaken or replace it with one-sided copying.

## 7. Pre-tiling gate before PBR map editing

Before opening the PBR map-edit interface, create a dedicated preparation/validation stage:

- Keep the canonical single-tile source as the only input to map generators.
- Generate Albedo, Normal, Displacement/Height, Roughness and Metallic maps from that same source revision.
- Create independent 3×3 preview atlases for the canonical source and each of the five maps.
- Show those repeated previews before/at entry to PBR so the user can inspect if any join remains visible.
- Measure both edge-value difference and local edge-gradient difference on horizontal and vertical boundaries. Edge values alone can hide derivative discontinuities that become visible in Normal maps.
- Report which map and axis failed. Let the user regenerate or return to Edit rather than silently passing a defective map.
- Atlas is a diagnostic/display derivative only. Never feed flattened 3×3 pixels back into PBR map generators; this would change texture frequency and map meaning.
- Keep source/export map dimensions unchanged. Do not force square dimensions for tiling.
- Surface UV tiling control in the 3D viewer must remain non-destructive.

## 8. PBR algorithm upgrade, retaining the five-map contract

Keep the existing five names and file outputs. Upgrade quality with deterministic, independently testable changes rather than an unrelated rewrite.

**Albedo**
- Preserve source colour identity.
- Validate Input/Output Levels ordering; guard invalid or negative output ranges.
- Define sRGB versus linear-light operations. Decode sRGB for meaningful physical luminance/energy operations and encode Albedo for display/export.
- Never apply Albedo gamma/HSL operations to data maps.

**Height / Displacement**
- Produce a normalized periodic scalar height field with black/white controls, midpoint, contrast, brightness, smoothing and fine detail.
- Keep generated source height independent of the viewer's POM display strength. Moving the 3D relief slider must not regenerate or rescale exported height pixels.
- All filters and sampling must wrap both axes.

**Normal**
- Continue periodic wrapped derivatives and OpenGL (+Y)/DirectX (-Y) conventions.
- Evaluate deriving normals from a normalized height field with resolution-aware X/Y texel spacing; make any changed source semantics explicit, not silent.
- Normalize vectors before packing; no sRGB gamma on normal data.
- Test flat, horizontal, vertical and diagonal slopes; both seam axes; both conventions; inversions; resolution changes; and 3×3 edge gradients.

**Roughness**
- Preserve scalar grayscale output and periodicity.
- Separate source micro-contrast from deterministic fine/large procedural variation.
- Increasing base roughness should predictably increase output mean; smoothing must not introduce wrap discontinuities; invert should reverse expected mapping.
- Use periodic filters/noise only.

**Metallic**
- Do not classify bright/desaturated pixels as physically metallic by assumption. Current luminance/chroma descriptor is a heuristic only.
- Keep default metallic amount neutral/zero.
- Consider explicit modes such as uniform metallic amount, user-provided grayscale mask and optional luminance/chroma suggestion. The heuristic should be a user-controlled starting point, not hidden truth.

**Shared**
- All five maps have matching dimensions/source revision and pass two-axis periodic value and gradient QA.
- Retain PBR map meanings and ZIP/export naming.
- Keep GLES2 GGX/Schlick/POM viewer; do not add a GLES3/Vulkan requirement.
- Do not label the current height-based ambient-darkening approximation as a physically generated AO map.

## 9. Responsive 3D preview, mini 2D thumbnails and GL lifecycle

### 3D viewport
- Current \`PbrScreen.kt\` selects four-corner layout at 720dp width or 600dp landscape. It adds 210dp padding on both sides of the central viewer while placing fixed 204dp cards at each corner. This can squeeze the 3D viewport on landscape phones and small tablets.
- Define compact phone portrait, medium phone-landscape/tablet and expanded workstation arrangements. Activate four-corner layout only when measured available width can fit both side panels and a meaningful central viewport. Prefer collapsible/scrollable map sections over crowding.
- Preserve useful stage height. Provide Fit/Reset View and keep orbit/zoom state predictable across layout changes.
- Recalculate projection after surface size/orientation changes.

### Mini 2D map previews
- Current map thumbnails use \`ContentScale.Crop\` in \`PbrScreen.MapThumbnailBox\`, which crops image boundaries. Change to Fit with a checker/charcoal background so the entire tile is visible.
- Make thumbnails responsive to available space; add a tap-to-expand preview with zoom/pan and Fit/1:1.
- Show loading and revision status. Do not show stale thumbnails as current after a parameter update.

### GLES2 texture allocation
\`GlShaderUtils.uploadBitmapToTexture2D()\` forces all images to a square 512×512 texture. Fix this without losing periodic repeat:
- Use NPOT texture sizes with GL_REPEAT only when the runtime extension and wrap support are confirmed.
- Otherwise allocate a GLES2-compatible power-of-two backing texture, fit the source without distortion, add periodic gutters/padding, and pass matching UV scale/bias.
- Make opposite-edge gutters periodic so repeat does not reveal seams.
- Use the same allocation path for all five maps. Do not stretch and do not use CLAMP_TO_EDGE as a substitute for periodic repeat.

### GL lifecycle/context loss
- Tie each GLSurfaceView to Compose/Activity lifecycle and call pause/resume correctly.
- Define renderer/view ownership so two AndroidView instances cannot race to use the same renderer unexpectedly.
- Retain immutable CPU snapshots of the active five maps. On \`onSurfaceCreated\`, recreate GL names and re-upload the latest valid maps, not only default grey/normal/metallic placeholders.
- Keep GL calls on the GL thread. UI and ViewModel submit immutable data/revisions only.
- Do not recycle a Bitmap while Compose or the GL thread can still use it; transfer/copy ownership explicitly.

## 10. Pause and inspect: zoom out to observe seams from afar

Pause and Inspect must be understandable without hidden controls:
- Pressing Pause freezes the current image and reveals inspection zoom controls. It does not resume or reset the camera.
- Start at a view that makes multiple surrounding repetitions visible; validate default zoom on portrait and landscape.
- Provide Zoom Out, Zoom In, Fit Grid and Reset View.
- Make zoom-out controls available whenever the source is paused, even before Inspect is toggled on. Inspection can remain the explicit expanded-grid mode.
- Both gesture and button paths must update repetition coverage. Current gesture \`setInspectionZoomAndPan\` changes zoom/pan but not repetition count, unlike \`adjustInspectionZoom\`.
- Derive horizontal/vertical required coverage from current zoom and viewport aspect while respecting the maximum 13×13 user-facing mode. Never expose blank space because a fixed repetition count was left unchanged.
- Keep pan bounded and ensure the central tile remains the reference point.
- Exiting Inspect restores normal 3×3 view and pan/zoom defaults but keeps the source paused. Resume remains a separate explicit action.
- Edit imported-image preview must use the same semantics as Capture.

## 11. Asynchronous state, revision safety and cancellation

Introduce separate IDs/revisions for:
- active source/import;
- crop preview;
- canonical seamless processing;
- PBR map-set generation;
- individual map regeneration.

A worker result is published only if its source revision and request ID still match the current WIP/settings. Do not rely only on coroutine cancellation; synchronous CPU loops must cooperate.

Change cancellation semantics in \`SeamlessProcessor\` and \`PeriodicDeformation\`: cancelled processing should throw/propagate cancellation and discard partial buffers. Returning a crop/deformed partial result as a successful completed texture is not acceptable.

Use try/catch/finally for busy UI state. On success/error/cancel, remove busy overlay correctly. Do not let a stale job replace the current active bitmap, map thumbnails or GL textures.

## 12. Implementation plan for Google AI Studio

Do not rewrite the project. Pull latest main, record its SHA, read all required MD files, run the current Android build, then work in independent stages:

**Stage 0 — baseline and preservation**
- Read AGENTS.md, AI_STUDIO_HANDOFF.md, README.md, ROADMAP.md, DEVELOPMENT.md, BUILD_AND_RELEASE.md, ANDROID_COMPATIBILITY.md, IMAGE_PROCESSING.md, PBR_SYSTEM.md, BUILD_DIAGNOSTICS.md, CHANGELOG.md and this plan.
- Run canonical Gradle command and record actual results.
- Preserve previous verified Level 5 fix and test20.

**Stage 1 — logo and import**
- Find exact original logo attachment; if unavailable, ask user to reattach rather than invent a logo.
- Update launcher density/adaptive icons and app top bar.
- Implement tested API-aware Photo Picker/SAF import for formats actually supported, with single and optional multi-select.
- Create active WIP copy/manifest immediately after successful import.

**Stage 2 — pause and inspection**
- Show zoom-out controls on pause.
- Make gesture/button zoom share a single repetition-coverage calculation.
- Add Fit Grid and test 3×3 through 13×13 for portrait/landscape.

**Stage 3 — canonical processing and preview parity**
- Keep fast GPU preview on live camera.
- When a photo is committed, generate canonical CPU output and show that as the final Edit preview.
- Send that exact same buffer/revision to PBR.
- Preserve Level 5 periodic edge enforcement.

**Stage 4 — PBR pre-tiling and map correctness**
- Generate five maps from the canonical single tile.
- Build 3×3 atlases only for QA/inspection.
- Measure edge values and gradients for all five outputs.
- Fix non-square GL upload while preserving GLES2 periodic wrapping.
- Upgrade individual generators only with deterministic regression tests.

**Stage 5 — responsive layout and GL lifecycle**
- Replace early workstation breakpoint.
- Use Fit for thumbnails and add expanded 2D preview.
- Handle pause/resume/detach/context-loss; re-upload current maps.

**Stage 6 — WIP and final QA**
- Add atomic source/manifest persistence and restore.
- Add stale-result rejection and cancellation-safe processing.
- Run complete Gradle/CI validation on the actual new commit.
- Update changelog and diagnostics with exact results.

## 13. Regression and acceptance checklist

### Import
- [ ] JPEG/JPG, PNG, WebP tested on API 24.
- [ ] HEIF/HEIC/AVIF support and fallback explicitly tested on applicable API versions; no unsupported-format overclaim.
- [ ] EXIF rotations/flips applied once.
- [ ] Photo Picker and SAF URI tests cover provider exceptions, null MIME, unavailable picker and access-grant handling.
- [ ] Multi-select queue reports each item and never loads all full-resolution items into RAM.
- [ ] One failed item does not cancel the rest; replacing a source while decoding rejects stale results.

### WIP
- [ ] Imported original copied/persisted before processing.
- [ ] Crop/seam/PBR parameters and project ID survive app recreation.
- [ ] Save interruption preserves prior valid WIP.
- [ ] Starter texture never overwrites a user source.
- [ ] Saved project reopens with correct source, settings and PBR maps.

### Preview and zoom
- [ ] CPU final output is identical input to committed Edit preview and PBR maps.
- [ ] GPU live estimate is not misrepresented as final Level 4/5 result.
- [ ] Pause reveals zoom-out; Fit Grid and button/pinch paths work.
- [ ] 3×3–13×13 coverage stays filled on phone portrait/landscape, tablet and foldable constraints.
- [ ] Exiting Inspect does not auto-resume the camera.

### PBR
- [ ] Five maps share source revision and dimensions.
- [ ] 3×3 preview exists for source and all five maps before map editing.
- [ ] Flattened atlas is never used as the generator input.
- [ ] Edge value and gradient tests pass both axes for every map.
- [ ] Non-square sources are not stretched in GL or thumbnails.
- [ ] 1×–4× surface tiling changes renderer UV repetition only, not exported source dimensions.
- [ ] Normal convention/normalization, Height, Roughness determinism and neutral Metallic behavior remain tested.

### Rendering
- [ ] 3D view reflows without being squeezed by fixed map cards.
- [ ] Mini previews show complete tile with Fit.
- [ ] Resize/orientation/background/foreground do not leave black or placeholder maps.
- [ ] GL resources are recreated and latest map snapshots are re-uploaded after context loss.

## 14. Android build and CI constraints — non-negotiable

Preserve unless a concrete independent diagnostic proves a change is necessary:
- minSdk 24.
- compileSdk/targetSdk 36.
- JDK 17.
- Gradle wrapper 8.13.
- AGP 8.10.1.
- Kotlin 2.2.10.
- Current Compose/AndroidX dependency baseline.
- OpenGL ES 2.0 renderer baseline.

Canonical command from repository root:

\`\`\`bash
./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
\`\`\`

Keep \`.github/workflows/android.yml\` intact for this repair. Add pure JVM regression tests to the existing \`testDebugUnitTest\` job. The current workflow does not run \`connectedAndroidTest\`; do not claim Photo Picker, device decoder, CameraX or GL lifecycle device coverage from JVM tests. If emulator instrumentation is needed, propose a separate narrow CI change rather than replacing the existing workflow.

Do not upgrade Android SDK/Gradle/AGP/Kotlin or add GLES3/Vulkan to fix image import, state, algorithm or layout defects. If a codec library is genuinely necessary for API 24, justify the dependency, licence, minSdk compatibility, memory use, release size and package impact before adding it.

The historical CI run #12 verified the previous Level 5 correction and 20 JVM tests only. It does not validate new source changes. Inspect the exact commit's complete workflow before reporting green.

## 15. Explicit preservation rules

- Keep the exact Level 5 periodic boundary-pair averaging in \`SeamBlender.kt\`.
- Keep the exact deterministic hash bit pattern in \`TileableNoise\`.
- Do not substitute the approximate GPU preview for the full CPU final result.
- Do not feed a 3×3 flattened atlas into the PBR generators.
- Do not stretch or crop the active texture to fit a square preview.
- Do not lose the active imported source before PBR or app restart.
- Do not let stale background tasks overwrite current source/maps.
- Do not break API 24 or require GLES3/Vulkan.
- Do not change signing identity or commit signing credentials.
- Do not claim the missing logo is fixed until the exact original user artwork is used.

## 16. Manual image transform before PBR — required Capture and Edit feature

This requirement extends the current recovery task. The application must not be camera-only: every successfully decoded user image within the declared format-support matrix must be eligible for the same editing and PBR preparation path.

### 16.1 User-facing behaviour

Provide manual image adjustment in **both Capture and Edit**, before the committed source is sent to the PBR engine:

- **Scale:** continuous zoom/scale control with a visible value, sensible minimum/maximum, Fit and Reset.
- **Rotation:** continuous angle adjustment plus convenient quarter-turn actions (90° clockwise/counter-clockwise); support arbitrary angles rather than restricting users to 90° increments.
- **Position:** horizontal/vertical repositioning using drag/pan and accessible controls where useful.
- **Preview:** show the complete effect on the actual tile/crop framing. The user can compare, reset, confirm or cancel before proceeding.
- **Consistent semantics:** same transform model, bounds, defaults and rendering rules in Capture and Edit. Use shared composables/components where practical, without forcing camera-only state into the imported-image editor.

Capture must expose adjustment during framing and frozen capture review. Apply the committed transform to the full-resolution ImageCapture pixels, not just a CameraX preview overlay. Camera lens zoom and mirror toggles remain independent capture controls. Edit must expose the same adjustment controls for gallery/SAF images even when no camera is active.

### 16.2 Transform model and processing order

Add a serializable, non-destructive transform spec to the active source/WIP model. It should represent at minimum:
- scale factor;
- rotation angle in degrees;
- normalized X/Y translation or pan;
- pivot (normally image/canvas centre);
- explicit output bounds and fit/cover/fill policy.

Keep the original source immutable. UI interactions update transform parameters and render previews from the original source; do not resample the already transformed preview on every gesture. Commit/render the final transform once at the selected working resolution, using a high-quality deterministic resampler.

Required shared pipeline:
1. Decode and preserve the immutable original source.
2. Normalize EXIF orientation once for imported images; handle camera sensor/display orientation without double rotation.
3. Apply the confirmed user transform (scale, rotation, position) with explicit bounds/fill behaviour.
4. Apply the confirmed crop/aspect ratio.
5. Run the canonical CPU SeamlessProcessor.
6. Validate the canonical single tile and periodic edge/gradient metrics.
7. Generate Albedo, Normal, Displacement/Height, Roughness and Metallic from that exact transformed canonical source revision.
8. Build 3×3 QA atlases only for preview/inspection; never use an atlas as map-generator input.

If implementation evidence requires crop and transform to be ordered differently, document the reason and prove Capture and Edit use the same order. Do not let a live GPU approximation become the PBR input.

### 16.3 Rotation bounds, edge fill and image quality

Rotation can expose canvas corners that were not covered by the original image. Define and test the output-canvas policy rather than allowing black/transparent wedges to appear accidentally. Offer a visible Fit/Contain versus Fill/Cover decision if both are meaningful; show the resulting crop in preview. Preserve source aspect ratio. Do not stretch to fill. Keep the original and transform parameters so the user can revise the decision at any time.

Use one affine transform calculation for preview and final processing. Avoid cumulative resampling and avoid repeatedly allocating full-resolution buffers during drag. A downsampled preview is acceptable, but the final full-resolution render must use the same matrix and policy. Verify interpolation at periodic boundaries and ensure the subsequent seamless processor can still produce a periodic tile.

### 16.4 State, persistence and revision safety

Persist transform parameters with the active WIP and saved project. Restore them across Capture/Edit navigation and app recreation. Confirm/cancel must be explicit; cancelling returns to the previously committed parameters and must not mutate the original image.

Any change to source, orientation, transform, crop or seamless settings increments the relevant revision and invalidates downstream crop/canonical/PBR/QA artifacts. Existing RevisionGuard/request-token rules must reject stale results. A previous map set must never be presented as current for a new transform.

### 16.5 Implementation sequence

1. Trace source selection and full-resolution capture through StudioViewModel to sendEditTextureToPbrStudio(); identify the exact current transform/crop state and persistence model.
2. Add a pure Kotlin/JVM-testable transform spec and affine sampling engine under processing/core. Keep Android Bitmap/Compose/CameraX dependencies outside the core.
3. Add deterministic tests for identity, scale, position, quarter-turn and arbitrary rotation, output bounds, fill policy, non-square images, EXIF-normalized input, and no cumulative resampling.
4. Wire the same transform state into Capture live framing/frozen review and Edit imported-image preview. Ensure actual full-resolution capture and import output use the committed transform.
5. Add save/restore, reset/cancel, revision invalidation and stale-result tests.
6. Route the confirmed transform through crop and canonical CPU processing; prove all five PBR maps and the 3D renderer use the same source revision.
7. Add device checks for CameraX preview/capture alignment, touch gestures, portrait/landscape, large images and API 24 memory constraints.
8. Run the existing test22 focused diagnostic/repair as well as the full unit-test, lint, APK/AAB and CI contract. Do not bypass the existing PBR QA gate.

### 16.6 Acceptance checklist

- [ ] Camera capture can be scaled, rotated and repositioned before commit.
- [ ] Frozen capture review can refine those adjustments before Proceed.
- [ ] The full-resolution capture receives the same confirmed transform as the preview.
- [ ] Imported images can be scaled, rotated and repositioned in Edit before PBR.
- [ ] Capture and Edit share transform semantics and produce equivalent pixels for identical source/settings.
- [ ] EXIF orientation is applied once; camera orientation is not double-applied.
- [ ] Fit/cover/fill behaviour is explicit, previewed and reversible; no accidental stretch or black wedges.
- [ ] Original source remains immutable; transform is non-destructive and persisted.
- [ ] Reset/cancel and WIP restore work.
- [ ] Transform revision invalidates old crop, canonical result, QA and PBR maps.
- [ ] All five maps use the exact transformed canonical source revision.
- [ ] Pure JVM tests pass; device tests verify CameraX alignment and interaction.




## 2026-11-30 — confirmed branding asset and adaptive PBR layout correction

The in-app top bar already uses app/src/main/res/drawable-nodpi/app_logo.png. The user's supplied transparent launcher foreground was also present as ic_launcher_foreground.png. The reason the installed launcher differed was that adaptive launcher XML pointed to a generic vector with the same drawable resource name. The new launcher_foreground_art.png resource has a unique name and both adaptive launcher XML files now reference it. The app name resource is Seamless Studio. Confirm the installed icon on a real launcher because OEM masking and legacy density resources still require visual verification.

The PBR screen has a responsive N-panel. Portrait expands upward from the bottom. Supported landscape has two edge triggers controlling one panel that can slide in from either side; the panel is translucent in landscape only. The selected channel preview is centred and aspect-fitted with checkerboard background.

Projection settings default to Perspective with a 50-degree FOV, permit Orthographic and 25–85 degree FOV, and are saved to project/WIP records with defaults for older JSON.

The Android generator still has five outputs: Albedo, Normal, Displacement/Height, Roughness and Metallic. MatCap/HDRI, full undo/redo and .ssmat interchange are planned until code and tests exist.
