## 2026-12-13 — Windows CI repair verified

- Added `PBR-WINDOWS/tests/SeamlessStudio.Pbr.Windows.Tests/GlobalUsings.cs` with an explicit global `System.IO` import after run #38 exposed missing `Path`, `Directory`, `File` and `InvalidDataException` names.
- Verified by [PBR-WINDOWS run #46](https://github.com/dvs-studio/seamless-cam/actions/runs/49054264515): Debug/Release passed, xUnit **32/32**, PBR algorithm smoke, PBR-WEB regression, self-contained publish, `STARTUP_SMOKE_PASS`, ZIP and artifact upload passed.
- Real interactive WebView2/WebGL2/GPU, Sphere albedo appearance and physical local/IP camera tests remain pending.

## 2026-12-11 (update 2) — P0 startup XAML fix, P3 5-theme Appearance, P2 MatCap/HDRI assets & P4 xUnit test suite

- **P0 startup XAML crash fix (`MainWindow.xaml.cs`, `StartupDiagnostics.cs`):** Diagnosed the `d2f34364` `--startup-smoke` exit code 1 failure (`ToolInspectRadio IsChecked="True"` firing `EditTool_Changed` before `ToolEraserRadio`/`ToolCloneRadio` were constructed during `InitializeComponent()`). Added `IsInitialized` + sibling control null guards to all `MainWindow.xaml.cs` event handlers, added `SyncInitialControlStates()`, removed duplicate menu state assignment, and exposed testable logging helpers in `StartupDiagnostics.cs`.
- **P3 functional Appearance & 5-Theme System (`Services/ThemeManager.cs`, `AppearanceWindow.xaml(.cs)`, `App.xaml`, `MainWindow.xaml`):** Replaced hardcoded `#151A20`/`StaticResource` brushes with `{DynamicResource Studio*}` tokens and theme-aware native control styles across dark and light presets (`Graphite Studio`, `Midnight Blue`, `Emerald Material`, `Bronze Atelier`, `Porcelain Light`), WCAG contrast-aware custom accent foregrounds, optional decorative artwork skin (collapsing cleanly when disabled), and atomic `appearance.json` persistence in LocalAppData without regenerating PBR maps.
- **P2 genuine MatCap & roughness-aware HDRI (`Services/ImageSignatureValidator.cs`, `Models/PreviewMessage.cs`, `Services/PreviewBridge.cs`, `Assets/Preview/preview.js`):** Replaced placeholder `baseTex` reuse in preview modes 1 & 2 with independent local WPF MatCap and equirectangular HDRI pickers, magic-signature/size validation, `Clear` controls, rotation/exposure/intensity sliders, prefiltered angular-convolved equirectangular mipmap generation & `textureLod` lookup in WebGL2, ACES tone mapping, Studio 3-point fallback when assets are absent, and `gl.deleteTexture` disposal on replace/clear.
- **P4 + Refactor (`Services/MaterialPackageCodec.cs`, `tests/SeamlessStudio.Pbr.Windows.Tests/`, `.github/workflows/pbr-windows-build.yml`):** Extracted `.ssmat`/`.zip` package writer and hardened reader (including legacy Android ZIP `Displacement.png -> height` fallback, symlink/compression-ratio/traversal/SHA-256 guards), hardened `.ssproj.json` parsing (`EditableProjectDocumentDto.ParseValidated`), added a 8-fixture xUnit test project (`Microsoft.NET.Test.Sdk` `18.13.0`, `xunit` `2.9.3`, `xunit.runner.visualstudio` `2.8.2`) registered in `SeamlessStudio.Pbr.Windows.sln`, and updated `.github/workflows/pbr-windows-build.yml` to run `dotnet test` and fail on zero tests.
- **Verification note:** `node --check` passed on `preview.js` & `capture.js` and all `.xaml`/`.csproj` files parsed cleanly; `.NET 10` build, xUnit execution, `--startup-smoke`, and Windows desktop WebView2/GPU runtime verification remain pending on a Windows CI runner / physical PC.

## 2026-12-11 — Desktop launch diagnostics and startup smoke

- Confirmed PBR-WINDOWS is a real .NET 10 WPF app, not a Hello World placeholder. The repository-root Vite page is an informational Android-project landing page; PBR-WEB and PBR-WINDOWS are independent products.
- Added explicit WPF startup handling and startup diagnostics in Local AppData, including OS/runtime/architecture, main-window construction, WebView2 runtime version, preview assets, renderer startup and exception details.
- Set a dedicated Local AppData WebView2 user-data folder so the desktop package does not depend on a writable install directory.
- Added `--startup-smoke` to instantiate the actual MainWindow/XAML tree and return a failing exit code on construction errors.
- Extended the automatic Windows workflow to run the published executable in startup-smoke mode before zipping it.
- Corrected AI Studio instructions that still described the retired manual-only `enable_build` workflow.
- Historical Windows run #22 passed build, tests, publish and packaging, but did not include the new startup smoke. The updated task remains pending its next CI result and manual Windows 10/11 + WebView2/GPU checks.

# PBR-WINDOWS changelog

## 2026-12-08 — Automatic Windows CI trigger
- Replaced the manual-only, boolean-gated workflow with automatic push and pull-request triggers scoped to PBR-WINDOWS/** and the workflow file; manual dispatch remains available.
- Removed the job condition that caused historical run #1 to be skipped without compiling.
- Added .NET environment reporting, Debug and Release builds, and test-project discovery. If no test project exists, CI emits a warning rather than implying tests passed.
- Updated the Windows README, build guide, feature index and implementation task to match the new CI behaviour.
- First automatic validation completed successfully on [run #10](https://github.com/dvs-studio/seamless-cam/actions/runs/47974387000), commit `603e70a3027219e4d85e47f5cee6301d6abdc02b`: SDK 10.0.404 selected, restore passed, Debug and Release builds passed with 0 warnings and 0 errors. The test step emitted the expected warning because no Windows test project exists yet.

## 2026-12-03 — Windows build audit and implementation task
- Confirmed that the standalone WPF/.NET 10 application scaffold and WebView2 preview assets exist.
- Investigated Windows Actions run [#1](https://github.com/dvs-studio/seamless-cam/actions/runs/47099970318): it was skipped because `enable_build` defaults to false and the job condition requires true. No Windows compilation or test result was produced.
- Confirmed the solution currently contains only the WPF app project; a dedicated automated test project is absent.
- Recorded the current product boundary: selected edit/preview features exist, while the complete five-map PBR pipeline and Windows `.ssmat` package workflow remain outstanding.
- Added `WINDOWS_BUILD_TASK.md` as the phased AI Studio implementation brief. The first milestone is an actual Windows build and a meaningful non-zero automated test suite.

## 2026-12-02 — Edit Layer Stack, Layer Lock, Eraser, Clone Stamp & `.ssproj.json` Project Persistence
- **`Services/EditLayerEngine.cs`:** Implemented pure-C# BGRA32 `EditLayerStack`, `EditLayer`, `EditBrushSettings`, `EditCanvasTool`, and `CloneSampleMode` with strict locked-layer guards (blocking rename, delete, reorder, erase, and clone until unlocked), premultiplied `FlattenVisible`, alpha-clearing `ApplyEraserStroke` with `wrapEdges`, `ApplyCloneStampStroke` with constant per-stroke source offset and `Active`/`Composite` sampling modes, and `EditableProjectDocumentDto` `.ssproj.json` persistence.
- **`ViewModels/MainViewModel.cs`, `MainWindow.xaml`, `MainWindow.xaml.cs`:** Added top toolbar `Undo`/`Redo`/`Save Project`/`Load Project`, Edit brush strip + pointer reticle `BrushOverlayCanvas`, scrollable layer stack with `EditLayerItemViewModel.DisplayTitle` (avoiding `Converter={x:Null}` binding issues), inline layer rename/visibility/lock/dup/reorder/delete (with accurate lock/unlock undo label polarity), brush controls, `Alt+Click` / `Pick Source` clone sampling, `Esc` stroke cancellation, `Ctrl+Z`/`Ctrl+Y` shortcuts, and `Use Composite in PBR` WebView2 handoff.
- **Verification note:** `App.xaml` and `MainWindow.xaml` passed XML parsing, `.cs` files passed brace/paren balance checking, and `Assets/Preview/preview.js` passed `node --check`. `.NET 10` (`net10.0-windows`) WPF compilation and WebView2 runtime testing remain pending on a Windows/.NET 10 SDK host.

## 2026-12-01 — POM relief, Geometry/Projection, Edit H/V Repeat, PNG Alpha & Perspective Pins
- **Calibrated POM & WebGL2 Preview (`Assets/Preview/preview.js`, `MainWindow.xaml`):** Added `Sphere`, `Cube`, and `Plane` meshes with UVs + tangent basis; `Perspective` and `Orthographic` projections; `UV 1×1..4×4` tiling; view-space MatCap lookup; CPU height/normal derivation; and adaptive `parallaxOcclusionMap()` (`Low` 6–12 / `Med` 10–20 / `High` 16–32 steps) with zero-relief bypass, midpoint, grazing clamp, shared displaced `fract(uv)`, and `MainWindow` controls.
- **Edit Tile & Transparent PNG Workflow (`MainWindow.xaml`, `MainWindow.xaml.cs`):** Added dedicated `Edit Tile & Perspective Pins` tab with independent `Repeat H (U/X)` / `Repeat V (V/Y)` switches decoupled from `PbrUvTiling`, Checkerboard/Grey/Dark/Light backdrop selector, RGBA BGRA32 decode + PNG export, and expanded `DetectImageMime` signatures (PNG, JPEG, WebP, BMP, GIF, TIFF).
- **Perspective Pins (`Services/PerspectivePinEngine.cs`, `MainWindow.xaml.cs`):** Implemented pure-C# convex/non-crossing quad validation (`ValidateQuad`), 8-DOF homography solver (`SolveHomography`), and premultiplied-alpha inverse BGRA32 rectifier (`RectifyBgra32`), wired to draggable `PinTL`..`PinBL` `Thumb` handles aligned to rendered `EditTileImage` bounds inside `PinCanvas`.
- **Verification note:** `Assets/Preview/preview.js` passed `node --check`. `.NET 10` (`net10.0-windows`) WPF compilation and WebView2 execution remain pending on a Windows/.NET 10 SDK host.

## 2026-12-01 — Displacement and Edit preview requirements documented
- Added shared specification for visible POM relief, independent Edit U/V repeat, transparent PNG tiles and four-corner Perspective Pins.
- Updated Windows agent boundary, feature index, bookmarks and renderer notes.

## 2026-12-09 — Mirrored-edge editing and source-preserving materials
- Added a non-destructive Mirror Opposite Edges Edit layer to Windows with source inset, fade distance, opacity and softness controls.
- Added a packed-pixel mirrored-edge processor with premultiplied-alpha blending and exact opposing-border matching; the Windows smoke suite now includes its invariants.
- Canonical `.ssmat` now includes the ungraded original source when available and stores lowercase normal convention values and full channel settings.
- The current Windows change awaits its own CI result; previous packaged baseline is run #48212562453.

