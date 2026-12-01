# PBR-WEB feature index — verified status

Status labels distinguish implemented source + executed Node/build verification from external offline `file://` browser GPU checks.

| Feature | Current status | Verification / Entry point |
|---|---|---|
| Local image import (PNG/JPEG/WebP/GIF/BMP/AVIF, signature + dimension bounds) | Implemented | `src/app.js` (`importSourceFile`, `detectImageFileSignature`, `imageToBuffer`) |
| Five Android-parity PBR generators | Implemented & Node-tested | `src/pbr-core.js` (`makeBaseColor`, `makeHeight`, `makeNormal`, `makeRoughness`, `makeMetallic`) |
| Zero-valued parameter handling (`saturation: 0`, `metallic: 0`, `heightScale: 0`) | Implemented & Node-tested | `src/pbr-core.js` (`finiteNumber`) + `tests/pbr-core.test.mjs` |
| Normal +Y (OpenGL) / -Y (DirectX) & Scharr / Sobel + periodic edges | Implemented & Node-tested | `src/pbr-core.js` (`makeNormal`) + `tests/pbr-core.test.mjs` |
| Selected 2D map preview with real Fit / 1:1 / drag-pan / wheel-zoom | Implemented | `src/app.js` (`renderMapPreview`) |
| Active map PNG export & Export All 5 channel PNGs | Implemented | `src/app.js` (`downloadActiveMap`, `exportAllMaps`) |
| Edit workspace (Crop, Transform, Seam Blend, Edge QA, Before/After, Fit/1:1) | Implemented & Node-tested | `src/index.template.html` + `src/app.js` (`reprocessWorkingTile`) |
| Independent Edit H (U/X) & V (V/Y) repeat preview (all 4 combos, `1..5` tiles) | Implemented | `src/app.js` (`renderEditViewport`) — decoupled from PBR UV tiling |
| Premultiplied-alpha crop / rotate / seam blend & Checkerboard/Grey/Dark/Light backdrops | Implemented & Node-tested | `src/pbr-core.js` (`sampleRgbaPremulBilinear`, `sampleRgbaPremulBicubic`) |
| Four-corner Perspective Pins + convex validator + 3×3 homography rectifier | Implemented & Node-tested | `src/pbr-core.js` (`validateQuad`, `solveHomography`, `rectifyPerspectivePins`) + `src/app.js` |
| Sphere / Cube / Plane meshes + Perspective / Orthographic camera + FOV + orbit/pan/zoom | Implemented (syntax checked) | `src/gl-preview.js` (`buildSphere`, `buildCube`, `buildPlane`) |
| Tangent-space normal mapping & calibrated adaptive POM relief (`parallaxOcclusionMap`) | Implemented (shader source checked) | `src/gl-preview.js` (`parallaxOcclusionMap`) |
| View-space MatCap & HDRI equirectangular controls (explicitly labeled preview-only) | Implemented | `src/gl-preview.js` (`uMode == 1`, `uMode == 2`) |
| Five themes + contrast-aware custom accent + artwork opacity + N-panel collapse + layout presets | Implemented | `src/app.css` + `src/app.js` (`applyAppearance`, `computeContrastForeground`) |
| Undo / Redo command stack + `Ctrl+Z`/`Ctrl+Y` + autosave/recovery banner | Implemented | `src/app.js` (`commitHistory`, `undo`, `redo`, `saveAutosaveDraft`) |
| `.ssmat` Stored-ZIP export/import matching `docs/SHARED_MATERIAL_FORMAT.md` | Implemented & Node-tested | `src/pbr-core.js` (`buildStoredZip`, `readZipEntries`) + `tests/pbr-core.test.mjs` |
| Cooperative chunked map scheduler + progress banner + cancellation | Implemented & Node-tested | `src/pbr-core.js` (`scheduleChunkedMaps`) + `tests/pbr-core.test.mjs` |
| 40 generated monochrome RGBA transparent PNG icons (`assets/icons/*.png`) | Generated, converted & PNG-verified | `assets/icons/*.png` (`128x128` RGBA, 0 border alpha) |
| Deterministic single-file HTML delivery (root `index.html` === `dist/Seamless-Studio-PBR.html`) | Built & hash-verified | `tools/build-single-file.mjs` (`sha256sum` byte-identical) |
| Offline `file://` Chromium & Firefox GPU/POM visual verification | Pending external browser run | Headless Linux container lacks Chromium/Firefox & GPU context |

