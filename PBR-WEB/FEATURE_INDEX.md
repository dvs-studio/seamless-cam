# PBR-WEB feature index — audited status

Status labels describe checked-in source, not roadmap language. The app is currently an incomplete starter.

| Feature | Current status | Required work / entry point |
|---|---|---|
| Local PNG/JPEG/WebP import | Starter implemented | app.js; strengthen memory/orientation handling |
| Five map generation | Heuristic starter only | pbr-core.js; port full Android semantics |
| Base Color controls | Incomplete | hue, saturation, lightness, levels, gamma |
| Normal controls | Incomplete | strength, detail, smoothing, contrast, invert green, +Y/-Y, Sobel/Scharr |
| Height controls | Incomplete | scale, midpoint, contrast, brightness, levels, detail, smoothing, invert |
| Roughness controls | Incomplete | base, contrast, fine/large variation, highlight, smoothing/invert |
| Metallic controls | Incomplete | amount, mask strength, threshold, contrast, variation |
| Selected 2D map preview | Starter implemented | real zoom/fit/1:1 and checkerboard alpha |
| Export active map | Starter implemented | all-five export and metadata |
| Edit workspace | Missing | index template + app.js |
| Independent U/V tile preview | Missing | Canvas2D viewport, separate state |
| Alpha-aware crop/transform | Missing | pbr-core.js and Edit UI |
| Perspective Pins homography | Missing | pbr-core.js + draggable UI |
| Sphere/Cube/Plane | Sphere only | gl-preview.js |
| Perspective/Orthographic camera | Perspective only | gl-preview.js |
| Orbit/pan/zoom | Horizontal rotation only | gl-preview.js |
| Normal map shader | Missing | gl-preview.js |
| Height/POM shader | Missing | gl-preview.js |
| MatCap view-space lookup | Partial/incorrect coordinates | gl-preview.js |
| HDRI controls and PMREM | Basic panorama lookup only | gl-preview.js |
| Five themes | CSS tokens exist | complete token application/contrast |
| Custom accent | Buggy cascade | app.js/app.css |
| Artwork toggle/opacity | Starter partial | app.css/app.js |
| Undo/redo | Missing | app.js command history |
| Safe autosave/recovery | Missing | app.js local fallback/export/import |
| .ssmat archive | Missing; shared root spec absent | root docs then app.js/file module |
| Export all maps | Missing | app.js |
| Progress/cancel/stale state | Missing | app.js + workers |
| Generated Nano Banana 2.1 icons | Missing; five SVG placeholders exist | ICON_GENERATION_SPEC.md |
| Inline root index.html | Missing; current file is marker template | build-single-file.mjs |
| Self-contained dist file | Build script exists; no browser proof | build + offline verification |
| Deterministic unit tests | Missing | tests/ |
| Android pixel comparison | Missing | fixture suite |
| file:// browser/GPU verification | Not recorded | TESTING.md |

Do not change a row to complete until the exact acceptance test has been run and recorded.
