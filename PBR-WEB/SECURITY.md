# PBR-WEB security policy

- No remote scripts, stylesheets, fonts, shaders, CDNs, analytics, ads, telemetry or remote APIs.
- No network upload or background transmission of source images or material projects.
- File input is explicit and local. Never auto-submit or transmit selected files.
- Treat image metadata, generated icon files and imported project archives as untrusted data.
- Only generated, verified repository PNG icons may be embedded. Validate PNG signature, dimensions, alpha and size; never inline untrusted imported SVG.
- Enforce decoded image dimensions and memory bounds before allocating full pixel buffers.
- Revoke Blob URLs and release ImageBitmap, canvas and GPU resources after replacement.
- Validate .ssmat entry paths, duplicate names, entry counts, expanded sizes, compression ratio, image dimensions and checksums before use.
- Reject path traversal, absolute paths, symlinks and unsupported required archive versions.
- Do not use eval, Function, dynamic import or string-to-code execution.
- The final root index.html must not reference local sibling files or external resources.
- Keep project data local and export only through explicit user actions.


## Explicit local camera exception (proposed, opt-in only)

The normal PBR-WEB workflow remains offline and local. The only proposed networking exception is a user-entered local IP camera endpoint after an explicit Connect action. The app must not scan the LAN, contact third-party services, upload frames, relay streams, or auto-connect.

- Request browser camera permission only from a user gesture and request video only; never request microphone access.
- Stop and release all MediaStream tracks on Stop, panel close or source change.
- Validate the IP camera URL scheme and endpoint shape. Do not accept credentials embedded in URL user-info or query strings.
- Keep any user-entered camera credentials in memory for the current capture session only; never put them in LocalStorage, IndexedDB, logs or material archives.
- Respect browser CORS and mixed-content enforcement. Do not use `no-cors`, opaque responses, canvas tainting workarounds, insecure TLS bypasses or an undisclosed proxy to evade browser controls.
- Explain that HTTPS pages may be blocked from insecure HTTP cameras, and that RTSP needs a separate user-provided browser-compatible gateway.
- If security policy or browser support prevents camera use, fall back to explicit local image/snapshot file import.

This camera exception is a proposal, not current runtime behaviour, and must remain disabled until a reviewed implementation and acceptance tests exist.
