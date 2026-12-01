undefined
## Displacement and Edit tile preview invariants

- Read `docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md` before changing PBR height/displacement, Edit repeat, perspective/crop or transparent image handling.
- Preserve the existing GLES2 `parallaxOcclusionMap()` path. Do not accidentally remove it during shader cleanup. Validate visible relief using a high-contrast height fixture, Plane geometry and an oblique camera.
- Edit-mode horizontal and vertical repeat are independent preview-only state. Never bind them to `pbrUvTiling` or use them to rewrite source pixels/maps.
- Perspective Pins is a four-corner planar homography with inverse resampling; it is not a 3D camera control and does not guarantee seamless edges.
- Preserve PNG alpha through transforms and edge QA. Add regression tests and update root plus platform-specific bookmarks and feature indexes.