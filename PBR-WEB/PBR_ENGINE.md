undefined
## Height relief and POM

Keep generated height pixels independent from the preview relief amount. Add a visibly adjustable POM path in the WebGL2 shader, with adaptive view-angle sample count, interpolated ray intersection, grazing-angle clamp and consistent displaced UV sampling for all material channels. Zero relief must exactly match the baseline. POM shifts texture lookup and cannot change the mesh silhouette. A later true geometry-displacement mode requires subdivided mesh geometry and must be optional. Follow the root displacement specification and do not cap user-authored height-map/export resolution merely to bound interactive preview cost; manage preview quality separately.

## Edit repeat and perspective correction

Edit preview has separate U/X and V/Y repeat booleans, including all four on/off combinations. This is not PBR UV repeat. Transparent PNG alpha is preserved and composited over a checkerboard. Perspective Pins solves a four-corner homography for a planar region and inverse-warps output pixels with alpha-aware reconstruction. It does not itself guarantee seamless edges.

## Current source-audit warning — incomplete starter renderer

The checked-in shader currently samples Base Color, Roughness and Metallic only. Generated Normal and Height images are not uploaded or used. Only Sphere geometry exists; camera is perspective with horizontal rotation only. The environment path is a direct equirectangular lookup without roughness prefiltering, exposure, rotation or intensity controls. The MatCap lookup is not a verified view-space normal implementation. POM is absent. Do not mark the renderer complete until the full feature and test requirements in COMPLETION_AUDIT_AND_REBUILD_PLAN.md pass.
