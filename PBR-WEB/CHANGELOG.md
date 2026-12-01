undefined
## Displacement and Edit preview requirements documented
- Added shared specification for visible POM relief, independent Edit U/V repeat, transparent PNG tiles and four-corner Perspective Pins.
- Updated Web agent boundaries, feature index, bookmarks and renderer notes. No Web source implementation is claimed.

## 2026-12-01 — Incomplete Web starter audited; single-file delivery and icon pipeline specified

- Audited index.html, app.css, app.js, pbr-core.js, gl-preview.js and build-single-file.mjs.
- Recorded that the Web app is a starter prototype, not the full requested editor. Edit workspace, independent U/V repeat, Perspective Pins, full Android channel semantics, normal/height shader, POM, Cube/Plane, orthographic camera, undo/redo, .ssmat, recovery and meaningful browser tests are missing.
- Documented confirmed zero-saturation truthiness bug, custom accent cascade bug, fake Fit/1:1 actions, missing collapse styling, synchronous map generation and incomplete WebGL lifecycle.
- Replaced the Web agent instructions and AI Studio prompt with a source-audited rebuild contract.
- Added Nano Banana 2.1 icon generation instructions and detailed per-icon visual catalogue.
- Changed the single-file build pipeline: tools/build-single-file.mjs now reads src/index.template.html and writes both root index.html and dist/Seamless-Studio-PBR.html with CSS, JavaScript and referenced transparent PNG icon masks embedded. Added CSS mask styling. The application feature set remains incomplete, no Nano Banana icon PNGs have been generated in this change, and the updated builder has not yet been executed or browser-verified.
