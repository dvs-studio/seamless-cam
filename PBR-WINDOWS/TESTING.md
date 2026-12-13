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


## 2026-12-13 renderer and device acceptance additions

### Sphere material colour
- Load a solid saturated Base Color; every visible part of Sphere must show that colour under neutral lighting.
- Load a 2×2 quadrant/checker pattern and a vertical gradient; verify both hemispheres, top/bottom poles and the UV seam while orbiting.
- Load a photographic albedo and compare Sphere with Cube and Plane. Most of the sphere must not fall back to grayscale.
- Repeat with Normal, Roughness and Metallic maps enabled to ensure they shade the albedo rather than replace it.

### Environment contribution and Studio lights
- Verify MatCap and HDRI never replace Base Color. Move each independent Influence slider from 0% to 100%; at 0% the preview must return to material + Studio lighting.
- Verify HDRI exposure, rotation and roughness-aware reflection independently from HDRI Influence.
- Toggle Auto/Manual three-point lighting; select Key, Fill and Rim; swipe/drag each selected light around the model. Confirm the camera does not orbit during light drag and does orbit normally when no light is selected.
- Change each light's colour and intensity; reset to defaults. Confirm no material maps change.

### Physical camera and WebView2/GPU
- Pending on real Windows 10/11 hardware: built-in camera, external USB/UVC camera, permission denied, unavailable/busy camera, device switching, unplug/replug, close/reopen and resource cleanup.
- Pending: IP webcam snapshot and MJPEG endpoints, invalid address, disconnect/reconnect, authentication/error feedback.
- Pending: WebView2 Evergreen present/missing, visible 3D viewport, WebGL2 shader output, GPU driver, resize, context loss/restore and repeated texture replacement/disposal.
- Record device, OS, driver, WebView2 version and GPU. Do not mark these as passed by CI compile or `--startup-smoke`.
