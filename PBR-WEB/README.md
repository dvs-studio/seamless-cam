# PBR-WEB — Seamless Studio offline PBR editor

PBR-WEB is an independent offline-first material editor. The checked-in app is an incomplete starter prototype; do not treat the existing five-tab page as the finished product.

## Local texture import

Use **Open image** in the toolbar or **Choose image** in either empty preview. Desktop users can drag an image into either preview viewport. Android uses the same buttons to open the native image/document picker. Inputs are signature-checked PNG, JPEG, WebP, GIF, BMP and AVIF; decoding support for newer formats depends on the browser. Images are processed locally and are not uploaded.

## Run after completion

Open PBR-WEB/index.html directly with file://, or open PBR-WEB/dist/Seamless-Studio-PBR.html. Rebuild both from editable sources using:

    node PBR-WEB/tools/build-single-file.mjs

The build must inject CSS, JavaScript and generated Nano Banana 2.1 icon PNGs into root index.html and the dist copy. No server, internet, package installation or CDN is needed at runtime.

## Required product

- Full Edit workspace with crop/transform, independent U/V repeat preview, alpha-preserving PNG handling and four-corner Perspective Pins.
- Full PBR workspace with Base Color, Normal, Height, Roughness and Metallic channels and Android-derived control semantics.
- Real WebGL2 Sphere/Cube/Plane preview with perspective/orthographic camera, normal mapping, visible POM relief, MatCap and separate HDRI environment controls.
- Five complete themes, accessible responsive controls, undo/redo, safe local recovery and versioned .ssmat import/export.
- Individual generated transparent PNG icons embedded into standalone HTML.

See COMPLETION_AUDIT_AND_REBUILD_PLAN.md for the source-audited gap list and phased completion plan, and AGENTS.md for mandatory implementation rules.

## Privacy and offline behaviour

No remote scripts, fonts, services, analytics, ads, telemetry or image uploads. All selected files remain local; all exports are explicit user actions. PBR-WEB has no GitHub Actions workflow.
