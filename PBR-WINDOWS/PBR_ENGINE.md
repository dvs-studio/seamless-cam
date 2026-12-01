undefined
## Visible displacement preview

Add a visibly adjustable POM path to the local WebGL2 renderer. Use tangent-space view-ray marching, adaptive sample counts, interpolated intersection, grazing-angle clamping and one shared displaced UV for the material channels. Zero height scale must match the baseline. POM is not geometry displacement and cannot change silhouettes. Keep true mesh displacement as an optional advanced mode requiring subdivided geometry. Separate preview quality/memory controls from source map/export resolution.

## Edit repeat and perspective rectification

Implement independent Edit U/X and V/Y repeat toggles with all four combinations. Do not bind them to PBR material UV repeat. Preserve transparent PNG alpha over checkerboard. Perspective Pins is a four-corner homography for a planar source region, applied by inverse mapping and alpha-aware resampling; it does not guarantee seamless output.