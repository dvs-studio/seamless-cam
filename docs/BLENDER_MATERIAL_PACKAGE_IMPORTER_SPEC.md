# Blender Material Package Importer — Build Specification

Status: **implemented in source & unit-tested; external Blender 3.6 / Android CI & device release gates pending** (2026-12-02). `blender-addon/` builds `blender-addon/dist/seamless_studio_importer.zip` and passes all 6 Python tests; Android canonical `.ssmat`/`.zip` writer/reader + off-screen GLES2 RGBA 360° sphere thumbnail (`test43`–`test46`) are implemented in `app/` pending fresh Android CI and hardware testing.

## 1. Goal

Build a Blender add-on that imports Seamless Studio material packages from either file extension:

- `.ssmat` — the branded Seamless Studio material extension.
- `.zip` — the ordinary ZIP extension used by Android's standard export option.

These are **not two different data formats**. Both extensions identify the same ZIP container and the same package contents. A user must be able to rename a valid `.zip` file to `.ssmat`, or a valid `.ssmat` to `.zip`, without changing its contents or losing compatibility.

The importer must inspect the archive signature and contents, not decide compatibility from the filename extension. The file browser must offer both extensions in one selection flow and should support importing multiple selected packages in one batch.

The companion Android work is to export the same canonical package under either extension and to embed a transparent thumbnail rendered from the 360-degree PBR sphere preview.

## 2. Platform and add-on constraints

- Target Blender 3.0–3.6 first; keep code structured so later Blender versions can be supported without rewriting the archive parser.
- Use Python standard-library `zipfile`, `json`, `hashlib`, `pathlib`, and Blender's supported Python API. Do not require a network connection or external Python package.
- Provide an installable ZIP add-on package, a clear Preferences/Material Properties or 3D View entry point, and an Import Material Package file-browser operator.
- File selector filter must include both `*.ssmat` and `*.zip`. Do not reject a file merely because its extension is unexpected if its ZIP signature and internal structure are valid.
- Keep parsing and validation independent from Blender node construction so archive tests can run under ordinary Python.
- Never execute Python, scripts, drivers, or other active content from an archive. Treat every archive field and filename as untrusted data.

## 3. Package identity and compatibility detection

The package is a ZIP archive. Validate its ZIP signature/central directory, then inspect entries.

### Canonical package
A canonical package is identified by:
- `manifest.json` at the archive root;
- `format` equal to `seamless-studio-material`;
- a supported `formatVersion`;
- map paths declared by the manifest.

The extension may be `.ssmat` or `.zip`.

### Legacy Android package
The current Android exporter (`app/src/main/java/com/seamlesstexture/studio/export/MaterialExporter.kt`) writes a ZIP with root-level entries:
- `Albedo.png` or `Albedo.jpg` (extension depends on selected albedo format);
- `Normal.png`;
- `Displacement.png`;
- `Roughness.png`;
- `Metallic.png`;
- optional `source_original.png`;
- optional `preview_tiled_3x3.png`;
- optional `material-settings.json`.

Support these exact legacy names case-insensitively, with cautious aliases such as `BaseColor` only where unambiguous. Legacy `.zip` and legacy ZIP renamed to `.ssmat` must both import. Missing `material-settings.json` must not prevent map import.

### Detection order
1. Validate that the selected file is a readable ZIP archive.
2. If canonical `manifest.json` exists and declares the supported format, parse canonical mode.
3. Otherwise, detect known legacy Android root-level map entries and parse legacy mode.
4. If neither layout matches, report a concise unsupported-package error and list the missing/unknown expected entries.
5. Do not use the extension as a format discriminator. Extension is only a UI filter and suggested export suffix.

## 4. Canonical package layout

New Android exports and the add-on's test fixtures should use this shared layout:

```
MaterialName.ssmat   (or MaterialName.zip; identical internal ZIP structure)
├── manifest.json
├── textures/
│   ├── basecolor.png
│   ├── normal.png
│   ├── height.png
│   ├── roughness.png
│   ├── metallic.png
│   └── ao.png                 (optional; only when actually available)
├── preview/
│   ├── thumbnail.png          (optional transparent sphere render)
│   └── tiled-preview.png      (optional 3×3 texture preview)
├── environments/
│   ├── matcap.png             (optional)
│   └── studio-hdri.png        (optional)
└── source/
    └── original.png           (optional; include only when user requests it)
```

