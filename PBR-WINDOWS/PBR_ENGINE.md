# PBR-WINDOWS engine & renderer notes

## Visible displacement preview
`Assets/Preview/preview.js` implements a calibrated WebGL2 `parallaxOcclusionMap()` path with tangent-space view-ray marching, adaptive sample budgets (`Low` 6–12, `Med` 10–20, `High` 16–32), linear hit interpolation, grazing-angle clamping (`max(viewTan.z, 0.22)`), exact `reliefDepth <= 0.0005` baseline bypass, and one shared `wrapUv` lookup across Base Color, Height, and Normal textures. POM shifts fragment UVs only and does not alter mesh silhouettes or source height pixels.

## Edit repeat and perspective rectification
`MainViewModel` and `MainWindow.xaml.cs` implement independent `EditRepeatH` and `EditRepeatV` toggles decoupled from `PbrUvTiling`, preserve BGRA32 transparency over a Checkerboard or solid backdrop, and host four-corner Perspective Pins backed by `PerspectivePinEngine` (planar quad validation, 8-DOF homography solve, premultiplied-alpha inverse bilinear resampling; no automatic edge blending).

## Material preview colour and environment composition — 2026-12-13

### Base Color is the material, not the environment

The Base Color/Albedo map is the surface reflectance input and must remain visible over the complete geometry. For every mesh, including Sphere, use the same material-map binding and a valid UV set. The fragment pipeline must not substitute a neutral grey fallback after a valid Base Color has been uploaded.

The current reported Sphere defect (albedo colour visible mainly near the top, most of the sphere grey) is a release-blocking preview defect. Audit sphere UV generation and seam/pole layout, UV interpolation, sampler/uniform state, texture upload format, sRGB-to-linear conversion and final colour composition. Verify with a solid saturated texture, four-quadrant/checker texture, vertical gradient and photograph; rotate through the full sphere and inspect both poles and the seam. Compare against Cube and Plane. A source-level check is insufficient: keep browser/WebView2 GPU visual acceptance pending until captured on a supported Windows machine.

### MatCap and HDRI are environment contributors

Keep the independent MatCap asset and equirectangular HDRI asset paths. Neither environment texture is a replacement Base Color map.

- MatCap maps view-space normals to a stylised lighting/reflection response. Blend its contribution into the preview lighting/specular response while retaining Base Color and the Normal/Roughness/Metallic channels.
- HDRI contributes environment illumination and specular reflection from the reflected view vector. Keep its roughness-aware prefiltered mip chain and use Roughness to select environment blur/LOD. Do not sample it as the object's diffuse albedo.
- Provide separate MatCap Influence and HDRI Influence controls, expressed as a user-facing 0–100% contribution. Keep HDRI exposure and rotation independent. At 0%, restore the ordinary material + Studio lighting result. At higher strengths, environment response should rise without washing out or replacing albedo.
- Lighting/environment changes are preview state and must never mutate or regenerate exported PBR maps.

### Studio three-point lighting interaction

Expose Auto/Manual mode for the Key, Fill and Rim lights. In Manual mode, the user selects one light and swipes/drags in the 3D viewport to rotate that light around the model. A selected-light drag must be captured by the light control and not also orbit the camera; ordinary camera orbit remains the default with no light selected. Give each light an independent tint/colour and intensity, plus Reset Studio Lighting.

The WPF-to-WebView2 bridge must carry only typed, versioned, allow-listed lighting state (for example selected light, azimuth/elevation, colour and intensity). Validate numeric bounds and colour values in WPF and renderer; never expose filesystem access or arbitrary script execution through the bridge. Persist preview-light settings separately from material map data.

### Camera / renderer acceptance remains external

The application source contains local camera and IP webcam capture entry points, but actual USB/built-in camera hardware and IP webcam endpoint behaviour remain unverified. Likewise, WebView2 startup, WebGL2 shader rendering, GPU-driver compatibility, context-loss recovery and texture disposal require the physical Windows acceptance matrix in `TESTING.md`. A successful build or `--startup-smoke` cannot close these items.
