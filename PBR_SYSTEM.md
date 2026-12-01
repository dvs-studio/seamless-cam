# PBR Material System

All five PBR maps are generated deterministically from the common cropped & seamless-processed source buffer (`GeneratedPbrSet`) with identical output dimensions.

## 1. Albedo (`AlbedoProcessor`)
- Applies per-channel tonal Levels (`inputBlack`, `inputWhite`, `gamma`, `outputBlack`, `outputWhite`) followed by HSL grading (`hueShift`, `saturation`, `lightness`).
- Isolated from modifying Normal, Height, Roughness, or Metallic maps.

## 2. Normal Map (`NormalMapGenerator`)
- Computes periodic wrapped luminance with configurable pre-smoothing and high-pass `fineDetail` boost.
- Runs 3×3 **Scharr** or **Sobel** gradient kernels across periodic boundaries.
- Supports **OpenGL (`+Y`)** and **DirectX (`-Y`)** green-channel conventions plus explicit `invertGreen` override.

## 3. Displacement / Height (`HeightMapGenerator`)
- Extracts tonal luminance, applies `blackLevel`/`whiteLevel` normalization, `midpoint`-pivoted `contrast`, `brightness`, `fineDetail`, `smoothing`, `heightScale`, and `invertHeight`.
- In the OpenGL ES 2.0 3D viewer, geometric displacement is approximated cleanly via **8-step Steep Parallax Occlusion Mapping (POM)** in tangent space (explicitly badged in the viewer).

## 4. Roughness (`RoughnessMapGenerator`)
- Combines inverted surface micro-luminance with high-frequency (`scale = 16`) and low-frequency (`scale = 3`) periodic FBM variation, contrast, highlight-exponent shaping, smoothing, and inversion.

## 5. Metallic (`MetallicMapGenerator`)
- Uses explicit user-controlled `threshold`, `maskStrength`, `contrast`, `variation`, and `metallicAmount` rather than assuming bright pixels are metallic.

## 6. 3D Lighting Model & Interactive Viewer (`PbrMaterialRenderer`)
- Single-pass OpenGL ES 2.0 Cook-Torrance GGX specular BRDF + Schlick Fresnel + metallic/dielectric energy conservation + 3-point studio directional lights + procedural dual-hemisphere studio IBL approximation + ACES-style filmic tone mapping.
- Horizon-attenuated 8-step Steep Parallax Occlusion Mapping (`ndotv` smoothstep scaling) prevents grazing/top-edge UV tearing on Cube, Sphere, and Plane geometries, with explicit `uUvTiling` (`1×`–`4×`) surface repetition control.
- Unrestricted `360°` orthonormalized trackball matrix orbit (no polar angle clamp) and widened pinch-to-zoom range (`1.1f..12.0f`).
- All textures uploaded to GL are scaled periodically via `BitmapBridge` bilinear filtering to power-of-two (`512×512`) with `GL_LINEAR` filtering and `GL_REPEAT` wrapping for universal ES 2.0 compliance.


## PBR source audit and pre-tiling requirements

The complete PBR recovery plan is [RECOVERY_AND_REPAIR_PLAN.md](RECOVERY_AND_REPAIR_PLAN.md).

The PBR transition currently runs the full CPU SeamlessProcessor whereas the Edit viewport is a GLSL approximation. Make the committed CPU result the one canonical buffer for Edit-final preview, all five PBR generators, the material renderer and export.

Before entering map editing:
- Generate all five maps from the same canonical single-tile source and revision.
- Build 3×3 preview atlases for the source and each map.
- Measure value and gradient discontinuity on both wrap axes.
- Display failure per map/axis and allow regenerate/return to Edit.
- Never use a flattened 3×3 atlas as map-generator input.
- Keep the original output dimensions; do not stretch square.

A current GL upload defect needs priority: GlShaderUtils.uploadBitmapToTexture2D forces every image to 512×512, distorting non-square crops. Implement aspect-preserving GLES2 upload. Use GL_OES_texture_npot only when the runtime supports repeat; otherwise use POT backing with periodic gutters and UV scale/bias. Keep the 1×–4× renderer tiling non-destructive.

PBR map upgrades must be testable and retain the five-map contract:
- Albedo: validated Levels, deliberate sRGB/linear handling.
- Height: periodic scalar data, keep POM viewer strength independent from exported height values.
- Normal: periodic wrapped derivatives, normalized vectors, OpenGL/DirectX convention and edge-gradient QA.
- Roughness: deterministic periodic micro/large variation with predictable base-roughness behavior.
- Metallic: neutral default amount; optional user-controlled mask/heuristic, never silently classify metals by brightness alone.

Use responsive measured layouts. The present four-corner breakpoint and fixed side widths can squeeze the 3D stage; mini previews use ContentScale.Crop and hide texture borders. Use Fit, responsive sizing and an expandable 2D inspector. Re-upload the last valid maps after GL context recreation.

## 7. Required transformed-source handoff

PBR generation must consume the confirmed, user-adjusted canonical source. Before handoff, Capture and Edit must both allow manual scale, arbitrary/quarter-turn rotation and X/Y repositioning. This applies equally to captured images and supported imported images.

The PBR engine must never read a transient UI preview or an uncommitted transform. The handoff contract is:
- immutable original + normalized orientation metadata;
- confirmed transform specification and output/fill policy;
- confirmed crop/aspect specification;
- canonical CPU seamless output and matching source revision.