Only include files that are actually present and referenced. Use relative forward-slash paths. No absolute paths, machine-specific paths, external URLs, executable payloads, or unreferenced hidden files.

### Manifest contract

The manifest should include:
- `format`: `seamless-studio-material`;
- `formatVersion`: explicit major/minor version;
- `application`: application name and version;
- `material`: display name, created/updated timestamps and optional notes;
- `source`: source dimensions, optional source filename, source hash and transform/crop metadata;
- `seamless`: algorithm/version, blend level, seed and settings where available;
- `maps`: semantic channel, relative path, dimensions, bit depth/pixel format, colour space, normal convention, wrap mode, source revision and SHA-256;
- `preview`: thumbnail path, image dimensions, alpha/background declaration, preview geometry (sphere), projection, camera/orbit state, and optional tiled-preview path;
- `environment`: optional MatCap/HDRI mode, path and preview settings;
- `portability`: relative-path-only declaration and optional producer capabilities.

Unknown optional fields should be preserved where practical or ignored safely. Unknown required major versions must be rejected with a useful message. The full schema and colour rules remain defined in `docs/SHARED_MATERIAL_FORMAT.md`.

### Semantic channel mapping

| Canonical semantic | Canonical path | Legacy Android entry | Blender intent |
|---|---|---|---|
| `baseColor` | `textures/basecolor.png` | `Albedo.png` or `Albedo.jpg` | Base Color / Albedo |
| `normal` | `textures/normal.png` | `Normal.png` | Tangent-space Normal |
| `height` | `textures/height.png` | `Displacement.png` | Height / Displacement |
| `roughness` | `textures/roughness.png` | `Roughness.png` | Roughness |
| `metallic` | `textures/metallic.png` | `Metallic.png` | Metallic |
| `ao` | `textures/ao.png` | none in current Android exporter | Ambient Occlusion, optional |
| `emission` | reserved optional future channel | none | Emission, only if present |
| `bump` | reserved optional future channel | none | Bump, only if present |

Do not invent absent AO, emission, or bump images. Do not silently treat height as a normal map or vice versa. Current Android output has five generated maps: Albedo, Normal, Displacement/Height, Roughness and Metallic.

Colour-space defaults: Base Color is sRGB; Normal, Height, Roughness, Metallic and AO are Non-Color/linear data. Use the manifest's explicit values when present. Normal-map convention must be shown and handled explicitly; do not silently invert the green channel.

## 5. Thumbnail policy

A thumbnail is presentation metadata only; it is never a substitute for full-resolution maps.

- Preferred path: `preview/thumbnail.png`, PNG RGBA with transparent background.
- If absent, corrupt, unsupported, or not declared, the add-on must still import the material.
- Generate a generic fallback thumbnail in the add-on UI: a neutral shaded sphere/checker or a simple Seamless Studio material icon. Do not create a fake map or connect the fallback as a shader texture.
- If a valid `preview/tiled-preview.png` or legacy `preview_tiled_3x3.png` exists, it may be shown as secondary package artwork, not as the sphere thumbnail.
- Validate image dimensions and byte size before decoding. The UI must show a clear fallback state rather than a blank/error preview.

## 6. Blender importer experience

Provide:
- A single file-browser import action showing both `.ssmat` and `.zip`.
- Multi-select/batch import with a per-file result list: imported, imported with warnings, skipped, or failed.
- A package preview panel with material name, thumbnail/fallback, map availability, dimensions, colour-space notes and normal convention.
- A map-assignment review step before node creation. Manifest semantics take priority; legacy names use the fixed mapping above.
- Manual map reassignment and optional filename suggestions. Manual choices must override auto-pairing and remain saved in the generated material/node metadata.
- Options for creating a new material, updating the active material, or importing maps only.
- A clear report for missing channels, checksum mismatch, dimensions mismatch, unsupported version, unreadable image and legacy conversion.
- Keep original filenames and package metadata in custom properties where useful; never store extracted archive paths as permanent absolute paths.

### Material/node creation

