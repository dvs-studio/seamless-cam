# PBR-WEB engine & renderer architecture

## Height relief and POM

Generated height-map pixels remain independent from the preview relief amount (`uReliefDepth`). The WebGL2 shader implements a calibrated `parallaxOcclusionMap()` ray-march path with:
- view-angle-adaptive sample budget (`Low` 6–12, `Med` 10–20, `High` 16–32),
- linear ray-height intersection interpolation,
- grazing-angle clamp (`safeZ = max(viewDirTangent.z, 0.22)`),
- exact `uReliefDepth <= 0.0005` baseline bypass, and
- one shared `wrapUv(parallaxOcclusionMap(baseUv, viewDirTangent))` across Base Color, Normal, Height, Roughness, and Metallic.

POM shifts tangent-space texture lookup only and cannot deform mesh silhouette edges; true vertex displacement remains a separate optional future enhancement.

## Edit repeat and perspective correction

Edit preview maintains separate `repeatH` / `repeatV` (`1..5`) booleans and tile counts decoupled from `preview.uvTiling` and PBR map generation. Transparent PNG alpha is preserved end-to-end with premultiplied-alpha bilinear and Catmull-Rom bicubic resampling (`sampleRgbaPremulBilinear`, `sampleRgbaPremulBicubic`) and composited over a scaled checkerboard or solid backdrop. Perspective Pins solves an 8-DOF four-corner planar homography (`solveHomography`) with convex/non-crossing quad validation (`validateQuad`) and inverse alpha-aware resampling (`rectifyPerspectivePins`); it rectifies a planar region and does not guarantee seamless edges without explicit seam blending.

## Implemented WebGL2 renderer state

`src/gl-preview.js` uploads all 5 generated PBR channels, tangent-space normal maps (`+Y` OpenGL / `-Y` DirectX), `Sphere`, `Cube`, and `Plane` meshes with UVs + orthonormalized TBN tangent basis, `Perspective` and `Orthographic` projections, 2-axis orbit/pan/zoom/resetCamera, view-space `vViewNormal` MatCap shading, equirectangular HDRI preview (exposure/rotation/intensity, labeled unprefiltered preview-only), WebGL2 unavailable 2D fallback, `webglcontextlost`/`webglcontextrestored` recovery, and full GPU resource disposal (`dispose()`). Offline browser GPU inspection via `file://` remains pending on a desktop browser host.
