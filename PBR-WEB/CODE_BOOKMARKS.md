# PBR-WEB code bookmarks — verified symbols

- `src/index.template.html` — Two-workspace semantic UI shell (`Edit Tile` with `#editViewportFrame`, `#pinOverlay`, independent H/V repeat switches, backdrop selector; `PBR Studio` with 3D viewport, Geometry/Projection/Mode/POM/HDRI controls, N-panel tabs, 2D map preview, progress/recovery banners, appearance/preset modal) + 33 `<span data-icon-slot="...">` targets.
- `src/app.css` — Five theme palettes (`graphite`, `midnight`, `emerald`, `bronze`, `porcelain`), workspace presets (`balanced`, `wide-preview`, `inspector-focus`), contrast-aware `--accent`/`--accent-fg`, working `.n-panel.collapsed` transitions, Edit checkerboard `--checker-scale`, `.pin-handle` geometry, `currentColor` `.icon-mask` styling, responsive tablet/phone layouts.
- `src/pbr-core.js` (`PBRCore`) — `finiteNumber`, `luminance01`, `samplePeriodicFbm`, `periodicBoxBlur`, `sampleRgbaPremulBilinear`, `sampleRgbaPremulBicubic`, `makeBaseColor`, `makeHeight`, `makeNormal`, `makeRoughness`, `makeMetallic`, `generateAll`, `applyEditTransformAndCrop`, `blendSeams`, `validateQuad`, `solveHomography`, `rectifyPerspectivePins`, `evaluateEdgeQa`, `crc32`, `sha256Hex`, `validateArchivePath`, `buildStoredZip`, `readZipEntries`, `scheduleChunkedMaps`.
- `src/gl-preview.js` (`PreviewRenderer`, `createPreviewRenderer`) — `buildSphere`, `buildCube`, `buildPlane`, `mat4Perspective`, `mat4Ortho`, `mat4LookAt`, fragment `parallaxOcclusionMap()`, view-space `vViewNormal` MatCap lookup, equirectangular `equirectUv()`, `setMaps`, `setGeometry`, `setProjection`, `setRelief`, `setTiling`, `setEnvironmentSettings`, `resetCamera`, `webglcontextlost`/`webglcontextrestored`, `dispose`.
- `src/app.js` — `importSourceFile`, `detectImageFileSignature`, `imageToBuffer`, `reprocessWorkingTile`, `renderEditViewport`, `updatePinOverlayDom`, `applyPerspectivePinsAction`, `renderMapPreview`, `rebuildDirtyMaps`, `downloadActiveMap`, `exportAllMaps`, `saveSsmatArchive`, `loadProjectFile`, `commitHistory`, `undo`, `redo`, `computeContrastForeground`, `applyAppearance`, `switchWorkspace`, `initialiseUi`.
- `assets/icons/*.png` — 40 monochrome `128x128` RGBA transparent PNG icon masks generated via Nano Banana 2.1 and converted cleanly via ImageMagick.
- `tools/build-single-file.mjs` — Reads `src/index.template.html`, `src/app.css`, 33 referenced `assets/icons/*.png` masks (strict PNG signature, square 64..512px, alpha channel, <=256 KiB checks), and JS modules; validates zero unresolved markers, icon slots, or external/sibling URLs; writes byte-identical `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html`.
- `tests/pbr-core.test.mjs` — 9 deterministic unit test groups covering 1x1/non-square grids, zero-valued sliders, OpenGL/DirectX normals, periodic boundaries, premultiplied alpha zero-fringe transforms, Edge QA, Perspective Pins validation/homography, `.ssmat` ZIP round-trip/security rejection, and chunked cancellation.

## Texture import / drag-drop
- `src/app.js` — `importSourceFile`, `openImagePicker`, `hasDraggedFiles`, `bindImageImportEvents`, `detectImageFileSignature`, `imageToBuffer`.
- `src/index.template.html` — `#sourceFile` accepts supported image MIME types; `[data-open-image]` buttons are shared by toolbar and both empty-state panels.
- `src/app.css` — `.drag-over` visual state for the PBR and Edit viewport drop targets.


## 2026-12-02 preview renderer fixes

- Sphere geometry winding: `src/gl-preview.js` → `buildSphere()` triangle index order.
- Missing reflection fallback: `PreviewRenderer.setPreviewMode()`, `uHasMatcap` uniform and fragment shader MatCap branch.
- Local MatCap/HDRI loading: `src/index.template.html` preview toolbar and `src/app.js` `openPreviewAssetPicker()` / `loadPreviewAsset()`.
- Standalone packaging: root `index.html` and `dist/Seamless-Studio-PBR.html` contain the updated source payload.