## Texture import & cross-device input (2026-12-01)
- Desktop drag-and-drop from Explorer/Finder into either PBR model viewport or Edit Tile viewport: implemented in `src/app.js` (`bindImageImportEvents`).
- Explicit Open image / Choose image buttons activate the same native file input: desktop and Android/iOS browser picker path.
- Re-selecting the same file works because the input value is cleared before selection.
- Dropped files are handled locally; browser navigation is prevented. Multiple drops import the first image only with a status message.
- Signature-checked inputs: PNG, JPEG, WebP, GIF, BMP and AVIF. Mobile picker availability and codec decoding depend on device/browser.
- Source wiring inspected; browser/device interaction still requires manual acceptance testing.

## Standalone icon packaging correction — 2026-12-02

- A direct inspection of the current committed `index.html` and `dist/Seamless-Studio-PBR.html` found 0 embedded `.icon-mask` elements, although `src/index.template.html` contains 42 icon slots (33 unique icon names).
- The two generated HTML files are byte-identical and contain no unresolved icon-slot markers, but their icon artwork was omitted from the generated copies. The original `assets/icons/*.png` files and `tools/build-single-file.mjs` remain present.
- Therefore, the current committed standalone outputs must **not** be described as having the complete generated icon set. Rebuild both outputs from a clean checkout with the canonical builder and verify the embedded icon count before release.
- This is a packaging/release blocker; it does not mean the source PNG artwork was deleted. Browser/device import verification also remains pending.

## Native image picker repair — 2026-12-02
- Replaced the HTML `hidden` file input with a visually-hidden/off-screen input. It remains programmatically activatable in mobile browsers that reject picker activation on `display:none` / hidden controls.
- The Open image and both Choose image buttons now call `showPicker()` when available, with a synchronous `input.click()` fallback for Safari and other browsers.
- Broadened the native picker filter to `image/*` plus common explicit extensions so Android gallery and document-provider apps can offer supported image types.
- Captures the selected File before clearing the input, allowing the same image to be selected repeatedly. Adds a picker-cancel status message.
- Image decoding now falls back to `createImageBitmap()` when HTMLImageElement decoding fails, and closes ImageBitmap resources after conversion.
- Applied the repair to editable source, template, CSS, root standalone `index.html`, and `dist/Seamless-Studio-PBR.html`. Root and dist outputs were re-fetched and verified byte-identical.
- Static repository verification passed for picker wiring, fallback decoder, non-hidden input and identical standalone outputs. Real desktop browser and Android device acceptance testing remains outstanding; do not claim device testing has passed.


## Preview renderer correction — 2026-12-02

- Sphere mesh triangle winding is outward-facing for exterior rendering with back-face culling.
- MatCap/HDRI modes fall back to Studio 3-point lighting when their respective local asset has not been loaded.
- Preview asset controls expose Load MatCap and Load HDRI actions, use native local pickers and validate supported format, size and dimensions. HDRI input is an equirectangular LDR image (PNG/JPEG/WebP/AVIF), recommended 2:1; Radiance `.hdr` decoding and PMREM are not implemented.
- Root and dist standalone documents contain the updated source payload. Browser/GPU visual validation remains required.

## Planned Edit-mode paint layers — 2026-12-02

- [ ] Add editable raster layers with create/rename/duplicate/delete/reorder/visibility and lock/unlock.
- [ ] Add alpha-aware Eraser and Clone Stamp tools on the selected unlocked layer.
- [ ] Add seamless wrap-around clone sampling/strokes, layer-aware undo/redo and persistent layer data.
- [ ] Flatten the visible composite only at the canonical Edit-to-PBR handoff.

See `../docs/EDIT_LAYER_TOOLS_SPEC.md`. These features are backlog items, not implemented.
