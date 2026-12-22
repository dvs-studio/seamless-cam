# Single-file HTML build — root index is the deliverable

Run from repository root:

    node PBR-WEB/tools/build-single-file.mjs

## Source and output ownership
- Editable HTML template: PBR-WEB/src/index.template.html
- Editable styles: PBR-WEB/src/app.css
- Editable pixel processing: PBR-WEB/src/pbr-core.js
- Editable WebGL preview: PBR-WEB/src/gl-preview.js
- Editable application state/events: PBR-WEB/src/app.js
- Generated icon PNGs: PBR-WEB/assets/icons/*.png
- Final directly-openable app: PBR-WEB/index.html
- Identical distributable copy: PBR-WEB/dist/Seamless-Studio-PBR.html
- Standalone product distribution: PBR-HTML/index.html (generated mirror, not a second source tree)

The build helper uses Node built-ins only. It reads the template, CSS, core, preview, app and referenced generated PNG icons. It injects full CSS into a style element, all JavaScript into classic inline script tags and all icon images as inline data-URI CSS alpha masks. It writes all three identical outputs: PBR-WEB/index.html, PBR-WEB/dist/Seamless-Studio-PBR.html and PBR-HTML/index.html.

## Mandatory checks
- Each marker occurs exactly once in the template and is replaced.
- Every data-icon-slot has a matching same-name PNG in assets/icons.
- Each icon is a valid square PNG with an alpha channel, sensible dimensions and acceptable file size.
- Reject SVG script/event-handler/foreignObject content if any legacy SVG is still used; production UI icons should be generated PNG masks.
- No unresolved SINGLE_FILE marker, data-icon-slot, external URL, CSS url() to a local file, script src, stylesheet link, ES module import or runtime fetch remains.
- No runtime dependency on PBR-WEB/src or PBR-WEB/assets.
- All three generated outputs are byte-identical.
- Build is deterministic for identical source files.
- A missing generated icon is a build error, not a reason to silently fall back to emoji or text.

## Validation

Open root index.html directly with file:// and network disabled. Copy it alone to a clean folder and reopen. Repeat with the dist file and PBR-HTML/index.html. The app must still import local images, generate maps, edit and preview materials, save/export projects and use all generated icons without sibling files.

A successful build command proves packaging only. It does not prove feature completeness, algorithm parity, browser rendering or GPU correctness.
