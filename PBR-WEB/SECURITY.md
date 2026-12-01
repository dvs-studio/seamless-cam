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
