# PBR-WEB changelog

## 2026-12-01 — Complete PBR-WEB source rebuild, Nano Banana 2.1 icon pipeline, unit tests & deterministic single-file build
- **`src/pbr-core.js`:** Replaced heuristic starters with Android-parity `makeBaseColor` (HSL + linear-light levels/gamma, zero-safe `finiteNumber`), `makeHeight`, `makeNormal` (Scharr/Sobel + OpenGL `+Y` / DirectX `-Y` + periodic boundary equality), `makeRoughness` & `makeMetallic` (`TileableNoise` periodic FBM); added premultiplied-alpha bilinear/Catmull-Rom bicubic resampling (`sampleRgbaPremulBilinear`, `sampleRgbaPremulBicubic`), `applyEditTransformAndCrop`, cosine `blendSeams`, `validateQuad` / `solveHomography` / `rectifyPerspectivePins`, `evaluateEdgeQa`, cooperative `scheduleChunkedMaps` with cancellation, and pure-JS Stored-ZIP `.ssmat` reader/writer (`buildStoredZip`, `readZipEntries`) with traversal/symlink/duplicate/ratio/size checks.
- **`src/gl-preview.js`:** Implemented WebGL2 renderer supporting `Sphere`, `Cube`, and `Plane` meshes with UVs and tangent basis; `Perspective` and `Orthographic` projections; 2-axis orbit, Shift/middle/right pan, scroll zoom, resetCamera; all 5 PBR map uploads & tangent-space sampling; calibrated adaptive `parallaxOcclusionMap()` with zero-relief bypass and shared displaced `fract(uv)`; view-space `vViewNormal` MatCap lookup; equirectangular HDRI exposure/rotation/intensity (explicitly labeled preview-only); `webglcontextlost`/`webglcontextrestored` lifecycle + full `dispose()`.
- **`src/index.template.html`, `src/app.css`, `src/app.js`:** Built complete two-workspace UI (`Edit Tile` & `PBR Studio`) with multi-format image import (`image/*` + signature & decoded-dimension guards up to 2K working buffers), independent Edit H/V repeat (`1..5`), Checkerboard/Grey/Dark/Light backdrops, draggable TL/TR/BR/BL Perspective Pins, full Android-equivalent controls across 5 channel tabs, real Fit/1:1/pan/zoom on 2D & Edit viewports, contrast-aware `--accent`/`--accent-fg`, working `.n-panel.collapsed`, workspace layout presets, Undo/Redo history (`Ctrl+Z`/`Ctrl+Y`), `.ssmat` ZIP archive round-trip matching `docs/SHARED_MATERIAL_FORMAT.md`, Export All 5 PNGs, and safe `localStorage` autosave/recovery.
- **`assets/icons/*.png` & `tools/build-single-file.mjs`:** Generated 40 monochrome tool glyphs with Nano Banana 2.1, converted/validated to `128x128` RGBA transparent PNG masks (0 border alpha), fixed JS `revokeObjectURL(url)` false-positive in `build-single-file.mjs` URL check, and built deterministic byte-identical `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html`.
- **`tests/pbr-core.test.mjs`:** Added and ran 9 unit test suites (`node PBR-WEB/tests/pbr-core.test.mjs` — all 9 pass). Offline `file://` Chromium/Firefox WebGL2 runtime test remains pending on a browser host.

## 2026-12-01 — Incomplete Web starter audited; single-file delivery and icon pipeline specified
- Audited initial starter files, confirmed zero-saturation/accent-cascade/fake-zoom/lifecycle defects, wrote `COMPLETION_AUDIT_AND_REBUILD_PLAN.md` and `ICON_GENERATION_SPEC.md`, and switched `build-single-file.mjs` to `src/index.template.html`.

## 2026-12-01 — Desktop and Android-compatible local texture import
- Replaced label-only picker activation with explicit buttons invoking the native file input during a user click.
- Added desktop drag-and-drop to both PBR model and Edit Tile viewports; prevents browser navigation to dropped files.
- Unified picker and drop imports through one signature-checked local decode/PBR pipeline.
- Reset file input after selection so the same image can be selected again; catch signature/decode errors and report them in the app status bar.
- Android/touch browsers use the native image/document picker; desktop drag-and-drop is an additional path.


## 2026-12-02 — Sphere orientation and preview asset loading

- Corrected sphere triangle winding so the exterior faces outward; inward-facing indices could make the material preview appear hollow or black-hole-like under back-face culling.
- MatCap and HDRI modes now fall back to Studio 3-point lighting when their respective local assets are absent.
- Added explicit Load MatCap and Load HDRI buttons with native local file pickers, same-file reselection, decode/dimension checks, size limits and status feedback. Supported image formats are PNG, JPEG, WebP and AVIF. HDRI images should be equirectangular 2:1 panoramas. This is an LDR panorama preview, not Radiance .hdr decoding or PMREM lighting.
- Updated both standalone HTML payloads. Desktop/browser visual and GPU acceptance testing remains outstanding.