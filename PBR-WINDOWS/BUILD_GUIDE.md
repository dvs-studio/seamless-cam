## Current runnable package and launch procedure — 2026-12-11

The latest recorded complete Windows artifact is from [Actions run #22](https://github.com/dvs-studio/seamless-cam/actions/runs/48216052605). Download the `SeamlessStudio-PBR-Windows-x64` artifact, extract the entire ZIP to a writable folder, then launch `SeamlessStudio.Pbr.Windows.exe`.

The package is self-contained for .NET 10. Install the Microsoft Edge WebView2 Evergreen Runtime separately; it hosts the embedded local WebGL2 viewport. Do not launch the executable from inside the ZIP or copy the EXE out of its publish folder.

The root `npm run dev` command starts only the informational repository-root Vite page. It is not the PBR-WINDOWS desktop app. The separate offline browser editor lives in `PBR-WEB/`.

The latest historical workflow passed build, deterministic tests, publish and ZIP packaging, but did not launch the GUI. The updated workflow now runs the published executable with `--startup-smoke` to construct the actual WPF MainWindow before packaging. This checks application/XAML startup, not interactive WebView2/WebGL2 rendering.

Startup log: `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log`.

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