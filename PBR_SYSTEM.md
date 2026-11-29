# PBR Material System

All five PBR maps are generated deterministically from the common cropped & seamless-processed source buffer (`GeneratedPbrSet`) with identical output dimensions.

## 1. Albedo (`AlbedoProcessor`)
- Applies per-channel tonal Levels (`inputBlack`, `inputWhite`, `gamma`, `outputBlack`, `outputWhite`) followed by HSL grading (`hueShift`, `saturation`, `lightness`).
- Isolated from modifying Normal, Height, Roughness, or Metallic maps.

## 2. Normal Map (`NormalMapGenerator`)
- Computes periodic wrapped luminance with configurable pre-smoothing and high-pass `fineDetail` boost.
- Runs 3×3 **Scharr** or **Sobel** gradient kernels across periodic boundaries.
- Supports **OpenGL (`+Y`)** and **DirectX (`-Y`)** green-channel conventions plus explicit `invertGreen` override.

## 3. Displacement / Height (`HeightMapGenerator`)
- Extracts tonal luminance, applies `blackLevel`/`whiteLevel` normalization, `midpoint`-pivoted `contrast`, `brightness`, `fineDetail`, `smoothing`, `heightScale`, and `invertHeight`.
- In the OpenGL ES 2.0 3D viewer, geometric displacement is approximated cleanly via **8-step Steep Parallax Occlusion Mapping (POM)** in tangent space (explicitly badged in the viewer).

## 4. Roughness (`RoughnessMapGenerator`)
- Combines inverted surface micro-luminance with high-frequency (`scale = 16`) and low-frequency (`scale = 3`) periodic FBM variation, contrast, highlight-exponent shaping, smoothing, and inversion.

## 5. Metallic (`MetallicMapGenerator`)
- Uses explicit user-controlled `threshold`, `maskStrength`, `contrast`, `variation`, and `metallicAmount` rather than assuming bright pixels are metallic.

## 6. 3D Lighting Model & Interactive Viewer (`PbrMaterialRenderer`)
- Single-pass OpenGL ES 2.0 Cook-Torrance GGX specular BRDF + Schlick Fresnel + metallic/dielectric energy conservation + 3-point studio directional lights + procedural dual-hemisphere studio IBL approximation + ACES-style filmic tone mapping.
- Horizon-attenuated 8-step Steep Parallax Occlusion Mapping (`ndotv` smoothstep scaling) prevents grazing/top-edge UV tearing on Cube, Sphere, and Plane geometries, with explicit `uUvTiling` (`1×`–`4×`) surface repetition control.
- Unrestricted `360°` orthonormalized trackball matrix orbit (no polar angle clamp) and widened pinch-to-zoom range (`1.1f..12.0f`).
- All textures uploaded to GL are scaled periodically via `BitmapBridge` bilinear filtering to power-of-two (`512×512`) with `GL_LINEAR` filtering and `GL_REPEAT` wrapping for universal ES 2.0 compliance.
