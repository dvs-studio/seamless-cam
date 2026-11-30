# Single-file HTML build

Run from repository root:

    node PBR-WEB/tools/build-single-file.mjs

The script uses Node built-ins only. It reads PBR-WEB/index.html, src/app.css, src/pbr-core.js, src/gl-preview.js, src/app.js and SVG files from assets/icons. It replaces known markers with local content and writes dist/Seamless-Studio-PBR.html.

Build requirements:
- Embed CSS in a style element.
- Embed code in classic script tags; no ES modules or import statements.
- Inline only trusted icons from assets/icons.
- Reject unresolved markers and script/event-handler content in SVG files.
- Never include absolute local paths, secrets, debug tokens or external CDN references.
- Create dist/ if absent.
- Leave editable source untouched.
- Build should be deterministic for the same source files.

After building, inspect output for placeholders, external URLs and required local assets. Test the exact output via file://. The dist output is generated and should not be hand-edited.