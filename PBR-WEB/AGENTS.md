undefined
## Displacement, tile repeat and perspective pins

- Follow `../docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md` for behaviour and acceptance criteria.
- Implement Edit horizontal/vertical repeat as independent preview-only booleans; do not confuse them with PBR material UV tiling.
- Preserve alpha for transparent PNG preview and perspective transforms.
- PBR preview must include a visibly testable POM/relief control where supported by WebGL2; clearly label it as a texture-space illusion, not silhouette displacement.
- Perspective Pins uses a four-corner homography and inverse resampling for a single planar region. It must not be represented as a freeform warp or 3D camera control.
- Update this product's bookmarks, feature index, engine notes and changelog. Do not edit Android or PBR-WINDOWS.