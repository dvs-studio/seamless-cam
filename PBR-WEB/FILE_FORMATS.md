# PBR-WEB file formats

## Images
Baseline import: PNG, JPEG and WebP through browser file input. Preserve original dimensions in metadata and use a bounded working copy. Export generated channel maps as PNG. Alpha must remain present for Base Color where the algorithm preserves it.

## Session export
The early browser session JSON is a development format. It must not be called a shared .ssmat material package. A session may contain settings and embedded data URLs, but it is intentionally distinct from the agreed interchange archive.

## Shared .ssmat target
Follow the versioned archive described in ../../docs/SHARED_MATERIAL_FORMAT.md. It is a ZIP with manifest.json and relative texture paths. Never write absolute disk paths as required asset references. Validate entry counts, size, compression ratio, path traversal and decoded dimensions.

## Normal and channel metadata
Record color space, normal +Y/-Y convention, height midpoint/scale, tiling and generation version. Base Color is sRGB; data maps are linear.