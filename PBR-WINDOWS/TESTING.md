## Launch smoke verification — 2026-12-11

The next Windows workflow now invokes the published `SeamlessStudio.Pbr.Windows.exe --startup-smoke`. This constructs the real WPF `MainWindow` and its XAML visual tree, then exits with code 0. It catches application startup and XAML-construction failures that a successful compile alone cannot catch. It deliberately does not claim that WebView2, WebGL2, GPU rendering, camera access or interactive window display passed.

The latest pre-smoke baseline, [run #22](https://github.com/dvs-studio/seamless-cam/actions/runs/48216052605), passed restore, Debug/Release compilation, JavaScript syntax, seven deterministic Windows algorithm checks, PBR-WEB regression, self-contained publishing, packaging and artifact upload. GUI launch verification is pending the next run containing the smoke step.

On a Windows machine, test the packaged ZIP after full extraction. Confirm the main window appears, then verify the renderer. If the native shell appears but the 3D viewport does not, install/check the Microsoft Edge WebView2 Evergreen Runtime. Inspect `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log` for the precise exception and runtime version.

## Verification update — 2026-12-09

Automated baseline run [#48212562453](https://github.com/dvs-studio/seamless-cam/actions/runs/48212562453) passed the .NET restore, Debug/Release builds, JavaScript syntax checks, six deterministic PBR smoke checks, self-contained x64 publish, ZIP packaging and artifact upload. The latest mirrored-edge desktop implementation adds another deterministic test; its result must be read from the subsequent Windows run.

Manual tests still required: Windows startup with WebView2 Evergreen Runtime; WPF layout and interactions; Windows camera permission and device switching; IP webcam still/MJPEG feeds; GPU/WebGL material response; package import/export in Windows, Android and Blender.


# PBR-WINDOWS testing

## Scaffold and WebView2 smoke tests
- Confirm WebView2 local origin is `https://seamless.local/` and external navigation is canceled.
- Confirm the page loads without CDN access.
- Open a PNG/JPEG/WebP/BMP/GIF/TIFF within 32 MiB and verify it displays on Sphere, Cube, and Plane.
- Try a renamed text file, invalid bytes, and a file over the bound; each must be rejected.
- Verify calibrated POM relief (`Low` / `Med` / `High`, depth `0..2`, midpoint `0.1..0.9`) visibly displaces textured surface lighting at depth > 0 and matches the flat baseline at depth 0.
- Verify Edit `Repeat H (U/X)` and `Repeat V (V/Y)` affect Edit preview only without altering `PbrUvTiling`.
- Verify Perspective Pins (`PinTL`..`PinBL`) align to `EditTileImage`, reject crossed/concave/collinear quads, and rectify valid quads with premultiplied alpha preserved.
- Verify Edit Paint Layers (`EditLayersList`): add/rename/duplicate/reorder/delete/visibility/lock, confirm locked layers block erase/clone/rename/delete/reorder, verify Eraser clears alpha only on the active unlocked layer, test Clone Stamp (`Active` vs `Visible Composite`, `Alt+Click`/`Pick Source`, and border wrap), test `Esc` cancellation + `Ctrl+Z`/`Ctrl+Y` undo/redo, save/reload `.ssproj.json`, and click `Use Composite in PBR`.
- Confirm no image bytes or paths are posted to an external host.

> Container note: `Assets/Preview/preview.js` syntax passes `node --check`, `App.xaml`/`MainWindow.xaml` pass XML parsing, and `.cs` files pass brace/paren checks. Full `.NET 10` WPF compilation and WebView2 runtime tests remain pending on a Windows/.NET 10 SDK host.
