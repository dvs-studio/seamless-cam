## Seam algorithm and source-preservation update — 2026-12-09

Two seam algorithms are supported: the existing multiscale/frequency-band blend and the alternative mirrored-opposite-edge blend. Mirrored mode maps each border inward from the opposite side using a flipped coordinate, applies a user-controlled source inset, and fades the overlay into unmodified pixels over a defined band. The default source inset and bleed distance are 30 px; opacity defaults to 100%; softness defaults to 0.65. Blending uses premultiplied alpha, and opposite borders are averaged after the bleed so their RGBA values match exactly.

Pre-PBR color preparation consists of input black/white points, gamma, output black/white points, hue, saturation and lightness. These controls generate a derived Base Color layer. The canonical source must remain unchanged and continues to feed height, normal, roughness and metallic generation. Do not bake Base Color grading into the source used for non-color maps.

On Windows the mirrored operation is represented by a separate editable raster layer. On Android and PBR-WEB it is selected in the seamless-processing stage. All platforms must retain the original input and expose the existing multiscale method.


## Displacement preview and edit tile repeat

See `docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md` for the detailed renderer and Edit-mode contract. Key separation rules:
- PBR relief uses the displacement/height map for POM in the material shader; this is a preview illusion, not true mesh silhouette displacement.
- Edit-mode horizontal (U/X) and vertical (V/Y) repeat switches are independent and affect only the Edit tile preview. They must never mutate `pbrUvTiling` or material maps.
- PBR material repeat and POM remain periodic and share a consistent displaced UV across all material channels.
- Transparent PNG alpha must survive tile preview, perspective rectification and export.
- Perspective Pins is a four-corner planar homography tool in Edit mode, not a 3D camera perspective control.