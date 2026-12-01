undefined
## Height relief and POM

Keep generated height pixels independent from the preview relief amount. Add a visibly adjustable POM path in the WebGL2 shader, with adaptive view-angle sample count, interpolated ray intersection, grazing-angle clamp and consistent displaced UV sampling for all material channels. Zero relief must exactly match the baseline. POM shifts texture lookup and cannot change the mesh silhouette. A later true geometry-displacement mode requires subdivided mesh geometry and must be optional. Follow the root displacement specification and do not cap user-authored height-map/export resolution merely to bound interactive preview cost; manage preview quality separately.

## Edit repeat and perspective correction

Edit preview has separate U/X and V/Y repeat booleans, including all four on/off combinations. This is not PBR UV repeat. Transparent PNG alpha is preserved and composited over a checkerboard. Perspective Pins solves a four-corner homography for a planar region and inverse-warps output pixels with alpha-aware reconstruction. It does not itself guarantee seamless edges.