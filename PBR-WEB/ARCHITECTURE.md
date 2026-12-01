# PBR-WEB architecture

## Source ownership
1. src/index.template.html — editable semantic document template.
2. src/app.css — theme tokens, responsive layout, controls, icon-mask presentation and reduced-motion rules.
3. src/app.js — workspace state, UI wiring, file actions, history, recovery and progress.
4. src/pbr-core.js — deterministic image algorithms, alpha-aware transforms, homography and map generation; no DOM access.
5. src/gl-preview.js — WebGL2 meshes, camera, shader, textures, MatCap/HDRI, POM and GPU lifecycle.
6. assets/icons/*.png — generated Nano Banana 2.1 production icon masks.
7. tools/build-single-file.mjs — embeds all local CSS/JS/icons and writes root index.html plus dist copy.

## Runtime document

Final root index.html and dist/Seamless-Studio-PBR.html are self-contained classic-script documents. They do not import source modules, fetch local files, load sibling assets or use remote dependencies. The template and source modules are for maintenance only.

## State separation
- Source/edit state: imported image, original dimensions, crop, transform, alpha, U/V preview repeat and edit history.
- Material state: generated five maps, channel settings, map dimensions, colour-space and normal convention.
- Preview state: selected mesh, camera, lighting, MatCap/HDRI, exposure, environment rotation and viewport.
- Workspace state: active workspace, panel layout, theme and selected tab.
- Persistence state: project manifest, recovery snapshot and export status.

Preview-only changes must not regenerate material maps. A map parameter change invalidates only dependent maps. Edit preview repeat must not mutate source pixels or PBR UV tiling.

## Processing and performance

Use deterministic pure functions and workers/chunked tasks for large images. Keep one canonical source representation and bounded working buffers. Preserve alpha with correct premultiplication/resampling semantics. Show progress and allow cancellation.

## WebGL lifecycle
- Detect WebGL2 and show useful 2D-only state if unavailable.
- Compile/link shaders once and surface detailed failures.
- Support Sphere, Cube and Plane geometry with valid UVs/normals/tangents.
- Replace only changed textures; delete old textures, buffers, VAOs and programs.
- Handle resize and webglcontextlost/webglcontextrestored.
- Pause animation when document.hidden; dispose on teardown.
- Keep MatCap separate from equirectangular HDRI; do not claim PMREM until prefiltered mips exist.

## Build and verification

Build from src/index.template.html, app.css, app.js, pbr-core.js, gl-preview.js and generated PNG icons. Write both final root index.html and dist copy. Verify output opens by file:// with network disabled and has no local or external runtime dependency.
