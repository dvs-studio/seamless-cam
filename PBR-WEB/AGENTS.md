# PBR-WEB agent instructions

You are working only on the standalone offline web PBR editor inside PBR-WEB/. Read this file, PROJECT_MAP.md, ARCHITECTURE.md, FEATURE_INDEX.md and CODE_BOOKMARKS.md before editing.

## Product boundary
- PBR-WEB is not the Android application and not the root Vite/AI Studio shell.
- Do not edit app/, root Gradle files, root src/, root package.json, PBR-WINDOWS/ or Android CI to fix a Web issue.
- Do not import code from Android or PBR-WINDOWS. Implement independently against docs/CROSS_PLATFORM_PBR_SPEC.md.
- Do not add a web GitHub Actions workflow. User explicitly wants direct local development and direct one-file builds.
- Output target is dist/Seamless-Studio-PBR.html. Keep editable source alongside it.

## Offline constraints
- Final output must open directly from file://.
- No server, CDN, remote images, external JS/CSS, external fonts, analytics, telemetry, ads or remote code.
- Avoid ES module imports in the final HTML. The build script inlines JavaScript into a classic script.
- Do not use fetch() for local assets. File inputs, Blob URLs and inline data are the safe paths.
- Revoke Object URLs when replacing images or closing previews.
- Keep the app usable if WebGL2 is unavailable; provide a clear 2D-only fallback.

## Engineering rules
- Work in vanilla JavaScript unless a new dependency is justified in writing first.
- Keep PBR generation deterministic and separate from 3D preview lighting.
- A MatCap is not HDRI. The modes must remain separate.
- Label approximations honestly. Do not claim Android parity until numerical output fixtures pass.
- Validate image dimensions and bound working texture memory.
- Preserve source aspect ratio and alpha where possible.
- Save material settings explicitly; do not autosave files or transmit data.
- Never execute scripts or links embedded in imported image metadata/project archives.
- Keep keyboard operation, focus indication and accessible labels.

## Required work order
1. Read the five project entry-point documents.
2. Identify affected feature and symbol in CODE_BOOKMARKS.md.
3. Add/update regression tests or a reproducible manual test.
4. Update FEATURE_INDEX.md, CODE_BOOKMARKS.md and CHANGELOG.md.
5. Run node tools/build-single-file.mjs.
6. Open the exact generated HTML with a file:// URL and test offline.
7. Do not report browser testing as completed unless the generated file was actually opened.

## Source layout
- index.html: editable page structure with safe build placeholders.
- src/app.css: design tokens and responsive layout.
- src/app.js: controls, file import/export, map display and event wiring.
- src/pbr-core.js: pure pixel/map generation algorithms.
- src/gl-preview.js: WebGL2 preview renderer and shaders.
- assets/icons/: local SVG icons embedded by the build.
- tools/build-single-file.mjs: Node built-in inliner.