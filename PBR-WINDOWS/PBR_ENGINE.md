# PBR-WINDOWS PBR engine and preview

## Map semantics
Use the five required outputs in docs/CROSS_PLATFORM_PBR_SPEC.md: sRGB baseColor and linear tangent normal, height, roughness and metallic maps. AO remains optional future metadata, not a currently available Android generated map.

## Renderer strategy
First version uses WebView2 and product-local WebGL2. WPF remains responsible for the app. A native D3D11 or OpenGL2 backend can be considered later behind IPreviewRenderer; only add it if profiling, driver compatibility or feature requirements justify it.

## MatCap
View-space normal XY maps to a MatCap image. It is stylised view-dependent appearance, not physical HDR environment lighting. MatCap is local and separate from HDRI.

## Equirectangular environment
Use a 2:1 lat-long panorama to sample reflection directions. For roughness response, prefilter specular environment into mip levels/PMREM. One image sampled at all roughness values is preliminary only. Keep an environment rotation, intensity and exposure independent from source map generation.

## Resource budgets
Limit decoded source edge/bytes. Dispose replaced GPU textures and WebView2 bitmaps. On WebGL context loss, rebuild buffers/textures from CPU-side bounded copies. Fall back to neutral studio lighting if image environment fails.

## Parity policy
Map processors are independent C# implementations. Build deterministic fixtures that compare each map with Android outputs and document tolerance. Do not infer parity from a matching UI.