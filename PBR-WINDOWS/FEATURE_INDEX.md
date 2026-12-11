# PBR-WINDOWS feature and verification index

Updated: 2026-12-11. Source implementation, CI validation and manual Windows acceptance are separate statuses.

## Implemented in the Windows source
- Native WPF desktop shell and main material-editing window.
- Five-map C# generation: Base Color, Normal, Height, Roughness and Metallic; Base Color Levels/HSL grading; preserved source input for data-map generation.
- Per-channel controls and 2D map preview, with local WebView2/WebGL2 material preview and POM.
- Sphere, Cube and Plane preview geometry; Perspective and Orthographic modes; camera/FOV/UV controls.
- .ssmat/.zip five-map import/export with manifest, relative map paths, dimensions, SHA-256 checks and optional original source.
- .ssproj.json editable project persistence.
- Non-destructive BGRA edit layers, layer visibility/lock, alpha eraser, wrap-aware Clone Stamp, undo/redo and composite handoff.
- Four-corner perspective pins backed by homography rectification.
- Mirror Opposite Edges as a separate raster layer.
- Local camera and IP webcam snapshot/MJPEG capture window.
- Startup diagnostics in %LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log; explicit WPF startup and fatal-error handling.

## Automated evidence
- Run #22 passed restore, Debug/Release builds, bundled JavaScript syntax checks, seven deterministic Windows algorithm smoke checks, fourteen separate PBR-WEB core tests, self-contained win-x64 publish, ZIP packaging and artifact upload.
- The 2026-12-11 workflow revision adds a published-EXE --startup-smoke. The first completed workflow result containing this step must be checked before marking WPF/XAML construction CI-verified. The smoke does not display the window or validate WebView2/WebGL2/GPU.
- The seven Windows console smoke checks are not a comprehensive unit-test suite. The fourteen PBR-WEB tests belong to another product.

## Not yet accepted or not fully implemented
- Interactive WPF launch on actual supported Windows hardware and visible-window behaviour.
- WebView2 Evergreen Runtime startup, local host mapping and fallback behaviour on a real user machine.
- WebGL2 shader compilation, GPU rendering quality, driver compatibility and POM visual acceptance.
- Local camera permission/device switching and IP webcam hardware/network acceptance.
- Windows .ssmat import/export tests and cross-platform Windows ↔ Android ↔ Blender fixtures.
- Comprehensive Windows .NET tests for edit layers, perspective pins, project serialization, archive import/export and validation.
- Appearance is not a working theme switcher: Appearance_Click currently displays an informational message. Implement the five documented palettes and persistence.
- MatCap/HDRI are preliminary shader modes, not true independent environment inputs: current preview.js reuses Base Color for both. Add separate local assets and roughness-aware HDRI prefiltering before marking complete.

## Primary code locations
- WPF startup/error handling: App.xaml.cs, StartupDiagnostics.cs.
- Main UI: MainWindow.xaml and MainWindow.xaml.cs.
- State: ViewModels/MainViewModel.cs.
- Five maps: Services/PbrMapGenerator.cs.
- Edit stack: Services/EditLayerEngine.cs.
- Mirror edges: Services/MirroredEdgeBlender.cs.
- Perspective pins: Services/PerspectivePinEngine.cs.
- WebView2 bridge: Models/PreviewMessage.cs and Services/PreviewBridge.cs.
- WebGL2/POM/MatCap/HDRI: Assets/Preview/preview.js.
- Camera/IP capture: CaptureWindow.xaml.cs and Assets/Preview/capture.js.
- Deterministic Windows smoke harness: tests/PbrMapGenerator.SmokeTests/Program.cs.
- Published-EXE startup smoke: .github/workflows/pbr-windows-build.yml.