All five generators must consume that same canonical single-tile buffer/revision. A transform or crop change invalidates the old maps and QA results. Preserve source dimensions/aspect and periodicity; do not stretch. The 3×3 atlas remains a QA/display derivative only. PBR controls must not mutate the original or transform state implicitly.

**Implemented and Android-CI-verified status (2026-11-30, Run #32):**
- `StudioViewModel` generates all five maps solely from the single canonical CPU `SeamlessProcessor` buffer and matching source revision (`test28`, `test32`).
- `GlTextureLayout` computes GLES2-safe aspect-preserving allocations (POT periodic gutters + UV scale/bias or runtime-verified NPOT repeat), and `PbrMaterialRenderer` re-uploads cached CPU maps automatically across GL context recreation (`test21`).
- `PbrPreTilingQa` builds display/QA-only 3×3 atlases and evaluates true signed per-channel edge slope continuity (`maxChannelSignedSlopeDiff`) plus value continuity across all six buffers (`test22`, `test27`–`test28`). See [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).



## Normal-map edge reconciliation — verified in Run #32

After normal-map encoding, `NormalMapGenerator` reconciles left/right and top/bottom boundary pairs. For each opposite pair it computes the rounded channel-wise average and writes that same encoded RGB value to both boundary pixels. This preserves the pair's average encoded vector while making wrap samples equal. Run #32 passed the 34-test JVM suite with this implementation.

This output-boundary safeguard does not replace periodic wrapped derivatives in the Scharr/Sobel kernel. Preserve both. Keep value/gradient QA active; do not widen thresholds to hide a regression. Confirm tangent-space appearance on a real device/material before production release.


## 2026-11-30 — perspective camera, adaptive editor and cross-platform renderer contract

The Android renderer already used Matrix.perspectiveM; its previous 42-degree FOV was fixed and had no visible projection selector. The new camera state adds Perspective (default) and Orthographic (optional), with adjustable 25–85 degree FOV (50-degree default). SavedProjectRecord and WipManifest use defaulted serializable fields so old JSON remains compatible. Camera mode/FOV are persisted with the material/WIP state.

The new PBR N-panel is one panel, not two. Portrait opens upward from the bottom and is opaque. Supported landscape windows have two triggers; left opens from left, right opens from right, and either operates the same logical panel. Landscape is translucent; portrait remains opaque. Layout selection uses available window size rather than device identity. Compact-height landscape phones must retain a comfortable fallback.

Each selected map tab displays its own centred 2D preview, fit-to-view, zoom/pan, checkerboard and dimensions before the selected map's controls. Keep the 3D stage visible and do not restart map generation simply because a panel opens.

Current Android map contract:
- Albedo/Base Color: AlbedoProcessor.
- Normal: NormalMapGenerator.
- Displacement/Height: HeightMapGenerator.
- Roughness: RoughnessMapGenerator.
- Metallic: MetallicMapGenerator.

PbrPipeline.kt dispatches to those generators. PbrMaterialRenderer.kt is the GLES2 preview. PbrMeshBuilder.kt owns Cube/Sphere/Plane meshes, normals, tangents, bitangents and UVs. MaterialExporter.kt writes the current ZIP plus material-settings.json; it is not yet the new .ssmat interchange format.

MatCap and equirectangular HDRI are cross-platform requirements, not current Android features. MatCap is a view-aligned normal-to-image lookup and stylised reflection approximation; it is not a physical environment light. An equirectangular 2:1 image is a direction-based environment map. Roughness-correct glossy reflection requires prefiltered mip levels/PMREM or equivalent. A single unfiltered panorama sample is a preliminary preview only. Use local files, explicit GPU memory limits, resource release and GL context-loss re-upload. Keep a safe studio-light fallback. True Radiance HDR/EXR decode requires an audited decoder; PNG/JPEG/WebP are the baseline panorama formats.

See docs/CROSS_PLATFORM_PBR_SPEC.md and docs/SHARED_MATERIAL_FORMAT.md for the complete platform contract.

## 8. Restored GLES2 POM Relief Calibration & Export Alpha Guard (`2026-12-01`)

- **`PbrMaterialRenderer.kt` & `PbrReliefSettings`:** Removed the hidden `heightScale * 0.08f` multiplier and replaced the fixed 8-layer march with a calibrated, GLES2-compliant constant-bound `for (int i = 0; i < 32; i++)` adaptive ray march (`Low` 6–12, `Med` 10–20, `High` 16–32 based on `ndotv`), `heightMidpoint` offset, linear intersection refinement, horizon UV clamp `[-0.22, 0.22]`, exact `0.0f` bypass when disabled or zero, and shared periodic `fract(uv)` across Albedo, Normal, Height, Roughness, and Metallic (`test37`).
- **Isolation from map generation & geometry caveats (`PbrScreen.kt`, `StudioViewModel.kt`):** Dragging Relief Amount, Midpoint, Quality, or the Relief Preview toggle updates only GLES2 uniforms (`updatePbrReliefSettings`) without regenerating CPU PBR maps. `HeightControls` displays uploaded preview height resolution vs full canonical export dimensions and includes the persistent POM-vs-true-silhouette explanation.
- **Alpha preservation (`AlbedoProcessor.kt`, `OverallExportDialog`):** Albedo processing preserves source alpha, and exporting JPEG Albedo on a transparent PNG source shows an explicit warning recommending PNG (Lossless).
