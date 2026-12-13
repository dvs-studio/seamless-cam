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



## Optional local camera capture and user-entered IP camera support — proposed 2026-12-13

This is a documentation proposal only; it is **not implemented**. Preserve PBR-WEB's offline-first, self-contained operation. Camera access must begin only after an explicit user action.

### 1. Direct browser camera API

Add a **Camera** source option using the browser's native `navigator.mediaDevices.getUserMedia()` API:
- Start only after the user presses Connect/Start and grants the browser permission; never request camera permission automatically on page load.
- Enumerate/select an available camera, preview its `MediaStream` in a local `<video>`, and capture a still frame to a canvas for the existing local Edit/PBR pipeline.
- Provide Start, Stop, Capture, camera/device selection, status and clear permission/error states.
- Stop every `MediaStreamTrack` when the user stops capture, closes the camera panel, changes source or leaves the active capture session. Handle permission denial, no devices, device busy/disconnected, device change and unsupported browser APIs.
- Do not upload, transmit, log or persist the stream. Camera capture is a local input source only.

`getUserMedia()` is restricted to secure contexts and user permission. Test actual Chromium/Firefox behaviour for the standalone `file://` bundle; do not assume camera APIs work identically in every file-origin/browser combination. Keep ordinary image editing usable when camera permission or API support is unavailable, and provide a clear localhost/HTTPS guidance message where required.

### 2. User-entered IP camera address

Add an optional **IP Camera** source panel with an address field and explicit Connect/Disconnect controls. The first implementation should target documented browser-accessible endpoints only:
- Still-image/snapshot URL (one-shot capture or user-triggered refresh).
- MJPEG-over-HTTP(S) stream where the camera and browser support it; allow local frame capture only when the response is CORS-authorised.
- Prefer HTTPS endpoints. A user-entered LAN address is not a licence to scan the network; never probe neighbouring hosts, ports or paths automatically.

Browser limitations must be surfaced:
- Cross-origin requests are governed by CORS. An image may display in an `<img>` but still taint a canvas, preventing pixel readback/capture unless the camera supplies suitable CORS headers.
- An HTTPS-hosted editor cannot freely fetch or display an insecure HTTP camera endpoint because of mixed-content rules. A browser-only implementation cannot bypass this.
- RTSP is not directly playable through ordinary browser `<video>`/Fetch APIs. For RTSP-only cameras, document that a user-installed local gateway exposing WebRTC or another browser-supported endpoint is required; do not pretend that pasting an RTSP URL is enough.
- Authentication must be requested separately and handled in memory for the active session only. Never place passwords in the URL, browser history, local storage, IndexedDB, project files or logs.

If a selected camera cannot provide a CORS-readable snapshot/stream, show a specific compatibility explanation and retain a manual snapshot-file import option. Do not silently add a hosted proxy, external relay or server dependency.

### 3. UI / state separation

Treat the camera stream, endpoint, permissions and device selection as temporary capture-source state. Capturing a still creates a local image input; only that captured image enters Edit/PBR. Preview camera position/lighting and source camera hardware must remain separate states. Store no live stream or credentials in `.ssmat` material files.

### 4. Privacy and acceptance

Show the selected device or IP host before connecting; require explicit user action; provide an always-visible disconnect/stop action. Request video only (no microphone/audio permission). Make it clear that the stream remains local and is not uploaded. Add tests for permission denial, camera absence, stream stop/release, endpoint parsing, invalid URL schemes, CORS denial, mixed content, unsupported RTSP and offline use. Browser/device validation is mandatory before marking the feature implemented.

