# Image Processing Engine

## 1. Non-Destructive Cropping (`CropEngine`)

Raw camera captures and imported gallery photos are preserved uncropped in memory or app-private storage. `CropSpec` stores `AspectRatioOption` (`1:1`, `3:2`, `2:3`, `5:4`, `4:5`, `16:9`, `9:16`), `zoom` (`1.0..8.0`), and normalized `panX`/`panY` (`-1.0..1.0`). Cropped sampling uses clamped bilinear interpolation.

## 2. Periodic Tileable Noise (`TileableNoise`)

Value noise and 3-octave FBM map `[0, 1) × [0, 1)` onto an integer lattice of size `period = max(2, round(noiseScale))`, wrapping lattice indices modulo `period` via `wrapIndex`. Quintic smoothstep interpolation guarantees `C2` continuity and exact mathematical periodicity across X=0/1 and Y=0/1.

## 3. Periodic Curl & Edge Deformation (`PeriodicDeformation`)

Deformation offsets `(du, dv)` combine integer-harmonic sine/cosine torus waves (scaled by `curlFrequency` and `curlIntensity`) with two independent periodic FBM channels (scaled by `noiseAmount` and `noiseScale`, seeded deterministically from `seed`). Coordinates wrap modulo `1.0` before periodic bilinear sampling.

## 4. Seam Blending Levels 0–5 (`SeamBlender`)

Both live GPU preview (`SeamlessPreviewRenderer`) and full-resolution CPU export (`SeamBlender`) implement progressive seam repair while keeping interior pixels intact:
- **Level 0**: No additional blending (pure periodic warp).
- **Level 1**: Narrow smoothstep edge bleed across horizontal and vertical wrap margins.
- **Level 2**: Stronger bidirectional cosine cross-fade controlled by `blendWidth` and `blendSoftness`.
- **Level 3**: Multiscale frequency decomposition separating low-frequency color drift (wide blend) from high-frequency surface detail (tight edge blend).
- **Level 4**: 3-band multiscale blend plus 6 passes of iterative Jacobi boundary-difference relaxation.
- **Level 5**: Maximum iterative seam repair (3-band multiscale blend + 14 passes of boundary relaxation clamped outside the seam zone).


## Canonical final preview, 3×3 pre-tile QA and cancellation

The live GPU shader in SeamlessPreviewRenderer.kt is an approximation; the committed CPU path in SeamlessProcessor.kt uses PeriodicDeformation and full SeamBlender Levels 0–5. They are not pixel-equivalent today. Keep the GPU approximation for low-latency moving camera feedback, but make a full CPU processed buffer the single canonical source after capture/import commit. That same buffer must power the committed Edit preview, five PBR maps, 3D renderer and export.

Before PBR map editing, create a separate 3×3 atlas for the canonical single tile and each of the five generated maps. Measure both edge sample and local gradient continuity on horizontal/vertical boundaries. This atlas is for preview/QA only; map generators must run on the original canonical single tile, never on the flattened 3×3 atlas.

Preserve the Level 5 pairwise edge averaging in SeamBlender. Do not weaken the left/right and top/bottom equality enforcement.

Cancellation must never return a partial image as a valid result. The existing optional cancellation path can return an intermediate crop or partially populated deformation. Propagate coroutine cancellation/exception and discard partial buffers; stale request revisions must not be published.

## 5. Manual image transform (Capture and Edit)

Capture and Edit must both support non-destructive manual image scaling, rotation and position adjustment before the image is committed to PBR. This applies to camera captures and to any imported image accepted by the supported decoder matrix.

Use one shared transform specification and pure JVM processing implementation. Store scale, rotation angle, normalized X/Y offset, pivot and explicit output-bounds/fill policy. Keep the immutable original untouched; preview changes must be derived from the original plus current parameters, not by repeatedly resampling a prior preview. Render the confirmed transform once at final resolution.

Normalize imported EXIF orientation exactly once. Keep CameraX optical zoom, sensor orientation and mirror controls separate from the post-capture transform. The full-resolution captured image must receive the same transform as the Capture preview/review. Edit must expose equivalent controls for imported gallery/SAF images.

