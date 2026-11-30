# Android PBR feature extraction map for independent desktop editors

Status: extraction reference from the current Android source. This document maps existing controls and processing ownership. It does not declare Windows or Web parity implemented.

## Source-of-truth modules

| Layer | Current Android source | Responsibility |
|---|---|---|
| PBR workspace/control UI | app/src/main/java/com/seamlesstexture/studio/ui/screens/PbrScreen.kt | Channel tabs, parameter controls, preview, generation and export actions |
| App/material state | app/src/main/java/com/seamlesstexture/studio/viewmodel/StudioViewModel.kt | Settings updates, source revision, invalidation, generation lifecycle, project/WIP |
| Serializable models | app/src/main/java/com/seamlesstexture/studio/model/StudioModels.kt | Material settings, map types, saved project and WIP records |
| Pipeline dispatcher | app/src/main/java/com/seamlesstexture/studio/processing/pbr/PbrPipeline.kt | Calls selected or all channel generators and groups outputs |
| Base Color | app/src/main/java/com/seamlesstexture/studio/processing/pbr/AlbedoProcessor.kt | Colour adjustment and base/albedo generation |
| Normal | app/src/main/java/com/seamlesstexture/studio/processing/pbr/NormalMapGenerator.kt | Gradient-based tangent normal generation and channel convention |
| Height | app/src/main/java/com/seamlesstexture/studio/processing/pbr/HeightMapGenerator.kt | Height/displacement map generation |
| Roughness | app/src/main/java/com/seamlesstexture/studio/processing/pbr/RoughnessMapGenerator.kt | Roughness generation |
| Metallic | app/src/main/java/com/seamlesstexture/studio/processing/pbr/MetallicMapGenerator.kt | Metallic mask generation |
| 3D material preview | app/src/main/java/com/seamlesstexture/studio/gl/PbrMaterialRenderer.kt | GLES2 shaders, GGX, Fresnel, POM, camera, light setup and material textures |
| Mesh construction | app/src/main/java/com/seamlesstexture/studio/gl/PbrMeshBuilder.kt | Cube/Sphere/Plane geometry, normals, tangent basis, UVs |
| Current material writer | app/src/main/java/com/seamlesstexture/studio/export/MaterialExporter.kt | Current individual map/ZIP material package writer |
| Saved project storage | app/src/main/java/com/seamlesstexture/studio/storage/ProjectRepository.kt | On-device project store and persisted project records |

## Existing five channel controls

These exact UI groups are the extraction start points in PbrScreen.kt. Re-read current symbols before porting; source may evolve.

### Base Color / Albedo
- Hue, saturation and lightness adjustments.
- Levels and gamma.
- Input/output is colour data; handle sRGB versus linear conversion deliberately.
- Generated Base Color must not contain preview lighting.

### Normal
- Strength and detail controls.
- Smoothing and contrast controls.
- Invert green channel.
- Explicit OpenGL +Y versus DirectX -Y convention.
- Sobel/Scharr gradient operator selection.
- Preserve tangent-space definition, channel orientation and normal renormalisation.

### Height / Displacement
- Height scale.
- Midpoint.
- Contrast and brightness.
- Levels.
- Detail and smoothing.
- Invert height.
- Preserve exact grayscale range and midpoint semantics in interchange metadata.

### Roughness
- Base roughness.
- Contrast.
- Fine and large-scale variation controls.
- Highlight adjustment.
- Smoothing.
- Invert.
- Roughness remains a linear data map in [0,1].

### Metallic
- Metallic amount.
- Mask strength.
- Threshold.
- Contrast.
- Variation.
- Treat generated mask as a heuristic unless there is explicit material knowledge; do not infer that every bright pixel is truly metal.

## Preview technology already present on Android
- Native OpenGL ES 2.0 in PbrMaterialRenderer.kt.
- GGX microfacet distribution, Schlick Fresnel and geometric attenuation.
- Current studio lighting uses a small number of directional lights; not MatCap and not HDRI.
- Parallax occlusion mapping is part of the height preview path.
- Cube, Sphere and Plane meshes use tangent/bitangent and UV support.
- Current camera was previously fixed perspective; new source adds Perspective/Orthographic and persisted FOV.
- Preview geometry, camera, preview environment and UV tiling are separate from map pixels and must not invalidate map generation.

## Existing export writer
MaterialExporter.kt exports individual PNG maps and a ZIP package with map files and material-settings.json. That existing package is not the proposed .ssmat format. Do not break its current output while adding a versioned .ssmat writer/reader. Build migration and round-trip tests.

## Features explicitly NOT existing as a complete implementation
- MatCap selection/rendering.
- Equirectangular HDRI with roughness-aware prefiltering.
- Complete command-based undo/redo history.
- Full before/after A/B workspace.
- Workspace preset manager.
- Shared .ssmat package.
- Full-resolution browser/WPF parity.

These are planned common capabilities. Implement independently in each product using docs/CROSS_PLATFORM_PBR_SPEC.md and docs/SHARED_MATERIAL_FORMAT.md.

## Parity procedure
1. Freeze and document Android algorithm version and control defaults.
2. Export deterministic small fixture source images and exact settings.
3. Save expected outputs for all five maps, including dimensions, colour-space and normal convention metadata.
4. Port one channel at a time into Web and Windows independently.
5. Compare outputs with numerical tolerances and explain any transfer-function/raster differences.
6. Add regression fixtures before declaring feature parity.
7. Keep preview renderer comparisons separate from map generator comparisons.