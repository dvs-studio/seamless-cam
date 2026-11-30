# PBR-WEB architecture

## Layers
1. Document: index.html contains semantic page structure and stable accessible DOM identifiers.
2. Presentation: app.css owns theme tokens and responsive grid/panel layout.
3. Application state: app.js owns source image, active channel, UI parameters, event wiring and explicit file actions.
4. Processing: pbr-core.js owns deterministic pixel functions with no DOM dependency.
5. Preview: gl-preview.js owns WebGL context, mesh buffers, shaders and texture lifecycle.
6. Packaging: tools/build-single-file.mjs embeds all local CSS, JS and SVG icons.

## State separation
Material parameters and generated pixels are material data. Preview camera, viewport size, MatCap/HDRI mode, background, exposure and environment rotation are display settings. Changing preview lighting must not regenerate map pixels. A map parameter change invalidates only affected map outputs.

## File handling
Read local files through a file input. Keep bytes in memory until an explicit project save/export action. Bound decoded image dimensions and release ImageBitmap, canvas buffers and Object URLs when replaced.

## WebGL lifecycle
- Detect WebGL2 and offer a useful 2D-only fallback.
- Compile shaders once and report shader errors in the preview status area.
- Create mesh buffers once; replace map textures only when source maps change.
- Delete old textures/buffers when no longer referenced.
- Respond to canvas resize and context-lost/restored events.
- Stop continuous rendering when the page is hidden.
- MatCap and HDRI remain separate preview modes.