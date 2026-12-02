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
