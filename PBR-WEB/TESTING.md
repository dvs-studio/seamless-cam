# PBR-WEB testing and acceptance

## Static and build tests
- Run `node PBR-WEB/tools/build-single-file.mjs` from a clean checkout, then `node PBR-WEB/tests/standalone-output.test.mjs`. The builder requires exactly 49 generated icon masks and writes all three distributions (`PBR-WEB/index.html`, `PBR-WEB/dist/Seamless-Studio-PBR.html`, `PBR-HTML/index.html`); the output test checks byte identity, offline/self-contained constraints, icon embedding and inline script syntax.
- Verify root `index.html` and `dist/Seamless-Studio-PBR.html` both exist and are byte-identical (`sha256: be2b290cd1ff2695341b01395772be9055c10cc7e76776345f4760c1ff0e3850`).
- Confirm CSS, JavaScript and every referenced generated PNG icon are embedded (`dataSlots=0`).
- Confirm no `SINGLE_FILE` markers, `data-icon-slot` placeholders, `script src`, stylesheet links, ES module imports, local asset references or external HTTP(S) URLs remain.
- Repeat build and compare output hashes for determinism; run `node --check` on `src/pbr-core.js`, `src/gl-preview.js`, `src/app.js`.

## Pixel algorithms & Edit Paint Layers
- Run `node PBR-WEB/tests/pbr-core.test.mjs` (**12/12 Node unit tests pass**, covering 1×1/non-square grids, zero-valued sliders, OpenGL/DirectX normals, periodic boundaries, premultiplied alpha crop/transform/seamBlend, Edge QA, Perspective Pins, `.ssmat` ZIP security, chunked cancellation, Edit layer CRUD/lock guards/compositing, Eraser alpha + border wrap, and Clone Stamp offset/sampling modes/wrap).
- Test each channel at 1×1, 2×N, N×2, non-square, large, transparent, fully opaque, black, white, grayscale ramp, gradient, noisy and wrapped-edge fixtures.
- Test zero-valued parameters; saturation=0 must produce grayscale rather than defaulting back to 1.
- Test normal +Y and -Y conventions, Sobel and Scharr, smoothing, levels and gamma.
- Test alpha-preserving crop/scale/rotate and premultiplied-alpha resampling without coloured fringes.
- Test homography with identity rectangle, rotated quad, perspective trapezoid, invalid concave/self-crossing quad and near-singular quad.
- Compare each output with Android fixtures; report per-channel MAE/max error and approved tolerance. Do not claim parity without recorded comparisons.

## POM and renderer
- Use a high-contrast height map on Plane at an oblique view; relief must be visibly obvious.
- Zero relief must match the no-POM baseline.
- Test Sphere, Cube and Plane UV orientation, normal response and camera.
- Test view-space MatCap rotation, HDRI orientation, exposure and intensity.
- Verify roughness-aware environment response only if PMREM/prefiltered mips are implemented.
- Force WebGL2 unavailable and context loss/restoration; 2D map editing must remain usable.
- Verify all GPU resources are deleted on replacement and disposal.

## Browser and file://
- Open root index.html and dist file directly through file:// with network disabled.
- Copy each standalone file alone to a clean folder and retest.
- Test Chromium and Firefox at desktop, tablet and narrow phone widths.
- Test local import, repeated replacement, large images, transparent PNG, map export, project save/load, undo/redo and recovery.
- Confirm no network request, telemetry, analytics or ad code.

## Reporting
Record commit, browser/version, operating system, GPU/driver, build result, test result and file:// result. Build success is not browser verification; a successful 2D fallback is not proof of WebGL2 correctness.

## Texture import acceptance tests
- Desktop Chromium/Firefox: click Open image and Choose image; verify picker opens and source loads into Edit and PBR workflows.
- Desktop: drag PNG/JPEG/WebP into each viewport; confirm highlight, no navigation, decode and map generation.
- Drop unsupported text/PDF and oversized images; confirm readable error and no navigation.
- Import the same file twice; the second selection must reload.
- Drop multiple images; confirm documented first-image-only behaviour.
- Android Chrome: tap Open image and Choose image; verify native picker/gallery/document provider opens, select a supported texture and confirm PBR map generation.
- Android: test picker cancel/back, device rotation and repeat selection. Touch devices use picker; drag-drop is not required.
- Verify PNG alpha remains visible against the Edit checkerboard.


## Preview renderer regression checks — 2026-12-02

- [ ] Sphere exterior remains visible with back-face culling enabled; inspect front/rear views and confirm the material covers the outside rather than appearing hollow.
- [ ] MatCap mode without a user image shows Studio 3-point fallback lighting and a clear status message.
- [ ] HDRI mode without a panorama shows Studio 3-point fallback lighting and a clear status message.
- [ ] Load a MatCap PNG/JPEG/WebP/AVIF; verify reflection appears and reselecting the same file works.
- [ ] Load a 2:1 equirectangular panorama; verify rotation, exposure and intensity update the preview.
- [ ] Unsupported, oversized and undecodable assets produce a visible status message.
- [ ] Repeat on desktop Chromium and Android Chrome; verify local/offline operation.

Source-level checks and standalone payload consistency are not substitutes for the browser/GPU checks above.

## Camera input proposal acceptance — pending implementation

- Direct camera: test on Chromium and Firefox under the supported secure origin; request permission only after a click; enumerate/select devices; capture a still to the existing Edit/PBR source; Stop and verify all tracks release.
- Test permission denied, no camera, device busy, unplug/replug, device switch, missing `navigator.mediaDevices`, hidden tab, repeated start/stop and browser restart.
- Test the final standalone `file://` files separately. Record whether each browser permits `getUserMedia()` for file origins; verify the ordinary offline file-import workflow still works if camera access is unavailable.
- IP camera: test one documented snapshot URL and one MJPEG endpoint on the local network with explicit user connection. Confirm CORS-readable frame capture, invalid URL handling, disconnect/reconnect, authentication errors and credential non-persistence.
- Test and explain mixed-content blocking (HTTPS editor to HTTP camera) and CORS rejection. A cross-origin image that displays but taints canvas must not be reported as a successful capture source.
- RTSP-only URL must produce a clear unsupported message and guidance that a user-provided WebRTC/browser-compatible gateway is required; do not report native RTSP support.
- Confirm no LAN scanning, background network calls, frame upload, telemetry, stored credentials or camera stream content in `.ssmat` files.
