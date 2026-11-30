# Shared PBR feature contract — Android, Web and Windows

## Independence

Android is Kotlin/Compose/CameraX/GLES2. PBR-WEB is offline HTML/CSS/JavaScript with browser Canvas/WebGL and a single-file output. PBR-WINDOWS is C#/.NET WPF with native controls and an embedded local WebView2/WebGL preview. They share behaviour specifications only. No product imports another's source.

## Current Android source-of-truth map

- PBR screen and control groups: app/src/main/java/com/seamlesstexture/studio/ui/screens/PbrScreen.kt — PbrScreen, AlbedoControls, NormalControls, HeightControls, RoughnessOnlyControls, MetallicOnlyControls.
- State/revisions/project/WIP: app/src/main/java/com/seamlesstexture/studio/viewmodel/StudioViewModel.kt.
- Serialised material models: app/src/main/java/com/seamlesstexture/studio/model/StudioModels.kt.
- Dispatcher: app/src/main/java/com/seamlesstexture/studio/processing/pbr/PbrPipeline.kt.
- Generators: AlbedoProcessor.kt, NormalMapGenerator.kt, HeightMapGenerator.kt, RoughnessMapGenerator.kt, MetallicMapGenerator.kt in processing/pbr/.
- GLES2 renderer: app/src/main/java/com/seamlesstexture/studio/gl/PbrMaterialRenderer.kt.
- Mesh data: app/src/main/java/com/seamlesstexture/studio/gl/PbrMeshBuilder.kt.
- Existing ZIP exporter: app/src/main/java/com/seamlesstexture/studio/export/MaterialExporter.kt.
- Saved/WIP files: app/src/main/java/com/seamlesstexture/studio/storage/ProjectRepository.kt.

## Current five map semantics

| Semantic | Android map | Colour space | Meaning |
|---|---|---|---|
| baseColor | ALBEDO / Albedo | sRGB | Base surface colour, no lighting baked in |
| normal | NORMAL / Normal | Linear RGB | Tangent-space normal; record +Y OpenGL or -Y DirectX convention |
| height | DISPLACEMENT / Displacement | Linear | Grayscale height with scale and midpoint convention |
| roughness | ROUGHNESS / Roughness | Linear | Microfacet roughness in [0,1] |
| metallic | METALLIC / Metallic | Linear | Metalness in [0,1] |

AO may be a future optional interchange channel but is not currently one of Android's five generated outputs. Matching labels do not prove numerical parity; port and test against Android fixtures.

## Shared preview semantics

Geometry Sphere default; Cube and Plane alternatives. Perspective default and Orthographic optional. FOV slider affects perspective only. Camera orbit and preview zoom are independent from map generation. Studio preview mode is always available.

MatCap and equirectangular environment are separate preview modes:
- MatCap is a view-aligned lookup using view-space normal to sample a 2D image. It is a stylised appearance/reflection approximation, not an omnidirectional physical light source and not equivalent to HDRI.
- Equirectangular environment uses a lat-long panorama (normally 2:1) sampled by reflection direction. Production-quality roughness response requires a prefiltered mip chain / PMREM or equivalent. One sharp panorama sample at all roughness levels is only a preliminary view and must be labelled as such.
- Include environment rotation/intensity/exposure and a stable Studio fallback.
- Assets are local. Bound decoded dimensions, GPU memory and release replaced textures.

Baseline panorama image formats: PNG/JPEG/WebP. True Radiance HDR and OpenEXR require a reviewed platform-specific decoder; do not assume every default decoder supports them.

## Platform rules

Android: GLES2-compatible shader path, explicit GL texture units, context-loss re-upload and limited environment resolution.

Web: WebGL2 preferred with a 2D-only fallback, Canvas2D maps, no CDN/network, explicit disposal of Object URLs, and inlined source/resources in final HTML.

Windows: WPF owns native interaction and files. First renderer is a local WebView2/WebGL viewport stored inside PBR-WINDOWS. Use a typed versioned bridge and local virtual-host mapping. No remote navigation, external JS or reference to PBR-WEB files.

## Not yet existing across all products

Full undo/redo, A/B before/after, preset manager, lighting presets, .ssmat import/export, MatCap/HDRI production renderer, and AO map generation. Implement independently and track parity in each FEATURE_INDEX.md.