Required order: original decode → orientation normalization → confirmed user transform → crop/aspect framing → canonical CPU seamless processing → periodic QA → all five PBR maps. If code evidence requires another order, document it and keep Capture/Edit identical. Define rotation bounds and fit/cover/fill behaviour explicitly; preserve aspect, never stretch, and show any crop/fill consequence before confirmation. Persist the transform with WIP and invalidate all downstream artifacts when it changes. See AGENTS.md and docs/RECOVERY_AND_REPAIR_PLAN.md for implementation and regression requirements.

**Implemented architecture (`ImageFormatInspector` + `BitmapBridge` + `ImageTransformEngine` + `SeamlessPreviewRenderer` + `SeamlessProcessor`):**
- **Unrestricted multi-format import:** `BitmapBridge.decodeUriDetailed` spools any selected `content://` URI once into a seekable cache file, probes container magic bytes via `ImageFormatInspector` (ignoring generic/wrong MIME hints and missing extensions), attempts API 28+ `ImageDecoder` with automatic `BitmapFactory` + single-pass `ExifInterface` fallback, and normalizes to `ARGB_8888`.
- `ImageTransformSpec` stores `scale`, `rotationDegrees`, `offsetX`, `offsetY`, `pivotX`, `pivotY`, and `TransformFillPolicy` (`COVER_FILL` with analytical minimum cover scale, `FIT_MIRROR` continuous reflection, `FIT_CLAMP` edge clamping).
- Final CPU rendering composes user transform and `CropSpec` in a single bilinear pass (`ImageTransformEngine.applyTransformAndCrop`) from the EXIF-normalized original source (`wrapEdges = (seamBlendLevel == 0)` in `PeriodicDeformation` and high-frequency `strength = 1.0f` in `SeamBlender` Level 3–5). See [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).




## Android CI verification — 2026-11-30

The Capture/Edit transform, import, canonical processing and PBR QA changes are verified by [Android CI Run #32](https://github.com/dvs-studio/seamless-cam/actions/runs/46395452143), commit `a33ab4ffe022c72115ee5e5a823c7269a4822391`. The 34-test JVM suite, lint, debug/release APK assembly, release bundle, APK signature checks and artifact upload passed.

Regression fixes included:
- WBMP MIME detection precedes generic BMP substring matching.
- Transform persistence coverage compares pre-transform and post-transform revisions.
- The synthetic periodic-gradient QA fixture amplitude is within its intended test envelope; production QA thresholds were not relaxed.
- Opposite normal-map boundary samples are reconciled to their channel-wise pair average, while periodic derivative generation remains active.

This does not replace device validation of CameraX capture alignment, gallery/SAF decoders, gestures, WIP restoration or GLES context recovery.

## 6. PNG Alpha Preservation, Perspective Pins & Independent Edit Repeat (`2026-12-01`)

- **End-to-end RGBA preservation (`PixelBuffer`, `ImageTransformEngine`, `CropEngine`, `SeamBlender`, `AlbedoProcessor`, `PbrPreTilingQa`):** Mixed-transparency resampling now converts to premultiplied linear RGB before bilinear or 4×4 Catmull-Rom bicubic filtering and un-premultiplies cleanly (`bilerpArgb`, `sampleClampedBilinearPremul`, `sampleClampedBicubicPremul`), eliminating black/white edge halos while preserving opaque pixels via an exact fast path. `SeamBlender` enforces pairwise periodic boundary equality across all four RGBA channels, and `PbrPreTilingQa` checks alpha jumps alongside R/G/B (`test39`).
- **Four-corner planar homography (`PerspectivePinEngine`, `SeamlessProcessor`):** Validates quad bounds, minimum edge span, segment non-intersection, strict convexity, Shoelace area, and projective denominator stability (`validateQuad`), solves a closed-form 3×3 planar homography (`solveHomographyOrNull`), and inverse-resamples before transform/crop (`rectify`) without triggering silent seam blending when `seamBlendLevel == 0` (`test40`–`test42`).
- **Edit-only H/V repeat (`SeamlessPreviewRenderer`, `EditTilePreviewSettings`):** Disabled axes clamp cleanly to `[0, 1)` without sampling neighbor tiles, composite over configurable Checkerboard / Grey / Dark / Light backdrops, and never alter `pbrUvTiling` or canonical pixels (`test38`).