- Build a working Blender Principled BSDF material as the guaranteed fallback.
- Connect Base Color, Roughness, Metallic and Normal correctly. Route Normal through a Normal Map node; route Height/Displacement through a clearly labelled height/displacement path and expose scale/midlevel controls. Do not silently connect height to bump if the user selected displacement.
- If the target Image Titan add-on is installed, provide an integration adapter that uses its actual supported custom image nodes and sockets. Inspect the installed add-on source/API before writing identifiers; do not guess `bl_idname` values or fabricate a fourth core node type.
- If Image Titan is unavailable, use standard Blender nodes and show a non-blocking notice. Do not make Image Titan a hard dependency for archive reading.
- Preserve the established Image Titan three-node architecture when integrating: Image Titan Image, MixRGB-Titan and Image Titan Environment. Do not introduce a replacement custom node architecture.
- Keep the archive reader, semantic map model, UI review and node backend as separate modules.

### Blender image datablocks and portability

- Extract only validated image files to a managed add-on cache or a user-selected destination. Use unique stable names to avoid collisions.
- Prefer packing imported images into the .blend after successful node creation, or provide an explicit Pack Images option. The resulting material must not break when the original ZIP is moved.
- Avoid extracting arbitrary paths. Normalize archive paths and reject absolute paths, drive letters, UNC paths, parent traversal, symlinks and entries outside the archive root.
- Avoid overwriting an existing image datablock with the same name; detect content hash and reuse only when identical.

## 7. Android companion implementation

Update Android export so a user can choose:
- **Seamless Material (.ssmat)**;
- **Standard ZIP (.zip)**.

Both choices must call the same canonical package writer and produce identical internal entries/manifest. Only the outer filename suffix differs. Do not maintain separate serializers or subtly different map naming rules.

### Canonical Android export contents
- Write `manifest.json` and semantic `textures/*` paths.
- Include the five currently generated maps: baseColor, normal, height (from the current Displacement map), roughness and metallic.
- Preserve map dimensions, source revision, colour-space declarations, normal convention and generation settings.
- Include optional original source and tiled preview only when the corresponding export options are enabled.
- Include the transparent sphere thumbnail at `preview/thumbnail.png` when capture succeeds.
- Keep `material-settings.json` and root-level map names readable by the legacy importer. The new Android importer should accept both canonical packages and the old legacy packages. A transitional dual-write compatibility mode may include legacy aliases only if storage duplication is acceptable and tests prove it; canonical manifest remains authoritative.
- Update package export and import code together. Do not label the existing legacy package as canonical before migration is implemented.

### 360° sphere thumbnail capture

Use the existing `PbrMaterialRenderer` and current preview state as the source of truth. The thumbnail must depict the actual material sphere with the active generated maps and current preview settings, not a separately approximated sphere.

Implementation guidance:
1. Add a dedicated thumbnail capture request that runs on the GL render thread. Capture a square, deterministic preview (suggested 512×512; allow a smaller memory-safe size on constrained devices).
2. Render the sphere with the current material maps, lighting and a stable attractive orbit. Use the user's current orbit if appropriate, but provide a deterministic default if no interaction has occurred.
3. Render to an off-screen RGBA framebuffer (colour texture plus depth attachment) and clear to transparent. Do not rely on screenshotting the Android UI or the visible GLSurfaceView surface, because that can include controls/background and may not preserve alpha.
4. Keep sphere pixels opaque and background pixels transparent. If GLES2 off-screen framebuffer support is unavailable or fails, use a documented fallback rather than crashing export.
5. Read pixels on the GL thread, vertically flip rows for PNG orientation, convert to an Android Bitmap with correct alpha, and encode PNG. Never save JPEG for this thumbnail.
6. Restore previous GL framebuffer, viewport, clear colour, blend/depth/cull state and texture bindings after capture. Do not disrupt the live preview.
7. Release framebuffer, renderbuffer, texture and temporary Bitmap resources on success, cancellation and failure.
8. Do not capture while maps are stale or generation is incomplete. Use the latest committed canonical map revision and report which revision produced the thumbnail.
9. Add unit-testable helpers for metadata/PNG packaging and device/instrumentation checks for actual GLES alpha output. Verify transparent corner pixels and opaque sphere centre pixels.
10. If capture fails, export the material package without a thumbnail and let the Blender add-on use its generic fallback. A thumbnail failure must never block map export.

