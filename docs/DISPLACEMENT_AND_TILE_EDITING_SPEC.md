# Displacement, Edit-Mode Repeat and Perspective Pin Specification

Status: implemented in Android (`app/`, `test37`–`test42`), pending fresh GitHub Actions Android CI verification; Web and Windows remain separate per `docs/PROJECT_BOUNDARIES.md`.

## 1. Findings from the current Android renderer

The current `PbrMaterialRenderer.kt` still contains a `parallaxOcclusionMap()` fragment-shader path. It builds a tangent-space view vector, samples the displacement map, marches through a fixed 8 depth layers and offsets the UV lookup. The height uniform is currently assigned from `HeightParams.heightScale * 0.08f`; the default height setting is 0.5, so the default shader value is 0.04. The shader also returns wrapped UVs, and the map sampling path wraps them periodically.

This means the current implementation is not completely missing POM in the checked-in `main` source. The likely reasons it can appear to have disappeared or become too subtle are:
- The UI value is attenuated by the hard-coded `0.08` multiplier before reaching the shader.
- The ray march is limited to 8 samples, which can make shallow relief look weak or stepped.
- The displacement map is uploaded to the preview with a 512 px maximum edge, so high-frequency relief can be lost in the live preview even when export resolution is higher.
- The technique shifts texture lookups; it does not move mesh vertices or change the silhouette. On a front-facing view, or a low-contrast height map, the effect can be difficult to notice.
- The current shader also uses the sampled height as a simple AO approximation. That is not a substitute for POM or a physically derived ambient occlusion map.

Before changing code, reproduce with a deliberately high-contrast test height map (alternating raised/recessed bands), a Plane mesh, oblique camera angle and a visible non-zero height scale. Compare the same material at 0 and at a strong test scale. This separates a broken shader path from low-contrast input, camera angle or upload-resolution limitations.

## 2. Recommended visible displacement fix

### Immediate recommended fix: restore and expose Parallax Occlusion Mapping
- Keep POM in the fragment shader and make it an explicit Preview Relief control. Do not silently remove it when changing projection, UV repeat, map generation or preview lighting.
- Remove the unexplained fixed `heightScale * 0.08f` attenuation. Define one documented conversion from the UI's normalised height amount to a renderer-space depth value. Keep the UI range bounded and calibrate it with test maps rather than stacking hidden multipliers.
- Provide an obvious live Height/Relief amount control, a midpoint control, a Relief Preview on/off switch and a one-tap reset. The visible preview should respond while the slider is dragged, without regenerating the five map images.
- Use an adaptive ray-march sample count based on the tangent-space view angle and a user-selected preview quality. A sensible mobile starting point is a low-cost adaptive range around 8–16 samples, with an optional higher setting around 24–32 for capable devices. These are tunable targets, not fixed guarantees.
- Interpolate between the last samples around the height-field intersection to reduce visible stepping. Clamp extreme grazing-angle offsets to avoid texture swimming and unstable UV jumps.
- Preserve periodic sampling so relief crosses tile boundaries without a discontinuity. The height map, base colour, normal, roughness and metallic must all use the same displaced UV coordinate unless a channel-specific transform is deliberately exposed.
- Keep the existing GLES2 path valid: no tessellation shader dependency, no mandatory compute shader, and no requirement for a newer graphics API.
- Use a low-resolution or downsampled height texture for the interactive mobile preview if necessary, but preserve the original/high-resolution map for export. Show the preview resolution so users understand the trade-off.

### What the effect should look like
- At a shallow camera angle, raised areas should visibly shift relative to recessed areas as the camera orbits.
- Brick joints, stone grooves, fabric weave and carved lines should look recessed/raised, not merely darker or brighter.
- The effect should remain visible on the Plane preview as well as Sphere and Cube.
- At zero relief, the result must match the non-POM baseline exactly.
- At high relief, the shader must avoid extreme texture swimming, sudden UV wrap seams and flickering.

