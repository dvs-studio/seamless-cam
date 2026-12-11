# PBR-WINDOWS testing and acceptance

Updated: 2026-12-11.

## Automated checks (`.github/workflows/pbr-windows-build.yml`)
When executed on a Windows `.NET 10` runner, CI runs:
1. `.NET 10` restore and Debug/Release WPF builds across `SeamlessStudio.Pbr.Windows.sln`.
2. `node --check` for `Assets/Preview/preview.js` and `Assets/Preview/capture.js`.
3. `dotnet test tests/SeamlessStudio.Pbr.Windows.Tests/SeamlessStudio.Pbr.Windows.Tests.csproj` with TRX result verification requiring non-zero executed tests and zero failures across:
   - `PbrMapGeneratorTests` (five-map buffers, immutable source, Base Color grading isolation, OpenGL/DirectX mirror, metallic bounds, invalid dimensions)
   - `MirroredEdgeBlenderTests` (zero-opacity no-op, opposing border equality, center preservation, premultiplied alpha bounds)
   - `EditLayerEngineTests` (layer CRUD, lock guards, wrapped Eraser & Clone Stamp strokes, compositing, `.ssproj.json` validation & corruption rejection)
   - `PerspectivePinEngineTests` (quad validation, homography accuracy, transparentOutside resampling)
   - `MaterialPackageCodecTests` (canonical `.ssmat`/`.zip` round-trip, legacy Android ZIP `Displacement.png -> height`, traversal/duplicate/symlink/SHA-256 tamper/version/dimension-mismatch rejection)
   - `ImageSignatureValidatorTests` (magic bytes, extension mismatch, 32 MiB byte cap, 8192px/16MP bounds)
   - `ThemeManagerAndBridgeTests` (5 presets, WCAG contrast foreground selection, atomic `appearance.json`, `PreviewBridge` allow-list incl. `setEnvironment` & `setTheme`)
   - `StartupDiagnosticsTests` (data root resolution, stage logging, exception serialization)
4. Seven deterministic console checks in `tests/PbrMapGenerator.SmokeTests/`.
5. Fourteen separate `PBR-WEB` Node core tests (validate `PBR-WEB/` only; not counted as Windows tests).
6. Self-contained `win-x64` publish + `--startup-smoke` (constructs `MainWindow` and XAML tree within 60 seconds, requires exit code 0 and `STARTUP_SMOKE_PASS` in `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log` without showing modal dialogs), plus unconditional `startup.log` dump.

Note: `--startup-smoke` verifies `MainWindow` construction and XAML parsing; it does not call `Show()`, trigger `MainWindow.Loaded`, initialize WebView2, or exercise GPU shaders.

## Actual PC launch procedure
- Download the newest successful `SeamlessStudio-PBR-Windows-x64` Actions artifact after the 2026-12-11 fixes pass CI.
- Extract the complete ZIP to a writable folder; do not launch from inside the ZIP or copy only the EXE.
- Launch `SeamlessStudio.Pbr.Windows.exe`.
- Read `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log` if the window or preview fails.
- Record Windows edition/version/build, x64 architecture, WebView2 runtime version and GPU driver when reporting issues.

## Manual Windows acceptance matrix (pending physical Windows 10/11 + GPU testing)
- WPF shell visibly appears, moves/resizes/minimizes/restores/closes; native menus and file dialogs operate at 100%–200% DPI.
- Switch all 5 themes (`Graphite Studio`, `Midnight Blue`, `Emerald Material`, `Bronze Atelier`, `Porcelain Light`), custom accent colors, and artwork skin visibility/opacity without triggering PBR map regeneration.
- With WebView2 Evergreen Runtime present, verify `https://seamless.local/`, WebGL2 shader compilation, POM, Sphere/Cube/Plane, and zero network requests.
- Run a controlled missing-WebView2 test confirming the WPF shell remains usable with clear fallback messaging.
- Verify asset-backed MatCap and equirectangular HDRI pickers, Clear fallback to Studio lighting, Y-rotation, exposure/intensity sliders, roughness-aware glossy-vs-rough reflections on roughness maps, and GPU memory stability when replacing textures.
- Verify edit tools, `.ssproj.json` reload, canonical `.ssmat`/`.zip` round-trip, legacy Android ZIP import, and Windows ↔ Android ↔ Blender fixture exchange.
- Test local camera permissions/device switching and IP webcam snapshot/MJPEG handling.
