# PBR-WINDOWS build guide

## Supported toolchain
- Windows 10/11 x64.
- .NET 10 SDK/Desktop Runtime (WPF target net10.0-windows).
- Evergreen WebView2 Runtime.
- Visual Studio 2026 or VS Code with C# tooling (optional).

## Build
    dotnet restore SeamlessStudio.Pbr.Windows.sln
    dotnet build SeamlessStudio.Pbr.Windows.sln -c Release
    dotnet test SeamlessStudio.Pbr.Windows.sln -c Release

## Runtime
The WPF host probes WebView2 Runtime and WebGL2. Missing WebView2 or WebGL2 must produce a readable fallback panel rather than a crash. No internet connection is required for local preview assets after runtime is installed.

## CI
The root workflow is .github/workflows/pbr-windows-build.yml. It is manually dispatched and enable_build defaults false. GitHub Actions does not load nested PBR-WINDOWS/.github folders as workflows. The workflow restores, builds and tests only PBR-WINDOWS. It does not sign, release or publish automatically.

## Signing
Development builds are unsigned. Production signing is a separate manual owner-controlled release procedure using secured repository/environment secrets, never checked into source.