## Current launch & feature status — 2026-12-11

- **Source implemented (2026-12-11 P0–P4 update):**
  - Fixed the P0 `InitializeComponent()` `ToolInspectRadio` null-reference crash that caused `--startup-smoke` exit code 1 on commit `d2f34364`.
  - Replaced the Appearance placeholder with a full 5-theme desktop switcher (`Graphite Studio`, `Midnight Blue`, `Emerald Material`, `Bronze Atelier`, `Porcelain Light`), WCAG contrast-aware custom accent colors, optional collapsible artwork skin, and atomic `appearance.json` persistence without regenerating PBR maps.
  - Replaced preliminary `baseTex` reuse in MatCap and HDRI modes with real local asset pickers, Studio fallback when unloaded, rotation/exposure/intensity controls, roughness-aware prefiltered equirectangular mipmaps, and GPU texture disposal.
  - Extracted `MaterialPackageCodec.cs` (with legacy Android ZIP fallback and symlink/traversal/compression guards) and `ImageSignatureValidator.cs`, and added a comprehensive xUnit test suite at `tests/SeamlessStudio.Pbr.Windows.Tests/` enforced in `.github/workflows/pbr-windows-build.yml`.
- **Verification status:** Bundled preview scripts (`preview.js`, `capture.js`) pass `node --check` and XAML/CSPROJ files parse cleanly; `.NET 10` compilation, `xUnit` execution, `--startup-smoke` (`STARTUP_SMOKE_PASS`), WebView2 Evergreen Runtime, WebGL2 GPU rendering, and manual Windows 10/11 desktop acceptance await the Windows CI runner and physical Windows testing.
- Historical baseline before these updates: [run #22](https://github.com/dvs-studio/seamless-cam/actions/runs/48216052605) produced `SeamlessStudio-PBR-Windows-x64`; the 2026-12-11 `--startup-smoke` failure on commit `d2f34364` is targeted by the `InitializeComponent()` guard fix above.
- **Prerequisites & boundaries:** Extract the full x64 artifact ZIP to a writable folder; .NET 10 is self-contained while Microsoft Edge WebView2 Evergreen Runtime is a separate Windows prerequisite. Startup diagnostics log to `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log`. Root `npm run dev` launches only the informational Android-project page, not `PBR-WINDOWS` or `PBR-WEB`.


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
