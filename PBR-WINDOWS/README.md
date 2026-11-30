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