### POM versus true geometry displacement
POM is a view-dependent surface illusion. It can strongly suggest depth and make the texture appear to alter the surface, but it does not change the mesh silhouette, actual vertex positions, collision geometry or cast silhouette shadows. Explain this in a persistent tooltip.

A later Advanced option may add true mesh displacement using a subdivided preview mesh and vertex displacement. GLES2 has no tessellation stage, so this would require controlled mesh subdivision/CPU mesh generation or a different renderer. Keep it optional, budgeted and clearly separate from POM. Do not impose a fixed low global maximum on user-authored relief strength; instead expose the live quality/memory trade-off, show a warning for expensive settings and preserve a safe mobile default.

## 3. Edit-mode horizontal and vertical repeat controls

These switches belong only to the pre-PBR Edit workspace's tile preview. They must not appear as Edit-mode controls inside the PBR channel N-panel, and must not change the PBR engine's material UV repeat.

Provide two independent switches:
- Repeat horizontally (U/X): repeat copies to the left and right.
- Repeat vertically (V/Y): repeat copies above and below.

Four states must be supported:
| Horizontal | Vertical | Preview result |
|---|---|---|
| Off | Off | One tile only |
| On | Off | Horizontal strip; no vertical repeat |
| Off | On | Vertical strip; no horizontal repeat |
| On | On | Full 2D repeating grid |

Implementation notes:
- Use independent booleans in edit-preview state. Do not overload `pbrUvTiling`, which is a separate PBR preview setting.
- When one axis is disabled, clamp or stop neighbour generation on that axis; do not merely hide the neighbour cards while continuing to sample repeated pixels.
- Keep zoom, pan, tile count and preview-fit separate from the two repeat booleans.
- Offer an optional small tile-count selector for each enabled axis, with a responsive preview that never allocates a huge bitmap for the grid. Draw repeated copies in the view/renderer rather than baking a giant composite image.
- Provide a centre-tile outline and axis labels so it is obvious which direction is repeating.
- State changes affect preview only. They must not rewrite source pixels, crop, seamless processing, PBR maps or exported image dimensions.

## 4. Transparent PNG tile preview

Transparent PNGs are first-class seamless texture inputs, including wall decals, foliage cards, grunge overlays and layered game textures.
- Preserve source alpha through import, crop, transform, perspective correction, preview and PNG export.
- Show a checkerboard only behind transparent pixels. Provide a background toggle for neutral grey, dark, light and checkerboard so users can inspect semi-transparent edges.
- Repeating preview must alpha-composite each tile correctly; never flatten against black or white unless the user explicitly chooses an opaque export.
- Offer a checkerboard scale control and a background colour independent from the UI theme.
- Edge QA must inspect RGBA boundaries, not RGB alone. Transparent pixels may contain useful edge colour; avoid destructive alpha premultiplication or colour bleeding during resampling.
- Include a visual alpha indicator and a warning if the selected export format cannot preserve transparency.

## 5. Perspective Pin / Tile Rectification tool

Purpose: correct an already captured image of a planar surface when the intended tile is a rectangular wall, floor, panel, poster or other flat material photographed obliquely. It is not a 3D camera perspective control and not a freeform mesh warp.

### Interaction
- Add a dedicated `Perspective Pins` mode in Edit, adjacent to crop/transform tools.
- Overlay four large draggable corner handles on the source preview: top-left, top-right, bottom-right and bottom-left.
- User places each handle on the four corners of the planar region they want to turn into a rectangular tile.
- Draw connecting guide edges and a translucent selected quadrilateral. Support pinch zoom/pan without accidentally moving a pin; use a clear handle hit target.
- Add straight-edge guides, optional horizontal/vertical line hints and a centre crosshair.
- Offer Reset, Undo, Redo, Fit, Apply and Cancel. Include a toggle to lock output aspect ratio and a numeric output width/height option.
- Keep the original source available for before/after comparison. Applying creates a non-destructive transform step and must be undoable.

