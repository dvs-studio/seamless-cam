# Seamless Studio — SEAMLESS-CAM

## Android build status — 2026-12-01

The original TopWorkspaceBar parser error from runs #56–#58 has been corrected. Run #59 then failed during dependency resolution due to Maven Central HTTP 429. A bounded CI retry policy was added; Run #60 passed dependency resolution and reached Kotlin unit-test compilation, exposing three stale test API calls in SeamlessStudioTestSuite.kt: two unsupported seed arguments to HeightMapGenerator.generate and one call to nonexistent SeamBlender.blend instead of blendSeams. Those test call sites have now been corrected. A fresh full CI run is still required; compilation, tests, lint and APK/AAB packaging are not yet confirmed green.

See docs/BUILD_DIAGNOSTICS.md for run-by-run evidence.

## PBR-WEB

The Web editor remains an incomplete starter. Its source-audited rebuild plan, Nano Banana 2.1 icon catalogue and standalone root-index build contract are in PBR-WEB/COMPLETION_AUDIT_AND_REBUILD_PLAN.md, PBR-WEB/ICON_GENERATION_SPEC.md and PBR-WEB/AGENTS.md.


## Current cross-platform status — 2026-12-02

- **Android / SEAMLESS-CAM:** The latest Android CI run [#46770815229](https://github.com/dvs-studio/seamless-cam/actions/runs/46770815229) passed on commit `5e0f4174`, including the Android build/test job and signing checks. This is CI verification, not a substitute for physical-device validation. The current Edit workspace includes crop/transform, H/V repeat preview, perspective pins, alpha-aware processing and undo/redo, but does not yet have a paint-layer stack, eraser or clone stamp.
- **PBR-WEB:** The offline editor has the Edit/PBR workspaces, map generation, undo/redo, `.ssmat` ZIP round-trip and local import controls. The latest sphere orientation and MatCap/HDRI picker changes are source-checked; desktop/Android browser GPU acceptance remains pending. The standalone icon-packaging caveat in the PBR-WEB README remains open.
- **PBR-WINDOWS / PC:** This is an independent .NET 10 WPF + WebView2 desktop implementation. The checked-in scaffold and feature source are not yet verified by a Windows .NET build or GPU runtime test. Its manual build workflow remains opt-in.
- **Interchange:** `.ssmat` is the shared target contract. Android's current material ZIP is still the legacy `material-settings.json` + map-entry package and needs migration/conversion before it can be called `.ssmat`.

The planned Edit-mode paint-layer tools (clone stamp, eraser and layer locking) are tracked in [docs/EDIT_LAYER_TOOLS_SPEC.md](docs/EDIT_LAYER_TOOLS_SPEC.md).


## Shared material package and Blender importer — 2026-12-02

- `.ssmat` and `.zip` are being standardized as the same ZIP package with one canonical manifest/layout. The extension is not a format discriminator; valid packages must remain importable after renaming.
- Android currently exports a legacy ZIP with root-level Albedo, Normal, Displacement, Roughness and Metallic maps plus optional `material-settings.json`, original source and tiled preview. This is not yet the canonical `.ssmat` layout.
- Planned Android export choices: branded `.ssmat` and standard `.zip`, both written by the same canonical package writer.
- Planned Android thumbnail: transparent PNG of the actual 360° PBR sphere, rendered off-screen from the current GL preview. Thumbnail failure must not block package export.
- Planned Blender add-on: one selector for both extensions, canonical and legacy archive readers, semantic map pairing, batch import, generic thumbnail fallback and Principled BSDF material creation, with optional Image Titan integration after its real node API is inspected.

Implementation brief: [docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md](docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md). Shared archive contract: [docs/SHARED_MATERIAL_FORMAT.md](docs/SHARED_MATERIAL_FORMAT.md). These are planned tasks, not completed features.
