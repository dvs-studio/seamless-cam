# Seamless Studio material package — shared interchange contract

Status: **canonical writer, reader, and Blender importer implemented in source (2026-12-02; Android CI & live Blender GUI gates pending)**. `blender-addon/` passes 6/6 Python archive/node tests on canonical & legacy packages; Android `CanonicalMaterialPackage.kt`, `MaterialExporter.kt`, `ProjectRepository.kt`, and `PbrMaterialRenderer.kt` off-screen RGBA sphere thumbnail capture (`test43`–`test46`) await fresh Android CI and physical device verification.

## 1. One ZIP container, two extensions

`.ssmat` and `.zip` are two filename extensions for the **same ZIP-based material package**. They must not represent separate schemas.

- `.ssmat` is the branded material-package extension.
- `.zip` is the standard ZIP option for Android and general file sharing.
- Both use the same canonical internal directory layout and `manifest.json`.
- Renaming a valid package from `.zip` to `.ssmat`, or vice versa, must not change its ability to import.
- Importers identify the package by ZIP signature and internal contents, never by extension alone.
- Android and Blender should share one archive contract and one set of semantic map names.

## 2. Canonical container layout

```
MaterialName.ssmat   (or MaterialName.zip; identical internal ZIP structure)
├── manifest.json
├── textures/
│   ├── basecolor.png
│   ├── normal.png
│   ├── height.png
│   ├── roughness.png
│   ├── metallic.png
│   └── ao.png                 (optional future channel)
├── preview/
│   ├── thumbnail.png          (optional transparent 360° sphere render)
│   └── tiled-preview.png      (optional)
├── environments/
│   ├── matcap.png             (optional)
│   └── studio-hdri.png        (optional)
└── source/
    └── original.png           (optional, only when user requests it)
```

Only referenced files belong in the archive. Use relative forward-slash paths. Reject absolute paths, parent traversal, drive letters, UNC paths, symlinks and entries outside the package root. Never execute archive content.

## 3. Manifest fields

Top-level: `format` = `seamless-studio-material`, `formatVersion` (major/minor), `application`, `material`, `source`, `seamless`, `maps`, `preview`, `environment` and `portability`.

Material: display name, creation/update timestamp, notes.

Source: original dimensions, known profile, informational source filename, optional SHA-256 and transform/crop metadata. An absolute local path is never required to reopen.

Seamless: algorithm version, blend level, seed and parameters.

Maps: semantic channel, relative path, width/height, bit depth, pixel format, colour space, normal convention, wrap mode, source revision, generation settings and SHA-256.

Preview: optional `thumbnail` path, width/height, PNG/RGBA/alpha declaration, sphere geometry, projection and camera/orbit settings; optional tiled-preview path. A thumbnail is presentation-only and never substitutes for a map.

Environment: optional studio/matcap/hdri mode, asset path, rotation, intensity, exposure, decoded size and prefilter status.

Portability: relative paths only; preserve unknown optional data on round-trip where possible.

## 4. Semantic channels and current Android output

| Semantic | Canonical path | Current Android legacy entry | Notes |
|---|---|---|---|
| `baseColor` | `textures/basecolor.png` | `Albedo.png` or `Albedo.jpg` | Base colour/albedo |
| `normal` | `textures/normal.png` | `Normal.png` | Tangent-space normal; convention must be declared |
| `height` | `textures/height.png` | `Displacement.png` | Height/displacement; preserve scale and midpoint metadata |
| `roughness` | `textures/roughness.png` | `Roughness.png` | Linear data |
| `metallic` | `textures/metallic.png` | `Metallic.png` | Linear data |
| `ao` | `textures/ao.png` | Not currently exported | Optional future channel |
| `emission` | Reserved optional channel | Not currently exported | Do not invent |
| `bump` | Reserved optional channel | Not currently exported | Do not invent |

Current Android source (`MaterialExporter.kt`) writes root-level `Albedo.*`, `Normal.png`, `Displacement.png`, `Roughness.png`, `Metallic.png`; optional `source_original.png`, `preview_tiled_3x3.png` and `material-settings.json`. This is the legacy Android ZIP layout, not the canonical manifest layout yet.

