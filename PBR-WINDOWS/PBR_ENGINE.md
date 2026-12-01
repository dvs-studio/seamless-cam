# PBR-WINDOWS engine & renderer notes

## Visible displacement preview
`Assets/Preview/preview.js` implements a calibrated WebGL2 `parallaxOcclusionMap()` path with tangent-space view-ray marching, adaptive sample budgets (`Low` 6–12, `Med` 10–20, `High` 16–32), linear hit interpolation, grazing-angle clamping (`max(viewTan.z, 0.22)`), exact `reliefDepth <= 0.0005` baseline bypass, and one shared `wrapUv` lookup across Base Color, Height, and Normal textures. POM shifts fragment UVs only and does not alter mesh silhouettes or source height pixels.

## Edit repeat and perspective rectification
`MainViewModel` and `MainWindow.xaml.cs` implement independent `EditRepeatH` and `EditRepeatV` toggles decoupled from `PbrUvTiling`, preserve BGRA32 transparency over a Checkerboard or solid backdrop, and host four-corner Perspective Pins backed by `PerspectivePinEngine` (planar quad validation, 8-DOF homography solve, premultiplied-alpha inverse bilinear resampling; no automatic edge blending).