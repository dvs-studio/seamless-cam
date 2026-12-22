# PBR-WEB Agent Instructions — authoritative product contract

PBR-WEB is an independent offline-first PBR texture editor. It is not a mock-up, static landing page, thin shell around Android, or the root React/Vite setup console. The checked-in starter is incomplete. Read this file and COMPLETION_AUDIT_AND_REBUILD_PLAN.md before editing source.

## Required reading
Read PBR-WEB/AGENTS.md, COMPLETION_AUDIT_AND_REBUILD_PLAN.md, ICON_GENERATION_SPEC.md, ARCHITECTURE.md, FEATURE_INDEX.md, CODE_BOOKMARKS.md, PBR_ENGINE.md, UI_UX_GUIDE.md, FILE_FORMATS.md, OFFLINE_COMPATIBILITY.md, SINGLE_FILE_BUILD.md, TESTING.md and SECURITY.md. Then read root AGENTS.md, docs/PROJECT_BOUNDARIES.md, docs/CROSS_PLATFORM_PBR_SPEC.md, docs/PBR_FEATURE_EXTRACTION.md and docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md.

Older notes refer to docs/SHARED_MATERIAL_FORMAT.md, but that file is absent from the current repository tree. Do not pretend it exists or silently invent a different archive. Create and document the missing shared contract in root docs before implementing .ssmat.

## Absolute project boundaries
- Work only in PBR-WEB, its generated PBR-HTML distribution output, and root cross-platform documentation explicitly required to define the shared interchange contract. PBR-HTML is generated from PBR-WEB and must never become a second editable source tree.
- Do not edit Android app source, Gradle files, PBR-WINDOWS source, root Vite/React source, root package files or unrelated applications.
- PBR-WEB has no GitHub Actions build workflow. Do not add one.
- Do not make PBR-WEB depend on Android, Windows, a server, CDN, local web server, Node at runtime or another project.
- Keep editable source under PBR-WEB. The final user-facing application must be complete and self-contained in PBR-WEB/index.html, PBR-WEB/dist/Seamless-Studio-PBR.html and PBR-HTML/index.html. All three must be byte-identical, with CSS, JavaScript and required icons embedded.

## Critical single-file delivery rule
The previous Web output was incomplete. Do not repeat that delivery pattern.
- Root index.html is the final directly-openable application, not a placeholder containing SINGLE_FILE_STYLES or SINGLE_FILE_SCRIPT markers.
- Keep the editable document template at src/index.template.html.
- Keep maintainable CSS and JavaScript source in src/app.css, src/app.js, src/pbr-core.js and src/gl-preview.js.
- Run tools/build-single-file.mjs after implementation. It must inject full CSS into a style element and all JavaScript into classic inline script tags in root index.html, then write identical copies to dist/Seamless-Studio-PBR.html and ../PBR-HTML/index.html.
- Inline every referenced generated icon as a data URI/mask. Do not leave sibling file references, external URLs, module imports, dynamic imports, fetch calls or runtime dependency on assets/.
- The build must fail if a referenced icon is absent, has no alpha channel, is not a valid square PNG or a placeholder remains.
- Never report the web app complete if only src files, a mock-up, a template or the dist folder exists while root index.html is still incomplete.

## Icon production is image generation, not hand-drawn placeholder UI
Use Google Nano Banana 2.1 to generate production icon artwork specified in ICON_GENERATION_SPEC.md. Generate assets individually using a common style reference.
- Do not use emoji, Unicode symbols, text glyphs, arbitrary icon fonts, hand-drawn SVG replacements, screenshots or sprite sheets with visible cell borders.
- Each icon must be an individual transparent-background PNG with a single centred glyph, consistent visual weight, no background tile, no text and no shadow.
- Verify actual alpha and silhouette. If the model returns a solid background, regenerate or perform verified local background removal; do not ship the background.
- Downsample, tightly crop with consistent safe padding, alpha-clean and optimize production icons.
- The build helper uses PNG alpha as a CSS mask so the icon inherits currentColor and theme changes without duplicate light/dark variants.

## Product workspace — all controls must work
Build a real two-workspace editor:
1. Edit workspace: local image import, pan/zoom, crop, rotate, scale, perspective correction, independent horizontal/vertical repeat preview, checkerboard/solid backdrop and Perspective Pins.
2. PBR workspace: dominant interactive 3D material preview, five channel tabs, centred 2D map preview within the selected tab, and selected channel's full parameter controls.
3. Shared top action bar: open/import, save project, export, undo, redo, appearance and workspace navigation.
4. Preview toolbar: mesh selector (Sphere/Cube/Plane), Perspective/Orthographic camera, FOV, orbit/pan/zoom/reset, Studio/MatCap/HDRI mode, lighting and environment controls.
5. Responsive control panel: right-side N-panel on wide layouts; expandable bottom drawer on compact phone layouts. Tabs scroll horizontally without hiding a channel. Keep the selected channel's own 2D preview centred above its controls.

## Required five PBR channels and semantics
Port meaning and defaults from Android PbrScreen.kt, StudioViewModel.kt and processing classes. Do not replace them with a few generic sliders.
- Base Color: hue, saturation, lightness, levels and gamma.
- Normal: strength, detail, smoothing, contrast, invert green, OpenGL +Y / DirectX -Y convention, Sobel / Scharr operator.
- Height: scale, midpoint, contrast, brightness, levels, detail, smoothing and invert.
- Roughness: base roughness, contrast, fine/large variation, highlight adjustment and smoothing/invert.
- Metallic: amount, mask strength, threshold, contrast and variation.
Every control must update deterministic map output, value display, preview and export. Zero is valid; do not use JavaScript || fallback where it replaces zero. Invalidate only affected maps where practical. Keep pixel processing independent of DOM and preview state.

