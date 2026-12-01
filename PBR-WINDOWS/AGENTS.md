undefined
## Displacement, tile repeat and perspective pins

- Follow `../docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md` for the shared behaviour contract.
- Keep PBR height-map POM distinct from Edit-mode U/V repeat. Edit switches are preview-only and must not modify material UV repeat.
- Preserve transparent PNG alpha through preview, rectification and export.
- Implement Perspective Pins as a four-corner planar homography with inverse resampling, not a 3D camera feature.
- Track Windows-specific implementation in this folder only; do not edit Android or PBR-WEB.