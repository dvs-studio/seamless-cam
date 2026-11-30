# PBR-WINDOWS file formats

## Source image import
Baseline formats: PNG, JPEG and WebP. Verify file signatures and decode bounds. Preserve original bytes only as needed for the project. Display decoded pixel dimensions and colour-profile handling.

## Current export
Do not claim .ssmat import/export until implemented. Map PNG export must include correct channel naming and explicit normal convention metadata where sidecar metadata is supported.

## Shared .ssmat target
Use the root docs/SHARED_MATERIAL_FORMAT.md contract. .ssmat is a ZIP archive with versioned JSON manifest and relative texture paths. Enforce entry-count, uncompressed-size, image-pixel, compression-ratio and path traversal limits. Reject symlinks and absolute paths. Never execute archive content.

## Colour semantics
Base Color is sRGB; Normal/Height/Roughness/Metallic are linear data. Normal records +Y OpenGL or -Y DirectX convention. Height stores scale and midpoint; roughness and metallic clamp [0,1].