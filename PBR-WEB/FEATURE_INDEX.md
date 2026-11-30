# PBR-WEB feature index

Status: Implemented means present in source; Partial means a limited path exists; Planned means not complete; Not parity-verified means it has not been compared with Android output fixtures.

| Feature | Status | Entry point |
|---|---|---|
| Local image import | Implemented | app.js: importSourceFile |
| Base Color | Implemented, heuristic | pbr-core.js: makeBaseColor |
| Normal | Implemented, heuristic | pbr-core.js: makeNormal |
| Height | Implemented, heuristic | pbr-core.js: makeHeight |
| Roughness | Implemented, heuristic | pbr-core.js: makeRoughness |
| Metallic | Implemented, heuristic | pbr-core.js: makeMetallic |
| Centred 2D preview | Implemented | app.js: renderMapPreview |
| PNG download | Implemented | app.js: downloadActiveMap |
| JSON session save | Partial | app.js: saveSession |
| WebGL2 sphere preview | Baseline | gl-preview.js: PreviewRenderer |
| Perspective FOV controls | Planned | gl-preview.js |
| MatCap | Preliminary local-image preview | gl-preview.js |
| Equirectangular HDRI | Preliminary local-image preview | gl-preview.js |
| Roughness-aware PMREM | Planned | gl-preview.js |
| .ssmat import/export | Planned | FILE_FORMATS.md |
| Undo/redo | Planned | ARCHITECTURE.md |
| Before/after view | Planned | UI_UX_GUIDE.md |
| Android pixel parity | Not parity-verified | TESTING.md |

Starter map generators are transparent heuristics, not numerical equivalents of Android AlbedoProcessor, NormalMapGenerator, HeightMapGenerator, RoughnessMapGenerator or MetallicMapGenerator.