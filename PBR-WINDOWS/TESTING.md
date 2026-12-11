# PBR-WINDOWS testing and acceptance

## Automated checks
The root workflow .github/workflows/pbr-windows-build.yml runs on Windows and performs:
1. .NET 10 restore and Debug/Release WPF builds.
2. node --check for the two bundled preview scripts.
3. Seven deterministic checks through tests/PbrMapGenerator.SmokeTests/ for map generation and mirrored-edge behaviour.
4. Fourteen PBR-WEB Node core tests. These validate the separate web editor and must not be counted as Windows tests.
5. Self-contained x64 publish.
6. Published-EXE launch smoke using --startup-smoke. It constructs MainWindow and its XAML tree, requires exit code 0 and a STARTUP_SMOKE_PASS diagnostic marker, and has a 60-second timeout. Smoke failure must not open a modal message box.

The startup smoke does not display the window, trigger MainWindow.Loaded, initialize WebView2, compile WebGL2 shaders or exercise the GPU.

## Actual PC launch procedure
- Download the newest successful SeamlessStudio-PBR-Windows-x64 Actions artifact.
- Extract the complete ZIP to a writable folder; do not launch from inside the ZIP or copy the EXE away from supporting files.
- Launch SeamlessStudio.Pbr.Windows.exe.
- Read %LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log if the window or preview fails.
- Distinguish WPF construction/display errors from WebView2 preview initialization failure. Missing WebView2 should leave the native WPF shell open and affect the preview, not be assumed to cause whole-app failure.
- Record Windows edition/version/build, x64 architecture, WebView2 runtime version and GPU driver when reporting failure.

## Manual Windows acceptance matrix
- WPF shell visibly appears, can be moved/resized/minimised/restored/closed; native menus and file dialogs operate.
- With WebView2 Evergreen Runtime present, verify https://seamless.local/, local assets, WebGL2 shader compilation, status feedback and no CDN/network dependency.
- Run a controlled missing-WebView2 test; the WPF shell remains usable and the preview has a clear fallback message.
- Verify supported images, signature validation, size bounds, alpha handling and Sphere/Cube/Plane presentation.
- Verify Perspective/Orthographic projection, FOV, orbit/zoom/reset, UV repeat, POM and all five generated material maps.
- Verify edit-layer create/rename/duplicate/reorder/delete/visibility/lock, eraser, clone stamp, wrap edges, undo/redo, perspective pins and .ssproj.json persistence.
- Verify .ssmat import/export, malformed archive rejection, map hashes, normal convention and original-source retention.
- Test local camera permissions/device switching and IP webcam snapshot/MJPEG handling.
- Verify themes and Appearance only after those features are implemented; current Appearance_Click is a placeholder.
- Verify asset-backed MatCap and HDRI only after separate image loading and correct environment rendering are implemented; current shader modes reuse Base Color.
- Compare one material package Windows ↔ Android ↔ Blender and record actual schema/pixel compatibility.

## Coverage gaps
- PbrMapGenerator.SmokeTests is a deterministic console smoke harness, not a comprehensive .NET unit-test project.
- Add maintained tests for map generation, edit layers, pins/homography, JSON projects, image validation, archive codec, bridge validation and error paths; fail CI if zero tests are discovered.
- Camera/GPU/runtime and interactive window tests require real Windows desktop acceptance.
