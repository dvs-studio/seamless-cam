# PBR-WEB file formats

## Images
Baseline import: PNG, JPEG and WebP through explicit local file input. Preserve original dimensions and colour metadata where available. Use bounded working buffers. Export generated channel maps as PNG. Preserve Base Color alpha where supported. Data maps are linear; Base Color is sRGB.

## Development session
The early browser session JSON is a development format only. It must not be called a shared .ssmat material package. It is incomplete until a load/restore path exists.

## Shared .ssmat target — blocking contract
Older notes reference docs/SHARED_MATERIAL_FORMAT.md, but that file is absent from the current repository tree. Before implementing .ssmat, create the shared root contract and align the separate Web and Windows products to it. Do not independently invent incompatible formats.

The shared format should define a versioned ZIP archive with manifest.json, relative paths for five maps, dimensions, colour-space metadata, normal convention, checksums, generator/settings metadata, preview state and optional MatCap/HDRI assets. It must define path validation, duplicate-entry rejection, limits for entry count and compressed/uncompressed sizes, compression-ratio checks, decoded image dimension limits and forward compatibility for unknown optional metadata.

## Normal and channel metadata
Record Base Color sRGB and data maps linear. Record normal +Y/-Y convention, height midpoint/scale, tiling, algorithm/generator version and source dimensions. Never infer normal convention from a filename.
