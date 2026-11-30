# PBR-WEB processing and renderer notes

## Five starter map channels
- Base Color: original colour with brightness, contrast and saturation adjustments.
- Height: source luminance transformed to a single-channel value.
- Normal: wrapped finite-difference gradients from height, normalised to RGB.
- Roughness: user-selected baseline plus a local luminance-variation heuristic.
- Metallic: threshold/softness/amount mask derived from source luminance.

Roughness and metallic heuristics are editable starting maps, not physically inferred truth. They must not be labelled equivalent to Android generators until the Android algorithm version, parameter mapping, wrap behaviour, transfer functions and output fixtures are matched.

## Normal convention
Target tangent-space +Y/OpenGL metadata. Keep convention explicit; never silently flip the green channel. Tests should include horizontal and vertical ramp fixtures.

## MatCap and HDRI
MatCap samples a user-selected image from view-space surface normal. It is view dependent and stylised; it is not physical IBL. Supply a local built-in default for offline startup.
Equirectangular HDRI samples a 2:1 panorama by reflection direction. A simple single panorama lookup is preliminary only; production-quality roughness response requires prefiltered mip levels/PMREM or equivalent. Environment changes must not change generated map pixels.

## Memory
Initial working-image maximum edge target: 2048px. Retain original file only while the session needs it and report any downscale. Avoid multiple full-size ImageData copies. Dispose ImageBitmap, WebGL textures and Object URLs when replaced.

## Parity
Exact parity requires porting Android edge wrapping, settings, clamp order, transfer functions, normal convention, seed/noise and algorithm version. Compare against fixtures exported from Android.