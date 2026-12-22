# PBR-HTML — Standalone Seamless Studio PBR Editor

This folder is the portable, single-file HTML distribution of **PBR-WEB**. It is not a second implementation: the editable source of truth remains in `PBR-WEB/src/`.

## Open

Open `index.html` directly in a modern browser. No server, package installation, CDN, external fonts, remote scripts or network connection is required. Choose local texture files through the editor's image picker; files stay on the device.

## Rebuild

From the repository root, run:

```sh
node PBR-WEB/tools/build-single-file.mjs
```

The build writes the same complete HTML payload to:

- `PBR-WEB/index.html`
- `PBR-WEB/dist/Seamless-Studio-PBR.html`
- `PBR-HTML/index.html`

All three outputs are generated from `PBR-WEB/src/index.template.html`, `src/app.css`, `src/pbr-core.js`, `src/gl-preview.js`, `src/app.js` and the verified PNG icon set. Do not edit this generated file directly.

## Verification boundaries

The latest Windows CI run (13 December 2026, run #49) passed the bundled preview syntax checks, 32 Windows tests, seven Windows PBR algorithm smoke checks and all 14 PBR-WEB core regression tests. This validates source/test and build packaging integration, not a physical browser/GPU acceptance test. Chromium/Firefox `file://` verification, mobile picker tests and interactive WebGL2 checks remain outstanding.