## Edit workspace requirements
- Horizontal U/X and vertical V/Y repeat are independent booleans. Support all four combinations: single tile, horizontal strip, vertical strip and 2D grid.
- These switches affect only Edit preview. They must not change PBR material UV repeat, source pixels, crop, map generation or export.
- Draw repeated tiles as a viewport grid; never create a giant bitmap just to show repeats.
- Transparent PNG alpha must survive import, crop, pan, scale, rotation, perspective correction, preview and export. Checkerboard must be behind transparency, not baked into the image.
- Add four-corner Perspective Pins: draggable TL/TR/BR/BL, guides and quadrilateral, aspect lock, output size, reset/fit/apply/cancel/undo.
- Solve a stable 3×3 homography and inverse-map destination pixels with alpha-aware reconstruction. Reject self-crossing, degenerate and near-singular pin layouts. It corrects one planar surface only and does not guarantee seamless edges.

## 3D preview and PBR shader requirements
- WebGL2 is preferred. A functional 2D map editor must remain available when WebGL2 is missing or context is lost.
- Meshes: Sphere, Cube and Plane with correct normals, UVs and tangents where needed.
- Camera: Perspective default; Orthographic optional; adjustable FOV only affects perspective mode. Orbit in both axes, pan, zoom, reset and fit.
- Use all five generated maps in the shader. Current starter shader only samples Base Color, Roughness and Metallic; this is incomplete.
- Implement tangent-space normal mapping and height-based parallax occlusion mapping. Relief must be obvious on a high-contrast height fixture and oblique Plane view. POM changes texture lookup, not mesh silhouette.
- POM should use view-angle adaptive sample quality, interpolated intersection, grazing-angle offset protection and one consistent displaced UV for all channels. Zero relief must match baseline exactly. Separate preview quality from map/export resolution.
- MatCap is a view-space normal lookup, stylised and separate from HDRI.
- HDRI is a local equirectangular image. Add exposure, rotation and intensity. Do not call it physically based roughness-aware IBL until prefiltered environment mips/PMREM are implemented and tested.
- Separate material data from display state. Camera, MatCap, HDRI or lighting changes must not regenerate maps.
- Handle context-lost/restored, resize, hidden-tab pause, texture replacement and full GPU disposal. Catch shader/WebGL failures and show a useful state.

## Material, recovery and export
- Implement versioned .ssmat ZIP only after the shared root contract exists. Include manifest, five maps, dimensions, colour spaces, normal convention, generation parameters, preview state and optional MatCap/HDRI resources.
- Validate archive paths, duplicate names, entry count, compressed/uncompressed sizes, compression ratios, decoded image dimensions and checksums. Reject traversal, absolute paths, symlinks and unsupported required major versions.
- Provide command-based undo/redo with grouped slider gestures and bounded memory. Preview-only camera/lighting changes must not pollute map history.
- Add safe autosave/recovery. Browser storage on file:// is optional and cannot be the sole recovery path. Provide explicit local project/session download and restore.

## Themes and accessibility
Implement Graphite Studio, Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light with complete background/surface/elevated/border/accent/text/muted/warning/success tokens. Artwork skin has on/off and opacity. Accent can be customized and text contrast must be derived from actual luminance. Fix the current accent bug by applying custom accent to the same cascade scope that owns theme tokens.
Use semantic controls, keyboard operation, visible focus, reduced motion, adequate touch sizes and no dead controls.

## Performance and privacy
- No external scripts, CSS, fonts, CDNs, remote APIs, telemetry, analytics, ads or background uploads.
- Bound image decode and working-buffer memory; use workers or chunked processing for large maps so the UI does not freeze.
- Revoke object URLs and release ImageBitmap/canvas/GPU resources when replaced.
- Avoid duplicate full-resolution copies and document deliberate working-resolution caps.
- No eval, Function, dynamic code generation or untrusted HTML injection.

## Required completion gates
1. Complete feature audit table in COMPLETION_AUDIT_AND_REBUILD_PLAN.md; no required item may remain Planned while calling app finished.
2. Generate, verify and integrate required Nano Banana 2.1 icon PNGs.
3. Implement all Edit, PBR, material, recovery, theme, accessibility and performance requirements.
4. Add deterministic pixel tests and Android comparison fixtures with tolerances.
5. Build complete self-contained root index.html and dist copy.
6. Open both via file:// with network disabled; verify they work when copied alone to a clean folder.
7. Test Chromium and Firefox at desktop, tablet and narrow phone sizes; test WebGL2 unavailable and context restoration.
8. Report source implementation, tests, packaging and browser/GPU validation separately. Never claim unperformed validation.

## Mandatory texture import interaction contract
- Keep one shared local image-import pipeline for every entry point. The toolbar Open image button and both empty-state Choose image buttons must call the native file input from a direct user click.
- Desktop drag-and-drop must be accepted in both the PBR model viewport and Edit Tile viewport. Prevent the browser's default file-navigation behaviour and show a visible drag-over state.
- Android and other touch browsers must use the native file/image picker; do not require drag-and-drop on touch devices.
- Reset the file input value after each selection so the same file can be imported again. Catch signature, size and decode errors and show them in the app status area.
- Keep all image handling local. Do not add upload services, remote image APIs or permissions.
