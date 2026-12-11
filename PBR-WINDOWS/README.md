## Current launch verification — 2026-12-11

- The latest recorded Windows workflow is [run #22](https://github.com/dvs-studio/seamless-cam/actions/runs/48216052605), commit `fb087c78f9a9277150b68544fefa3d1a76f1c801`. Restore, Debug/Release builds, preview JavaScript syntax checks, PBR smoke checks, PBR-WEB regression tests, self-contained publish, ZIP packaging and artifact upload passed.
- The resulting `SeamlessStudio-PBR-Windows-x64` artifact is available until 2027-01-08. This run did not yet execute the packaged desktop GUI; the new `--startup-smoke` task added by the current change verifies WPF application startup and MainWindow XAML construction in the next run.
- The package must be extracted in full. .NET 10 is self-contained; Microsoft Edge WebView2 Evergreen Runtime is a separate prerequisite for the embedded viewport.
- The app now writes startup and WebView2 diagnostics to `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log`.

## Implementation status — 2026-12-09

The Windows desktop app has moved beyond the scaffold described in the historical audit below. Current source includes a five-map PBR generator (Base Color, Normal, Height, Roughness and Metallic); non-destructive Levels/HSL Base Color grading; dedicated channel controls and 2D previews; a WebGL2 material preview using the generated channels with GGX-style lighting; canonical `.ssmat`/`.zip` import/export; and a File-menu-only camera capture surface for Windows/attached cameras or IP webcam snapshot/MJPEG URLs.

The Edit workspace now includes **Mirror Opposite Edges** as a separate raster layer. It exposes opposite-source inset, bleed/fade distance, opacity and softness. It does not replace the original edit layers. Source pixels are retained separately in material packages so Base Color grading does not destroy the source used by data-map generation.

Windows package baseline: [Actions run #22](https://github.com/dvs-studio/seamless-cam/actions/runs/48216052605) produced the self-contained `SeamlessStudio-PBR-Windows-x64` ZIP (~65.6 MB; 30-day artifact retention). Its smoke coverage predates the published-EXE startup step; check the newest completed run.

Manual verification still required on Windows hardware: WebView2/WebGL2 runtime, local camera permissions and device switching, IP webcam stream compatibility, visual GPU material quality, and `.ssmat` cross-platform round trips. WebView2 Evergreen Runtime is a separate Windows prerequisite.


# PBR-WINDOWS — Seamless Studio native PBR editor

A separately developed Windows desktop application built with C#/.NET 10 WPF. WPF owns the desktop experience; a bundled local WebView2/WebGL2 viewport provides the first GPU preview backend.

## Historical status — 2026-12-03 (superseded)

The paragraph below records the earlier scaffold state and is retained only as project history. Current implementation and verification status are described above and in FEATURE_INDEX.md.

The standalone solution and WPF application project exist. Current source includes local image opening, WebView2 preview, Sphere/Cube/Plane preview, POM relief preview, Edit tile repeat, Perspective Pins, raster layers, lock, eraser, clone stamp, undo/redo and `.ssproj.json` project persistence.

The complete five-map generation pipeline (Base Color, Normal, Height, Roughness and Metallic), Windows `.ssmat` package import/export, and full Windows runtime acceptance are still outstanding. The current preview derives simplified Height/Normal textures from the source image; it is not the production PBR generator pipeline.

### Windows CI audit

The historical Windows workflow run [#1](https://github.com/dvs-studio/seamless-cam/actions/runs/47099970318) was **skipped**, not failed: the old workflow was manual-only, `enable_build` defaulted to `false`, and its job condition required that input to be true. The workflow has since been changed to run automatically on pushes and pull requests that change `PBR-WINDOWS/**` or the workflow file itself. Manual dispatch remains available. The updated workflow passed on [run #10](https://github.com/dvs-studio/seamless-cam/actions/runs/47974387000), commit `603e70a3027219e4d85e47f5cee6301d6abdc02b`: .NET SDK 10.0.404 restore succeeded and both Debug and Release builds completed with 0 warnings and 0 errors. The test step emitted a warning because no Windows test project exists yet. This verifies compilation only, not desktop UI, WebView2 or GPU runtime behaviour.

The solution contains the WPF app plus a deterministic console smoke harness at tests/PbrMapGenerator.SmokeTests/. A comprehensive Windows unit-test project is still required. See WINDOWS_BUILD_TASK.md for the active plan.

## Build

Running the published self-contained x64 ZIP does not require a separately installed .NET 10 runtime. The embedded viewport requires Microsoft Edge WebView2 Evergreen Runtime. Source builds require pinned .NET 10 SDK 10.0.404. Check Microsoft's current .NET 10 Windows support table before targeting Windows 10 editions.

    dotnet restore PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln
    dotnet build PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln -c Release
    dotnet test PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln -c Release

Run the WPF project from Visual Studio or dotnet run --project PBR-WINDOWS/src/SeamlessStudio.Pbr.Windows/SeamlessStudio.Pbr.Windows.csproj.

## Rendering

The initial rendering strategy is WebView2 hosting product-local WebGL2 preview assets. It avoids requiring separate D3D9/OpenGL interop for the initial version while keeping a native WPF interface. Check actual WebGL2 support at runtime and expose a fallback. The design leaves room for native D3D11 or OpenGL2 renderer backends later, behind the same preview contract.

MatCap and equirectangular HDRI are separate preview modes. HDRI needs roughness-aware prefiltering for physically useful glossy reflections; a single panorama lookup is preliminary only.

## Workflow

The workflow is stored at repository-root .github/workflows/pbr-windows-build.yml. It runs on relevant pushes and pull requests and manual dispatch. It builds, executes deterministic checks and the published-EXE --startup-smoke, then uploads a validation artifact; it does not create a signed release or installer.

## Cross-platform context — 2026-12-03

- **Android / SEAMLESS-CAM:** Android has its own Gradle workflow and implementation. Do not use Android CI as evidence of a Windows build.
- **PBR-WEB:** The offline web editor is a separate product with its own tests and packaging. Do not copy its executable source into this application.
- **PBR-WINDOWS / PC:** This WPF/WebView2 scaffold requires its first actual Windows CI build, a real test project, and later PBR/material-format implementation. See [WINDOWS_BUILD_TASK.md](WINDOWS_BUILD_TASK.md).
- **Blender Importer:** The independent add-on has its own archive/importer test and runtime gates.

Shared feature specs: [docs/EDIT_LAYER_TOOLS_SPEC.md](../docs/EDIT_LAYER_TOOLS_SPEC.md) and [docs/SHARED_MATERIAL_FORMAT.md](../docs/SHARED_MATERIAL_FORMAT.md).
