# Google AI Studio implementation prompt — PBR-WEB only

Act as a senior graphics engineer and offline-first web application architect. Continue the independent Seamless Studio PBR editor in `PBR-WEB/` only.

## Non-negotiable project boundary
Read `PBR-WEB/AGENTS.md`, `PROJECT_MAP.md`, `ARCHITECTURE.md`, `FEATURE_INDEX.md`, `CODE_BOOKMARKS.md`, `PBR_ENGINE.md`, `UI_UX_GUIDE.md`, `FILE_FORMATS.md`, `OFFLINE_COMPATIBILITY.md`, `SINGLE_FILE_BUILD.md`, `TESTING.md` and `SECURITY.md` first. Also read root `docs/PROJECT_BOUNDARIES.md`, `docs/CROSS_PLATFORM_PBR_SPEC.md`, `docs/SHARED_MATERIAL_FORMAT.md` and `docs/PBR_FEATURE_EXTRACTION.md`.

Do not modify Android `app/`, root Gradle files, PBR-WINDOWS, root `src/`, root `package.json` or any other project. Do not create a GitHub Actions workflow. This Web application is developed directly in PBR-WEB and must not be used as a runtime dependency by Windows.

## Product goal
Complete an independent offline PBR editor with a polished Material-inspired interface, local image processing and a real 3D material viewport. The final deliverable is one self-contained `PBR-WEB/dist/Seamless-Studio-PBR.html` that opens from `file://` without a server or internet connection. Keep editable source code in PBR-WEB.

## Technology constraints
- Plain HTML, CSS and JavaScript. Use WebGL2 for 3D preview and Canvas2D for pixel/map previews.
- No React build, CDN, npm runtime dependency, remote JS, remote CSS, external fonts, analytics, ads or telemetry.
- The only build helper should use Node built-ins to inline local CSS, JS and trusted SVG icons.
- Use classic inline scripts in final output. Do not rely on file-origin ES modules or fetch of sibling assets.
- Provide a useful 2D-only fallback if WebGL2 is missing.

## Required main workspace
- Top action bar: open source, save session/project, export selected map, themes and appearance.
- Dominant central 3D preview with geometry, camera, lighting and material settings.
- N-panel with five tabs: Base Color, Normal, Height, Roughness and Metallic.
- The selected tab has its own centred, aspect-fit 2D preview above that channel's controls.
- When tabs do not fit, horizontal scrolling keeps all accessible and the selected tab visible.
- Compact screens use a bottom controls drawer; wider windows use a right panel. Keep phone usability and keyboard operation.
- Include pixel dimensions, progress/stale status, reset, Fit, 1:1, and clear error/empty state.

## Extract exact Android control semantics
Read the PBR control groups in Android `PbrScreen.kt`, state update methods in `StudioViewModel.kt`, map generators under `processing/pbr/`, renderer `PbrMaterialRenderer.kt` and writer `MaterialExporter.kt`. The existing controls include:
- Base Color: hue, saturation, lightness, levels, gamma.
- Normal: strength, detail, smoothing, contrast, green inversion, OpenGL/DirectX convention, Sobel/Scharr operator.
- Height: scale, midpoint, contrast, brightness, levels, detail, smoothing and inversion.
- Roughness: base, contrast, fine/large variation, highlight adjustment, smoothing and inversion.
- Metallic: amount, mask strength, threshold, contrast and variation.

Implement channel features with the same meaning and recorded defaults. Do not copy Kotlin source. Port the formulas independently. The current starter generators are heuristic; replace them with documented algorithm ports and compare every map against Android fixtures before claiming parity.

## Renderer requirements
- Perspective default and Orthographic option; adjustable FOV in perspective mode.
- Cube, Sphere and Plane geometry, interactive orbit, zoom and reset.
- GGX/Fresnel-based base material preview with independent camera and preview settings.
- Studio lighting preset always available.
- MatCap uses a separate locally selected image and view-space normal lookup. It is a stylised view-dependent appearance mode, not HDRI.
- Equirectangular HDRI is a separate optional local environment mode. Aim for 2:1 lat-long image input and add exposure/rotation/intensity.
- Implement roughness-aware prefiltered environment mips/PMREM before calling HDRI physically based. Until then, label single-panorama lookups as preview-only.
- Switching camera, MatCap, HDRI or lighting must not regenerate map pixels.
- Handle WebGL2 context loss/restoration and dispose GPU textures and ImageBitmap resources.

## Five appearance themes
Graphite Studio (default), Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light. Define complete token sets for background, surface, elevated surface, borders, accent, secondary accent, text, muted text, warning and success. Add optional interface artwork on/off with opacity and custom accent controls. When artwork is off, use pure solid theme surfaces. Derive text on accent from luminance; do not assume white is always readable.

## Material document
Implement the versioned .ssmat ZIP package exactly against root `docs/SHARED_MATERIAL_FORMAT.md`: manifest, relative map paths, colour-space metadata, normal convention, checksums, preview state and optional MatCap/HDRI file. Reject traversal, absolute paths, duplicate entries, symlinks, huge expanded data, extreme compression ratios and invalid image dimensions. Unknown required major versions must fail clearly; preserve unknown optional metadata where possible.

## Edit history and recovery
Implement command-based undo/redo with grouped slider gestures and bounded memory. Keep preview-only changes out of map history. Implement safe autosave using explicit local browser storage when supported, but never rely on localStorage on file:// as the only save; provide explicit project/session download and recovery fallback. Preserve source dimensions/colour data and avoid multiple full-res copies.

## Quality gates
- Deterministic tests for each generator: tiny images, non-square images, alpha, gradients, wrapping, normal convention, high-frequency noise and large dimensions.
- Compare each generated map with Android fixtures. Record allowed pixel tolerance and algorithm version.
- Verify generated single HTML contains no unresolved build marker, external URL or missing local icon.
- Open the exact built HTML by double-clicking/file:// with network disabled.
- Test WebGL2 absent, context loss, multiple browsers, small phone width, tablet and desktop sizes.
- Update `FEATURE_INDEX.md`, `CODE_BOOKMARKS.md`, `CHANGELOG.md`, `TESTING.md`, `PBR_ENGINE.md` and all affected docs in this folder.

## Completion report
Report actual implemented features, parity tests, build result and file:// test result separately. Do not claim HDRI roughness prefiltering, .ssmat round-trip, undo/redo or Android parity until those exact features have been implemented and tested.