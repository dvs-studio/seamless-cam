undefined
## Displacement preview and edit tile repeat

See `docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md` for the detailed renderer and Edit-mode contract. Key separation rules:
- PBR relief uses the displacement/height map for POM in the material shader; this is a preview illusion, not true mesh silhouette displacement.
- Edit-mode horizontal (U/X) and vertical (V/Y) repeat switches are independent and affect only the Edit tile preview. They must never mutate `pbrUvTiling` or material maps.
- PBR material repeat and POM remain periodic and share a consistent displaced UV across all material channels.
- Transparent PNG alpha must survive tile preview, perspective rectification and export.
- Perspective Pins is a four-corner planar homography tool in Edit mode, not a 3D camera perspective control.