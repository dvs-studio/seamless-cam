# PBR-WINDOWS file formats

## Source image import
Baseline formats: PNG, JPEG and WebP. Verify file signatures and decode bounds. Preserve original bytes only as needed for the project. Display decoded pixel dimensions and colour-profile handling.

## Current export
Do not claim .ssmat import/export until implemented. Map PNG export must include correct channel naming and explicit normal convention metadata where sidecar metadata is supported.

## Shared .ssmat target
Use the root docs/SHARED_MATERIAL_FORMAT.md contract. .ssmat is a ZIP archive with versioned JSON manifest and relative texture paths. Enforce entry-count, uncompressed-size, image-pixel, compression-ratio and path traversal limits. Reject symlinks and absolute paths. Never execute archive content.

## Colour semantics
Base Color is sRGB; Normal/Height/Roughness/Metallic are linear data. Normal records +Y OpenGL or -Y DirectX convention. Height stores scale and midpoint; roughness and metallic clamp [0,1].
## Cross-platform format update — 2026-12-09

The canonical package remains `seamless-studio-material` version 1.0 with `manifest.json`, semantic map keys `baseColor`, `normal`, `height`, `roughness`, and `metallic`. Paths are relative; Base Color uses sRGB and data maps use Non-Color. Normal convention values are lowercase `opengl` or `directx`. Map descriptors include dimensions, source revision and SHA-256.

Windows writes the same canonical map keys and paths, includes `pbrSettings` and `seamless.params`, and embeds the ungraded source as `source/original.png` when available. `source.originalPath`, source dimensions and revision refer to that original source; map descriptors retain the generated map dimensions. Windows import checks bounded archive size, relative paths, duplicate names, hashes, map dimensions and embedded original-source dimensions.

Mirror Opposite Edges parameters are persisted in the existing seamless parameter object: algorithm selection, source inset, bleed distance, opacity and softness. Existing multiscale blending remains available.

Cross-application fixture round trips are still an acceptance task. Validate Windows-produced packages in Android and Blender, and Android-produced packages in Windows before marking interchange compatibility complete.

