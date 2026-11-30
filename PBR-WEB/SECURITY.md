# PBR-WEB security policy

- No remote scripts, stylesheets, fonts, shaders, analytics or telemetry.
- No network upload or background transmission of source images.
- File input is explicit and local. Never auto-submit files.
- Treat image metadata, SVG content and imported project archives as untrusted.
- SVG icons are trusted repository assets and are inlined by a controlled build script; do not inline untrusted imported SVG.
- Enforce decoded image dimensions and memory bounds before allocating full pixel buffers.
- Revoke Blob URLs and dispose GPU resources after replacement.
- Validate .ssmat archive entry paths, counts, uncompressed sizes and hashes before extraction.
- Do not use eval, Function, dynamic import or string-to-code execution.
- Keep project data local and export only through a user action.