Legacy import compatibility must remain:
- Recognize those root-level filenames case-insensitively.
- `material-settings.json` is optional; maps can still be imported without it.
- Accept a legacy package with either `.zip` or `.ssmat` extension.
- Map legacy `Displacement.png` to semantic `height`, not to normal or bump.
- Preserve legacy package settings where possible during conversion.

## 5. Colour spaces

- `baseColor` is sRGB.
- `normal`, `height`, `roughness`, `metallic` and `ao` are linear / Non-Color data.
- Normal must state tangent-space convention (+Y/OpenGL or -Y/DirectX).
- Height stores scale and midpoint convention.
- Roughness, metallic and AO clamp to [0,1].
- Use manifest declarations when present; legacy defaults must be documented and surfaced in import review.

## 6. Thumbnail contract

Preferred thumbnail: `preview/thumbnail.png`, square PNG RGBA with a transparent background and a rendered 360-degree material sphere. Suggested target size is 512×512, with a smaller bounded fallback on memory-constrained devices.

Android should capture the actual PBR sphere from the existing GLES renderer after the canonical maps are ready. Use an off-screen RGBA framebuffer, transparent clear, depth attachment and GL-thread readback; vertically flip the pixels before PNG encoding. Do not screenshot the app UI or visible opaque GLSurfaceView background. Restore GL state and release all temporary resources. If capture fails, export the maps without a thumbnail and report the fallback; do not fail the material export.

If the thumbnail is absent or invalid, Blender uses a generic neutral sphere/material icon. A missing thumbnail must never block map import. Thumbnail data is never used as a substitute for full-resolution textures.

## 7. Export and import rules

Android should expose both:
- **Seamless Material (.ssmat)**
- **Standard ZIP (.zip)**

Both actions call the same canonical writer. Only the output extension differs. Their internal entries and manifest semantics must be the same. Prefer deterministic entry order and stable metadata for reproducible archives.

Android's new importer and the Blender add-on must both read:
1. canonical `manifest.json` packages with either extension;
2. legacy Android ZIP packages with either extension.

The Blender importer should present both extensions in the same file selector, allow batch selection, validate the ZIP structure and use the manifest's semantic channel mapping. The extension is not proof of package type.

## 8. Compatibility and archive security

- Unknown optional fields should be preserved or ignored safely.
- Unknown required major versions report unsupported format.
- Missing assets or checksum mismatch are surfaced; never silently substitute another map.
- Dimension mismatch is reported and never silently stretched.
- Normal convention mismatch offers explicit green-channel conversion.
- Minor format versions may add optional fields with safe defaults.
- Set limits for entry count, expanded bytes, per-image bytes, compression ratio, dimensions and path length.
- Reject traversal, duplicate normalized paths, symlinks, encrypted entries and invalid archive structures.
- Decode in bounded memory. Do not load network URLs from the manifest.
- Never execute archive content.

## 9. Detailed build instructions

See [BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md](BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md) for the full Blender add-on and Android companion implementation brief, including legacy package detection, semantic node pairing, transparent sphere thumbnail capture, test fixtures, security limits and release gates.

## Cross-platform additions — 2026-12-09

The canonical package remains `seamless-studio-material` version 1.0 with `manifest.json`, semantic map keys `baseColor`, `normal`, `height`, `roughness`, and `metallic`, relative map paths, sRGB Base Color, Non-Color data maps, lowercase `opengl`/`directx` normal convention values and SHA-256 descriptors.

Windows writes the same canonical map keys and paths, includes `pbrSettings` and `seamless.params`, and embeds the ungraded source as `source/original.png` when it is available. `source.originalPath`, source dimensions and revision refer to that original source; map descriptors retain the generated map dimensions. Windows import checks bounded archive size, relative paths, duplicate names, hashes, map dimensions and embedded original-source dimensions.

Mirror Opposite Edges parameters are persisted in the existing seamless parameter object: algorithm selection, source inset, bleed distance, opacity and softness. Existing `MULTISCALE` remains available; this is an alternative algorithm, not a replacement.

Cross-application fixture round trips are still an acceptance task. In particular, validate Windows-produced `.ssmat` import in Android and Blender, and Android-produced `.ssmat` import in Windows before marking interchange compatibility complete.

