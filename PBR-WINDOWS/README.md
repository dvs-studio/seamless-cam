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

- **Android / SEAMLESS-CAM:** External baseline CI run [#46770815229](https://github.com/dvs-studio/seamless-cam/actions/runs/46770815229) passed on `5e0f4174`. Subsequent local source (`test01`–`test48`) implements Edit Paint Layers, Layer Lock, Eraser, Clone Stamp, canonical `.ssmat`/`.zip` package unification, and off-screen GLES2 RGBA 360° sphere thumbnail capture (pending fresh Android CI & device checks).
- **PBR-WEB:** Rebuilt offline editor (`49` embedded icon masks in byte-identical `PBR-WEB/index.html` === `PBR-WEB/dist/Seamless-Studio-PBR.html`) with Edit Paint Layers, Layer Lock, Eraser, Clone Stamp, IndexedDB WIP persistence, `.ssmat` round-trip, and `12/12` passing Node unit tests (browser GPU acceptance pending).
- **PBR-WINDOWS / PC:** Independent .NET 10 WPF + WebView2 implementation now includes `Services/EditLayerEngine.cs` (BGRA32 layer stack, Lock guards, Eraser, wrap-aware Clone Stamp, `.ssproj.json` persistence, visible-composite PBR handoff), Perspective Pins, Edit H/V repeat, and calibrated POM (`preview.js` passes `node --check`; XAML/C# checked for XML & brace balance). Windows `.NET 10` MSBuild compilation and WebView2 runtime tests remain pending on a Windows host.
- **Blender Importer (`blender-addon/`):** Packaged `blender-addon/dist/seamless_studio_importer.zip` passing `6/6` Python unit tests for canonical `.ssmat`/`.zip` and legacy Android ZIP import (live Blender GUI check pending).

Shared feature specs: [docs/EDIT_LAYER_TOOLS_SPEC.md](../docs/EDIT_LAYER_TOOLS_SPEC.md) and [docs/SHARED_MATERIAL_FORMAT.md](../docs/SHARED_MATERIAL_FORMAT.md).
