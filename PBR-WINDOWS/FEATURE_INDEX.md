## Latest Windows CI evidence — 2026-12-13

[PBR-WINDOWS run #46](https://github.com/dvs-studio/seamless-cam/actions/runs/49054264515), commit `e98e36decba13489b364cd5a6d6cf143d50c3023`: restore, Debug/Release, preview JS syntax, **32/32 xUnit tests**, deterministic PBR smoke, PBR-WEB regression, self-contained publish, WPF `--startup-smoke`, ZIP packaging and artifact upload all passed. The added `GlobalUsings.cs` resolves the previous missing `System.IO` symbols.

This establishes **Windows CI build/test/startup-construction verified** for that commit, not visual/GPU or physical-device acceptance. Later PBR-WEB-only documentation commits do not modify the Windows app source. Sphere albedo, MatCap/HDRI compositing, manual 3-point lighting and hardware verification remain pending.


# PBR-WINDOWS feature and verification index

Updated: 2026-12-11. Source implementation, CI validation and manual Windows acceptance are separate statuses.

## Implemented in the Windows source
- Native WPF desktop shell (`App.xaml.cs`, `MainWindow.xaml`, `StartupDiagnostics.cs`) with explicit logged startup, `--startup-smoke` mode, and `IsInitialized`/control null guards on XAML event handlers so `InitializeComponent()` constructs cleanly.
- Functional **Appearance & 5-Theme System** (`Services/ThemeManager.cs`, `AppearanceWindow.xaml`, `AppearanceWindow.xaml.cs`, `{DynamicResource Studio*}` tokens in `App.xaml` & `MainWindow.xaml`): Graphite Studio (default), Midnight Blue, Emerald Material, Bronze Atelier, Porcelain Light, WCAG contrast-aware custom accent hex override, optional validated artwork skin (collapsed when disabled), and atomic `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\appearance.json` persistence without regenerating PBR maps.
- Five-map C# generation: Base Color, Normal, Height, Roughness and Metallic; Base Color Levels/HSL grading; preserved source input for data-map generation.
- Per-channel controls and 2D map preview, with local WebView2/WebGL2 material preview and POM.
- **Asset-backed MatCap & roughness-aware HDRI** (`Services/ImageSignatureValidator.cs`, `PreviewBridge.cs`, `Assets/Preview/preview.js`): separate local WPF file pickers for MatCap and equirectangular HDRI, signature/byte/dimension bounds, rotation/exposure/intensity controls, prefiltered angular-convolved equirectangular mip chain sampled via roughness-driven `textureLod`, GPU texture disposal on replace/clear, and Studio 3-point lighting fallback when no asset is loaded.
- Sphere, Cube and Plane preview geometry; Perspective and Orthographic modes; camera/FOV/UV controls.
- Canonical `.ssmat`/`.zip` five-map import/export (`Services/MaterialPackageCodec.cs`) with manifest, relative map paths, dimensions, SHA-256 checks, optional original source, legacy Android ZIP fallback (`Displacement.png` -> `height`), and symlink/traversal/compression-ratio security guards.
- Hardened `.ssproj.json` editable project persistence (`EditableProjectDocumentDto.ParseValidated`).
- Non-destructive BGRA edit layers, layer visibility/lock, alpha eraser, wrap-aware Clone Stamp, undo/redo and composite handoff.
- Four-corner perspective pins backed by homography rectification.
- Mirror Opposite Edges as a separate raster layer.
- Local camera and IP webcam snapshot/MJPEG capture window.
- Maintained xUnit suite (`tests/SeamlessStudio.Pbr.Windows.Tests/`) registered in `SeamlessStudio.Pbr.Windows.sln`.

## Automated evidence
- Historical run #22 passed restore, Debug/Release builds, bundled JS syntax checks, seven deterministic smoke checks, self-contained win-x64 publish, ZIP packaging and artifact upload (prior to the `--startup-smoke` and 2026-12-11 updates).
- On commit `d2f34364` (run #36), `--startup-smoke` exited with code `1`; source inspection identified the `ToolInspectRadio` `IsChecked="True"` early `EditTool_Changed` null-reference crash during `InitializeComponent()`.
- Local container checks verified `node --check` on `preview.js` & `capture.js` and XML well-formedness on all `.xaml`/`.csproj` files; `.NET 10` compilation, `dotnet test`, and `--startup-smoke` await the Windows CI runner.

## Pending CI & manual Windows acceptance
- Updated Windows CI run verifying Debug/Release builds, non-zero `dotnet test` xUnit pass count, `PbrMapGenerator.SmokeTests`, and `--startup-smoke` exit 0 with `STARTUP_SMOKE_PASS`.
- Interactive WPF launch on actual supported Windows 10/11 hardware and visible high-DPI window behaviour across all 5 themes.
- WebView2 Evergreen Runtime startup, local host mapping and fallback behaviour on a real user machine.
- WebGL2 shader compilation, MatCap & roughness-aware HDRI reflection fidelity, GPU driver compatibility and POM visual acceptance.
- Local camera permission/device switching and IP webcam hardware/network acceptance.
- Cross-platform Windows ↔ Android ↔ Blender `.ssmat`/`.zip` fixture verification.

## Primary code locations
- WPF startup/error handling: `App.xaml.cs`, `StartupDiagnostics.cs`.
- Main UI & Appearance: `MainWindow.xaml`, `MainWindow.xaml.cs`, `AppearanceWindow.xaml`, `AppearanceWindow.xaml.cs`, `Services/ThemeManager.cs`.
- State: `ViewModels/MainViewModel.cs`.
- Five maps & mirrored edges: `Services/PbrMapGenerator.cs`, `Services/MirroredEdgeBlender.cs`.
- Edit stack & pins: `Services/EditLayerEngine.cs`, `Services/PerspectivePinEngine.cs`.
- Validation & material packages: `Services/ImageSignatureValidator.cs`, `Services/MaterialPackageCodec.cs`.
- WebView2 bridge: `Models/PreviewMessage.cs`, `Services/PreviewBridge.cs`.
- WebGL2/POM/MatCap/HDRI: `Assets/Preview/preview.js`.
- Camera/IP capture: `CaptureWindow.xaml.cs`, `Assets/Preview/capture.js`.
- Windows xUnit suite & smoke harness: `tests/SeamlessStudio.Pbr.Windows.Tests/`, `tests/PbrMapGenerator.SmokeTests/Program.cs`.
- Windows CI workflow: `.github/workflows/pbr-windows-build.yml`.


## Renderer and hardware repair delta — 2026-12-13

| Item | Status | Required next evidence |
|---|---|---|
| Explicit `System.IO` import for the xUnit project | Source fix committed (`dc271fa4fabced79c17a2cac89d845caddd12b55`) | Windows Debug/Release and xUnit run after this commit |
| Sphere Base Color/albedo coverage | User-reported visual defect; repair pending | Full-sphere solid-colour, quadrant/checker, gradient and photographic texture test on actual WebView2/WebGL2 |
| MatCap/HDRI contribution strength and non-replacement composition | Requirement clarified; shader/UI repair and visual validation pending | Independent influence sliders; confirm albedo remains present at all strengths and roughness still modulates HDRI |
| Manual three-point lighting | Requirement specified; implementation pending | Auto/Manual toggle, Key/Fill/Rim selection, swipe-to-orbit selected light, per-light colour/intensity and reset |
| Local/USB and IP camera hardware | Source entry points exist; hardware acceptance pending | Physical built-in/USB camera and IP snapshot/MJPEG test matrix |
| WebView2 runtime and GPU | Pending physical Windows acceptance | Runtime present/missing, WebGL2 shader render, driver/context-loss/disposal checks |

The asset-backed MatCap/HDRI input paths and local/IP capture entry points are source claims only. Do not infer correct final shading, browser runtime, GPU compatibility or physical camera operation from source presence or a successful compile.
