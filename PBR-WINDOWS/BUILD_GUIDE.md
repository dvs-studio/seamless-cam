# PBR-WINDOWS build guide

Updated: 2026-12-11.

## Supported toolchain
- Windows 10/11 x64.
- .NET 10 SDK/Desktop Runtime (WPF target `net10.0-windows`). Pinned SDK `10.0.404` in `global.json` with `latestPatch` roll-forward.
- Evergreen WebView2 Runtime (separate prerequisite for embedded WebGL2 viewport).
- Visual Studio 2026 or VS Code with C# tooling (optional).

## Build and test commands
    dotnet restore SeamlessStudio.Pbr.Windows.sln
    dotnet build SeamlessStudio.Pbr.Windows.sln -c Release --no-restore
    dotnet test tests/SeamlessStudio.Pbr.Windows.Tests/SeamlessStudio.Pbr.Windows.Tests.csproj -c Release --no-build
    dotnet run --project tests/PbrMapGenerator.SmokeTests/PbrMapGenerator.SmokeTests.csproj -c Release --no-build

## Publish self-contained x64 package & launch startup smoke
    dotnet publish src/SeamlessStudio.Pbr.Windows/SeamlessStudio.Pbr.Windows.csproj -c Release -r win-x64 --self-contained true -o artifacts/SeamlessStudio-PBR-Windows-x64
    ./artifacts/SeamlessStudio-PBR-Windows-x64/SeamlessStudio.Pbr.Windows.exe --startup-smoke

Startup diagnostics are written to `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log`.
Theme and appearance settings are saved atomically to `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\appearance.json`.

## Launch & product boundaries
- Extract the complete x64 ZIP to a writable folder before launching `SeamlessStudio.Pbr.Windows.exe`. Do not launch inside a ZIP viewer or move the `.exe` out of its folder.
- Root `npm run dev` starts only the informational repository-root Vite landing page, not `PBR-WINDOWS` or `PBR-WEB`.

## CI
The root workflow is `.github/workflows/pbr-windows-build.yml`, triggered automatically on pushes/PRs affecting `PBR-WINDOWS/**` or the workflow file, plus `workflow_dispatch`. It restores, builds Debug and Release, checks bundled preview JS (`node --check`), runs the `SeamlessStudio.Pbr.Windows.Tests` xUnit suite (failing if zero tests run), runs `PbrMapGenerator.SmokeTests`, runs `PBR-WEB` core tests, publishes self-contained `win-x64`, executes `--startup-smoke` and dumps `startup.log`, then uploads `SeamlessStudio-PBR-Windows-x64.zip`. It does not sign binaries or publish releases.

## Signing
Development builds are unsigned. Production signing is a separate manual owner-controlled release procedure using secured repository/environment secrets, never checked into source.