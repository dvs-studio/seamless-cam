## Implementation update — 2026-12-09

PBR-WEB now offers **Mirror Opposite Edges** alongside the existing multiscale/frequency blend. The mirrored mode samples flipped opposite-edge pixels into a new buffer, uses premultiplied-alpha compositing, blends the corners, feathers by a cosine-shaped opacity ramp, and equalizes opposite border pixels for exact repeat matching. Its controls are source inset (default 30 px), fade distance (30 px), mirrored opacity and softness.

The Edit workspace now has a pre-PBR Base Color Preparation panel with input/output black and white points, gamma/midtones, hue, saturation and lightness. These settings affect the Base Color map only; the working/original source remains available to drive Normal, Height, Roughness and Metallic.

The single-file `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html` bundles have been regenerated identically with inline CSS, scripts and 49 inlined PNG icons. JavaScript parsing passed for the core, app and preview scripts. A direct runtime smoke check passed for immutable input, zero-opacity no-op, untouched centre pixels and exact opposite RGBA edges. The extended Node tests are checked in, but the complete Node suite has not been run in this environment.


# PBR-WEB — Seamless Studio offline PBR editor

PBR-WEB is an independent offline-first material editor. Its two-workspace editor, pixel pipeline, Edit paint layers (Eraser, Clone Stamp, Layer Lock), `.ssmat` round-trip, and single-file build are implemented in `PBR-WEB/src/` and verified by Node tests (`14/14` passed in Windows CI run #49 on 2026-12-13); offline `file://` desktop and mobile browser GPU checks remain pending.

## Local texture import

Use **Open image** in the toolbar or **Choose image** in either empty preview. Desktop users can drag an image into either preview viewport. Android uses the same buttons to open the native image/document picker. Inputs are signature-checked PNG, JPEG, WebP, GIF, BMP and AVIF; decoding support for newer formats depends on the browser. Images are processed locally and are not uploaded.

## Run after completion

Open PBR-WEB/index.html directly with file://, open PBR-WEB/dist/Seamless-Studio-PBR.html, or use the clean distribution copy at PBR-HTML/index.html. Rebuild both from editable sources using:

    node PBR-WEB/tools/build-single-file.mjs

The build injects CSS, JavaScript and generated Nano Banana 2.1 icon PNGs into PBR-WEB/index.html, PBR-WEB/dist/Seamless-Studio-PBR.html and PBR-HTML/index.html. No server, internet, package installation or CDN is needed at runtime.

## Required product

- Full Edit workspace with crop/transform, Edit paint layer stack (create/rename/duplicate/delete/reorder/visibility/lock), alpha Eraser, wrap-aware Clone Stamp, independent U/V repeat preview, alpha-preserving PNG handling and four-corner Perspective Pins.
- Full PBR workspace with Base Color, Normal, Height, Roughness and Metallic channels and Android-derived control semantics.
- Real WebGL2 Sphere/Cube/Plane preview with perspective/orthographic camera, normal mapping, visible POM relief, MatCap and separate HDRI environment controls.
- Five complete themes, accessible responsive controls, undo/redo, IndexedDB WIP recovery, editable project JSON save/load, and versioned .ssmat import/export.
- Individual generated transparent PNG icons embedded into standalone HTML (`49` embedded masks verified).

See COMPLETION_AUDIT_AND_REBUILD_PLAN.md for the source-audited gap list and phased completion plan, and AGENTS.md for mandatory implementation rules.

## Privacy and offline behaviour

No remote scripts, fonts, services, analytics, ads, telemetry or image uploads. All selected files remain local; all exports are explicit user actions. PBR-WEB has no GitHub Actions workflow.

## Standalone packaging verification (2026-12-02)

`node PBR-WEB/tools/build-single-file.mjs` has been re-run cleanly twice from source, producing byte-identical `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html` (`sha256: be2b290cd1ff2695341b01395772be9055c10cc7e76776345f4760c1ff0e3850`) with `iconMasks=49`, `dataSlots=0`, and `httpUrls=0`, resolving the earlier `0` embedded-icon caveat. Desktop browser and Android picker/WebGL2 acceptance tests remain pending; Node build/unit verification (`12/12` pass) is not a substitute for browser GPU runs.

## Image picker repair (2026-12-02)
The native image input is kept off-screen rather than marked `hidden`, improving programmatic picker activation on mobile browsers. Open image / Choose image use `showPicker()` where supported and fall back to `click()`. The file input resets after each selection, and decoding has a `createImageBitmap()` fallback. Desktop and Android device acceptance tests are still required; source-level verification is not a substitute for testing on those devices.


## Preview renderer fix (2026-12-02)

The latest PBR-WEB build corrects the sphere's outward triangle winding, restores Studio 3-point lighting when MatCap or HDRI assets are absent, and adds explicit local Load MatCap / Load HDRI controls. MatCap and HDRI images load locally from PNG, JPEG, WebP or AVIF files; HDRI input should be a 2:1 equirectangular panorama. Radiance `.hdr` decoding and prefiltered environment lighting are not claimed. Download the latest repository ZIP for the updated standalone app. Browser/GPU acceptance testing remains pending.