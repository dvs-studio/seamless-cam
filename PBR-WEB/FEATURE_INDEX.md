## Implementation update — 2026-12-09

- [x] A selectable Mirror Opposite Edges route now complements multiscale blending.
- [x] Mirrored mode preserves its input buffer, uses premultiplied-alpha blending, feathers the opposite-side sample and locks opposite RGBA border pixels.
- [x] Mirrored controls: source inset (default 30 px), bleed distance (30 px), opacity and blend softness.
- [x] Pre-PBR Levels/HSL panel controls Base Color only; the original working source remains the input context for other PBR channels.
- [x] Standalone root and `dist` HTML bundle regenerated from the current sources with inline code, CSS and icon assets.
- [x] Core/app/preview JavaScript syntax checked; direct runtime smoke check passed for source immutability, no-op opacity, untouched centre and periodic border equality.
- [x] Full 14/14 Node core test suite (`node PBR-WEB/tests/pbr-core.test.mjs`) passes; browser `file://`/offline/WebGL2 interaction test remains outstanding.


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
| Edit Paint Layers (create/rename/dup/delete/reorder/visibility/lock) + Layer Lock guards | Implemented & Node-tested | `src/pbr-core.js` (`createLayerStack`, `addEmptyLayer`, `toggleLayerLock`, `flattenVisibleLayers`) + `src/app.js` |
| Alpha-clearing Eraser & Clone Stamp (`Active`/`Composite`, stable stroke offset, seamless wrap) | Implemented & Node-tested | `src/pbr-core.js` (`applyEraserStroke`, `applyCloneStampStroke`) + `src/app.js` + `tests/pbr-core.test.mjs` |
| IndexedDB WIP recovery + editable `.json` layer project persistence + `pointercancel` rollback | Implemented (Node logic + template/CSS checked) | `src/app.js` (`saveWipToIdb`, `loadWipFromIdb`, `saveEditableProjectJson`, `loadEditableProjectJson`) |
| Sphere / Cube / Plane meshes + Perspective / Orthographic camera + FOV + orbit/pan/zoom | Implemented (syntax checked) | `src/gl-preview.js` (`buildSphere`, `buildCube`, `buildPlane`) |
| Tangent-space normal mapping & calibrated adaptive POM relief (`parallaxOcclusionMap`) | Implemented (shader source checked) | `src/gl-preview.js` (`parallaxOcclusionMap`) |
| View-space MatCap & HDRI equirectangular controls (explicitly labeled preview-only) | Implemented | `src/gl-preview.js` (`uMode == 1`, `uMode == 2`) |
| Five themes + contrast-aware custom accent + artwork opacity + N-panel collapse + layout presets | Implemented | `src/app.css` + `src/app.js` (`applyAppearance`, `computeContrastForeground`) |
| Undo / Redo command stack (`20` bounded snapshots) + `Ctrl+Z`/`Ctrl+Y` + autosave/recovery banner | Implemented | `src/app.js` (`commitHistory`, `undo`, `redo`, `saveAutosaveDraft`) |
| `.ssmat` Stored-ZIP export/import matching `docs/SHARED_MATERIAL_FORMAT.md` | Implemented & Node-tested | `src/pbr-core.js` (`buildStoredZip`, `readZipEntries`) + `tests/pbr-core.test.mjs` |
| Cooperative chunked map scheduler + progress banner + cancellation | Implemented & Node-tested | `src/pbr-core.js` (`scheduleChunkedMaps`) + `tests/pbr-core.test.mjs` |
| Generated monochrome RGBA transparent PNG icons (`assets/icons/*.png`) | Generated, converted, PNG-verified & embedded (`49` masks) | `assets/icons/*.png` (`128x128` RGBA, 0 border alpha) -> `iconMasks=49`, `dataSlots=0` |
| Deterministic single-file HTML delivery (root `index.html` === `dist/Seamless-Studio-PBR.html`) | Built & hash-verified | `tools/build-single-file.mjs` (`sha256: be2b290cd...e3850`, `12/12` Node tests pass) |
| Offline `file://` Chromium & Firefox GPU/POM visual verification | Pending external browser run | Headless Linux container lacks Chromium/Firefox & GPU context |

## Texture import & cross-device input (2026-12-01)
- Desktop drag-and-drop from Explorer/Finder into either PBR model viewport or Edit Tile viewport: implemented in `src/app.js` (`bindImageImportEvents`).
- Explicit Open image / Choose image buttons activate the same native file input: desktop and Android/iOS browser picker path.
- Re-selecting the same file works because the input value is cleared before selection.
- Dropped files are handled locally; browser navigation is prevented. Multiple drops import the first image only with a status message.
- Signature-checked inputs: PNG, JPEG, WebP, GIF, BMP and AVIF. Mobile picker availability and codec decoding depend on device/browser.
- Source wiring inspected; browser/device interaction still requires manual acceptance testing.

## Standalone icon packaging resolution — 2026-12-02

- **Resolved:** Re-ran `node PBR-WEB/tools/build-single-file.mjs` from current source; both `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html` are byte-identical (`sha256: be2b290cd1ff2695341b01395772be9055c10cc7e76776345f4760c1ff0e3850`) with `iconMasks=49`, `dataSlots=0`, and `httpUrls=0`. Browser/device import and GPU verification remain pending outside the container.

## Edit-mode paint layers — 2026-12-02 (implemented & Node-tested; browser UI test pending)

- [x] Added editable raster `EditLayerStack` with create, rename, duplicate, delete, reorder, visibility, and lock/unlock (`src/pbr-core.js`, `src/app.js`, `src/index.template.html`).
- [x] Added alpha-clearing `applyEraserStroke` and offset-stable `applyCloneStampStroke` on the selected unlocked layer with `Active` / `Composite` sampling modes (`src/pbr-core.js`, `tests/pbr-core.test.mjs`).
- [x] Added seamless wrap-around clone sampling/strokes, `pointercancel` stroke rollback, `20`-snapshot undo/redo history, IndexedDB WIP recovery, and `.json` editable project save/load (`src/app.js`).
- [x] Flattens visible layers via premultiplied Porter-Duff compositing (`flattenVisibleLayers`) into the canonical Edit-to-PBR handoff without breaking `.ssmat`.
- [ ] Run manual offline `file://` Chromium/Firefox UI verification for layer brush strokes, clone source reticles, and IndexedDB WIP recovery.

See `../docs/EDIT_LAYER_TOOLS_SPEC.md`.


## Camera input proposal — 2026-12-13 (not implemented)

| Capability | Status | Implementation boundary |
|---|---|---|
| Direct local camera via `getUserMedia()` | Proposed | User-initiated permission, device picker, local video preview and capture-to-canvas; no stream upload |
| User-entered IP camera address | Proposed | Snapshot/MJPEG HTTP(S) endpoints only where browser access and CORS permit; explicit connect/disconnect |
| RTSP-only cameras | Not browser-native | Requires a user-installed local gateway exposing WebRTC or another browser-compatible endpoint |
| Browser camera on standalone `file://` bundle | Must be verified | Secure-context/API behaviour varies; preserve image-file input fallback |

Do not treat this proposal as an implemented PBR-WEB feature. The editor remains usable offline with normal file import regardless of camera availability.