The GL renderer currently clears its visible surface with an opaque background; do not assume it already supports transparent screenshots. Off-screen transparent rendering is a new feature to implement and test.

## 8. Security, resource limits and robustness

- Enforce maximum archive bytes, entry count, expanded total bytes, per-image bytes, image dimensions, compression ratio and path length.
- Reject duplicate normalized paths, path traversal, symlinks, encrypted entries, malformed JSON, invalid UTF-8 and unsupported image formats.
- Verify SHA-256 for each manifest-declared asset when a hash is present. Report mismatches and let the user cancel; never silently swap files.
- Decode images with bounded memory. Estimate decoded memory before loading large images.
- Do not access network URLs in a manifest. Do not execute archive content.
- Treat missing thumbnails as a recoverable warning; treat missing required maps or invalid package structure as a material import warning/error according to the channel.
- Do not delete or modify the user's source archive.

## 9. Test plan and acceptance criteria

### Python/archive tests
- Canonical `.ssmat` imports.
- Canonical `.zip` imports.
- Renaming canonical `.zip` to `.ssmat` preserves successful import.
- Renaming canonical `.ssmat` to `.zip` preserves successful import.
- Legacy Android ZIP imports with `material-settings.json`.
- Legacy Android ZIP imports without `material-settings.json`.
- Legacy Android ZIP renamed to `.ssmat` imports.
- Both extensions appear in one file selector and multiple selected packages import independently.
- Missing/corrupt thumbnail uses generic fallback and maps still import.
- Missing optional AO/emission/bump does not create fake nodes or images.
- Checksum mismatch, bad path, duplicate path, oversized archive, invalid image, unknown major version and malformed manifest produce safe, readable errors.
- Importing the same package twice does not create accidental duplicate image datablocks or overwrite unrelated materials.

### Blender integration tests
- Material nodes connect to the correct Principled BSDF inputs.
- Base Color uses sRGB; data maps use Non-Color.
- Normal passes through Normal Map node with convention handling.
- Height/Displacement remains distinct and exposes scale/midlevel.
- Packed image option survives moving the source package.
- Image Titan adapter is tested against the actual supported add-on version; standard-node fallback always works.

### Android tests
- Export `.zip` and `.ssmat` from the same fixture; compare uncompressed entry names and bytes, allowing only intentionally variable timestamp/manifest fields if any. Prefer deterministic manifests so byte-for-byte equality can be achieved.
- Re-import both extensions using the same Android import path.
- Import old legacy ZIP fixtures.
- Thumbnail capture produces valid RGBA PNG with transparent corners and opaque sphere surface.
- No UI overlays, text or viewport background appear in the thumbnail.
- Capture works after GL context recreation and does not corrupt the interactive preview.
- Low-memory or unsupported-FBO fallback exports without thumbnail and reports the reason.
- Verify on at least one lower-memory Android device and one recent device.

### Release gate
Do not mark the feature implemented until archive tests, Blender integration tests, Android unit tests, a real Blender 3.6 import, and Android device thumbnail capture have passed. Record exact commit, Blender version, Android device/API and test evidence in the feature index and changelog.

## 10. Suggested implementation phases

1. **Archive contract + fixtures:** finalize canonical manifest schema, canonical and legacy fixtures, secure reader.
2. **Blender add-on core:** multi-file selector, validation, preview/fallback, semantic pairing, standard Principled material creation.
3. **Image Titan adapter:** inspect actual node API and implement optional integration without changing the core reader.
4. **Android canonical writer:** update export choices, manifest generation, canonical map paths and backward-compatible import.
5. **Android sphere thumbnail:** off-screen GLES2 RGBA capture, transparent PNG packaging, resource/fallback handling.
6. **Cross-platform acceptance:** test rename invariance, package round-trip, legacy compatibility, thumbnails and Blender material output.
7. **Documentation/release:** update README, feature indexes, changelog, tests and build handoff with evidence.

## 11. Non-goals

- This is a material interchange package, not a full layered paint project format.
- Do not embed a .blend file, executable scripts, arbitrary plugins or external network resources.
- Do not require Blender to understand Android's private internal project/WIP JSON.
- Do not replace the PBR maps with the thumbnail.
- Do not claim Radiance HDRI support or true HDR lighting merely because an optional LDR panorama is packaged.
