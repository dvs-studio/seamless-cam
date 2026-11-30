# Seamless Studio material file (.ssmat) — interchange contract

Status: target specification. Android's present material ZIP is not yet this archive and needs a converter/migration implementation.

## Container layout

A .ssmat file is a ZIP archive:
- manifest.json
- textures/basecolor.png
- textures/normal.png
- textures/height.png
- textures/roughness.png
- textures/metallic.png
- textures/ao.png (optional future channel)
- preview/material-preview.png (optional)
- environments/matcap.png or environments/studio-hdri.png (optional)

Only referenced files belong in the archive. Use relative forward-slash paths. Reject absolute paths, parent traversal, drive letters, UNC paths, symlinks and entries outside the package root. Never execute archive content.

## Manifest fields

Top-level: format "seamless-studio-material", formatVersion (major/minor), application, material, source, seamless, maps, preview, environment and portability.

Material: display name, creation/update timestamp, notes.
Source: original dimensions, known profile, informational source filename, SHA-256 and transform/crop metadata. Absolute local path is never required to reopen.
Seamless: algorithm version, blend level, seed and parameters.
Preview: geometry, projection, FOV, UV tiling, background and preview mode.
Maps: semantic channel, relative path, width/height, bit depth, pixel format, colour space, normal convention, wrap mode, source revision, generation settings and SHA-256.
Environment: studio/matcap/hdri mode, optional local asset path, rotation, intensity, exposure, decoded size and prefilter status.
Portability: relative paths only; preserve unknown optional data on round-trip where possible.

## Colour spaces

baseColor is sRGB. normal, height, roughness, metallic and AO are linear. Normal must state tangent-space convention (+Y/OpenGL or -Y/DirectX). Height stores scale and midpoint convention. Roughness and metallic clamp to [0,1]. AO is optional and not yet an Android generated output.

## Compatibility

- Unknown optional fields should be preserved or ignored safely.
- Unknown required major versions report unsupported format.
- A missing asset or checksum mismatch is surfaced; never silently substitute another map.
- Preview-only thumbnails cannot replace full-resolution source maps.
- Dimension mismatch is reported and never silently stretched.
- Normal convention mismatch offers an explicit green-channel conversion.
- Minor format versions may add optional fields with safe defaults.

## Archive security

Set limits for entry count, expanded bytes, per-image bytes, compression ratio, dimension and path length. Reject traversal and symlink entries. Decode in bounded memory. Validate all hashes. Do not load network URLs from manifest.