### Processing
- Solve a 3×3 projective homography from four source-corner points to the destination rectangle (8 independent degrees of freedom after normalisation).
- Rasterise by inverse mapping: for every output pixel, transform its coordinate through the inverse homography to find the source location, then sample with a high-quality reconstruction filter.
- Use bilinear as a minimum; prefer bicubic or Lanczos for final-quality resampling where ringing/overshoot is controlled. Use premultiplied-alpha-aware filtering internally and convert back correctly to preserve translucent edges.
- Validate that the quadrilateral is convex, has non-zero area, is not self-intersecting and is not so close to degenerate that the homography becomes unstable. Prevent pins from crossing.
- If the user captures a non-planar wall with strong depth changes, explain that a single homography cannot correct all depth planes. The tool corrects one planar region only.
- The output aspect ratio may be chosen manually; a homography cannot infer the real-world metric ratio from four corners alone without additional known geometry.

### Seamless-texture hand-off
- After rectification, show the result in the Edit tile preview with horizontal and vertical repeat switches.
- Let the user fine-adjust crop, scale, rotation, pan and tile placement after perspective correction.
- Run edge/seam QA on the rectified image. Perspective correction does not automatically guarantee seamless opposite edges.
- Preserve alpha where present; perspective warp outside the source quadrilateral must use transparent fill by default for transparent PNG work, with an explicit alternative edge-fill policy for opaque images.
- Do not silently run destructive seamless blending when the user only asked to rectify perspective.

## 6. Acceptance and regression tests

### Displacement
- Confirm the POM function is reachable and the non-zero UI value reaches the shader without a hidden attenuation that makes it ineffective.
- Zero height amount is visually identical to the non-POM baseline.
- High-contrast stepped height map visibly shifts under camera orbit on Plane, Sphere and Cube.
- Head-on view is subtle; grazing view is stronger but remains stable and does not swim excessively.
- PBR repeat remains periodic at all four tile edges while POM is enabled.
- Low/medium/high preview quality changes sample cost/quality without changing exported map pixels.
- GL context loss/recreation restores the height texture and relief state.
- No POM work runs when relief is disabled or height scale is effectively zero.

### Edit repeat and alpha
- Test all four horizontal/vertical toggle combinations.
- Toggling repeat does not mutate source pixels, crop or PBR UV tiling.
- Transparent PNG repeats with preserved alpha over checkerboard and alternate backgrounds.
- Semi-transparent pixels do not develop dark/bright fringes after perspective correction and preview.
- Very wide/tall viewports and small phone screens keep tile controls reachable.

### Perspective pins
- Rectify a synthetic photographed rectangle with known four corners and verify straight edges and expected output dimensions.
- Test portrait/landscape, rotated input, transparent PNG, edge pins, narrow quadrilateral, crossed pins and degenerate pins.
- Verify undo/redo, cancel and before/after restore the exact source and output.
- Verify a non-planar image warning and that applying perspective correction does not claim seamless edges are automatically fixed.

## 7. Research references

- PlayCanvas parallax mapping documentation explains height scale, sample budgets, view-angle-dependent cost and the silhouette limitation of POM: https://github.com/playcanvas/developer-site/blob/main/docs/user-manual/graphics/physical-rendering/parallax-mapping.md
- NVIDIA GPU Gems 2, Per-Pixel Displacement Mapping with Distance Functions, discusses the distinction between simple parallax and more accurate relief mapping: https://developer.nvidia.com/gpugems/gpugems2/part-i-geometric-complexity/chapter-8-pixel-displacement-mapping-distance-functions
- MIT Foundations of Computer Vision, Homographies, describes projective transforms and their use in perspective correction of planar surfaces: https://visionbook.mit.edu/homography.html
- OpenCV homography tutorial describes estimating a planar projective transform from point correspondences and applying perspective correction: https://docs.opencv.org/4.x/d9/dab/tutorial_homography.html
- MIT Computational Photography chapter explains four-corner perspective correction, inverse warping and the planar-scene limitation: https://people.csail.mit.edu/fredo/comp-photo-book/06-warping-and-morphing-07-perspective-distortion-and-its-correction.html