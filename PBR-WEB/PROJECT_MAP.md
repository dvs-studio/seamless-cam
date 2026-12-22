# PBR-WEB project map

- AGENTS.md — independent project rules.
- README.md — startup and capability summary.
- PROJECT_MAP.md — source ownership and navigation.
- ARCHITECTURE.md — runtime pipeline and module ownership.
- FEATURE_INDEX.md — implementation status and entry points.
- CODE_BOOKMARKS.md — symbol-oriented code navigation.
- PBR_ENGINE.md — map semantics and pixel processing.
- UI_UX_GUIDE.md — responsive web workbench design.
- FILE_FORMATS.md — image/project formats.
- TESTING.md — local browser and algorithm verification.
- SECURITY.md — offline and imported-file boundaries.
- CHANGELOG.md — product changes.
- OFFLINE_COMPATIBILITY.md — file:// constraints.
- SINGLE_FILE_BUILD.md — packaging rules.
- src/index.template.html — editable page structure; root index.html is generated standalone output.
- src/app.css — design tokens and responsive layout.
- src/app.js — controls, state, import/export and event wiring.
- src/pbr-core.js — pixel sampling and map generation.
- src/gl-preview.js — WebGL2 renderer, meshes and GPU textures.
- assets/icons/ — Nano Banana 2.1 generated transparent PNG icon masks embedded by the build.
- tools/build-single-file.mjs — injects CSS, JavaScript and PNG masks into PBR-WEB/index.html, the dist copy and PBR-HTML/index.html.
- index.html — generated self-contained one-file application; do not hand-edit.
- dist/Seamless-Studio-PBR.html — identical generated distribution copy; do not hand-edit.
- ../PBR-HTML/index.html — generated portable PBR-HTML mirror; do not hand-edit.
- COMPLETION_AUDIT_AND_REBUILD_PLAN.md — source-audited gaps and phased completion gates.
- ICON_GENERATION_SPEC.md — Nano Banana 2.1 icon generation and verification instructions.

## Texture import entry points
- `src/index.template.html`: `#sourceFile` and `[data-open-image]` buttons in the toolbar, PBR empty state and Edit empty state.
- `src/app.js`: `openImagePicker()` activates the native picker; `bindImageImportEvents()` binds picker changes and desktop drops to both preview viewports; `importSourceFile()` performs signature validation, decode, working-buffer conversion and PBR load.
- `src/app.css`: `.drag-over` feedback on `.model-frame` and `.edit-viewport-frame`.
- `index.html` and `dist/Seamless-Studio-PBR.html`: generated standalone runtime copies; regenerate after source changes.
