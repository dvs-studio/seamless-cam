# PBR-WINDOWS — Seamless Studio native PBR editor

A separately developed Windows desktop application built with C#/.NET 10 WPF. WPF owns the desktop experience; a bundled local WebView2/WebGL2 viewport provides the first GPU preview backend.

## Build
Requirements: Windows 10/11 with .NET 10 Desktop Runtime/SDK and WebView2 Runtime.

    dotnet restore PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln
    dotnet build PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln -c Release
    dotnet test PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln -c Release

Run the WPF project from Visual Studio or dotnet run --project PBR-WINDOWS/src/SeamlessStudio.Pbr.Windows/SeamlessStudio.Pbr.Windows.csproj.

## Rendering
The initial rendering strategy is WebView2 hosting product-local WebGL2 preview assets. It avoids requiring separate D3D9/OpenGL interop for the initial version while keeping a native WPF interface. Check actual WebGL2 support at runtime and expose a fallback. The design leaves room for native D3D11 or OpenGL2 renderer backends later, behind the same preview contract.

MatCap and equirectangular HDRI are separate preview modes. HDRI needs roughness-aware prefiltering for physically useful glossy reflections; a single panorama lookup is preliminary only.

## Scope status
This is a new independent Windows scaffold, not a feature-complete PBR port. Keep implementation status in FEATURE_INDEX.md honest. Compare map output with Android fixtures before claiming parity.

## Workflow
The manual-only workflow is stored at repository-root .github/workflows/pbr-windows-build.yml because GitHub Actions does not load nested project workflow directories. Its enable_build input defaults false. No push/PR/release automation is enabled.

## Current cross-platform status — 2026-12-02

- **Android / SEAMLESS-CAM:** The latest Android CI run [#46770815229](https://github.com/dvs-studio/seamless-cam/actions/runs/46770815229) passed on commit `5e0f4174`, including the Android build/test job and signing checks. This is CI verification, not a substitute for physical-device validation. The current Edit workspace includes crop/transform, H/V repeat preview, perspective pins, alpha-aware processing and undo/redo, but does not yet have a paint-layer stack, eraser or clone stamp.
- **PBR-WEB:** The offline editor has the Edit/PBR workspaces, map generation, undo/redo, `.ssmat` ZIP round-trip and local import controls. The latest sphere orientation and MatCap/HDRI picker changes are source-checked; desktop/Android browser GPU acceptance remains pending. The standalone icon-packaging caveat in the PBR-WEB README remains open.
- **PBR-WINDOWS / PC:** This is an independent .NET 10 WPF + WebView2 desktop implementation. The checked-in scaffold and feature source are not yet verified by a Windows .NET build or GPU runtime test. Its manual build workflow remains opt-in.
- **Interchange:** `.ssmat` is the shared target contract. Android's current material ZIP is still the legacy `material-settings.json` + map-entry package and needs migration/conversion before it can be called `.ssmat`.

The planned Edit-mode paint-layer tools (clone stamp, eraser and layer locking) are tracked in [docs/EDIT_LAYER_TOOLS_SPEC.md](docs/EDIT_LAYER_TOOLS_SPEC.md).
