## Current runnable package — 2026-12-09

The Windows workflow publishes a self-contained `win-x64` ZIP named `SeamlessStudio-PBR-Windows-x64`. Extract the ZIP and launch `SeamlessStudio.Pbr.Windows.exe`. The app includes the .NET runtime; install the Microsoft Edge WebView2 Evergreen Runtime separately.

The baseline package is available from [Actions run #48212562453](https://github.com/dvs-studio/seamless-cam/actions/runs/48212562453). That run predates the latest mirrored-edge Windows changes. The next successful run should be used for the current package.

The workflow performs .NET restore, Debug/Release builds, JavaScript syntax checks, deterministic PBR smoke checks, self-contained publish, ZIP packaging and Actions artifact upload (30-day retention).


# PBR-WINDOWS build guide

## Supported toolchain
- Windows 10/11 x64.
- .NET 10 SDK/Desktop Runtime (WPF target net10.0-windows). The project pins SDK `10.0.404` in `global.json` with `latestPatch` roll-forward.
- Evergreen WebView2 Runtime.
- Visual Studio 2026 or VS Code with C# tooling (optional).

## Build
    dotnet restore SeamlessStudio.Pbr.Windows.sln
    dotnet build SeamlessStudio.Pbr.Windows.sln -c Release
    dotnet test SeamlessStudio.Pbr.Windows.sln -c Release

## Runtime
The WPF host probes WebView2 Runtime and WebGL2. Missing WebView2 or WebGL2 must produce a readable fallback panel rather than a crash. No internet connection is required for local preview assets after runtime is installed.

## CI
The root workflow is `.github/workflows/pbr-windows-build.yml`. GitHub Actions does not load nested `PBR-WINDOWS/.github` folders as workflows. The workflow runs automatically on pushes and pull requests that change `PBR-WINDOWS/**` or the workflow file, and it remains manually dispatchable. It restores and builds the WPF solution in Debug and Release. It runs automated tests when a test project exists; until then it emits a warning rather than claiming test coverage. It does not sign binaries or publish releases.

## Signing
Development builds are unsigned. Production signing is a separate manual owner-controlled release procedure using secured repository/environment secrets, never checked into source.