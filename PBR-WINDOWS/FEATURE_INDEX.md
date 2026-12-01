# PBR-WINDOWS feature index

Status distinguishes checked-in source + JS syntax verification from Windows `.NET 10` MSBuild / WebView2 GPU execution (not available in the Linux container).

| Feature | Status | Entry point |
|---|---|---|
| Visible POM displacement preview (`Low` / `Med` / `High`, midpoint, depth `0..2`) | Implemented (shader syntax verified; pending Windows build) | `Assets/Preview/preview.js` (`parallaxOcclusionMap`) + `MainWindow.xaml` |
| Sphere / Cube / Plane meshes, Perspective / Orthographic projection, UV tiling `1..4` | Implemented (pending Windows build) | `Assets/Preview/preview.js` + `MainWindow.xaml.cs` |
| Independent Edit `Repeat H (U/X)` & `Repeat V (V/Y)` switches (`1..5`, preview-only) | Implemented (pending Windows build) | `ViewModels/MainViewModel.cs` + `MainWindow.xaml.cs` |
| Transparent PNG RGBA preservation & Checkerboard/Grey/Dark/Light backdrops | Implemented (pending Windows build) | `MainWindow.xaml.cs` (`DecodeBgraForEdit`, `BuildCheckerBrush`, `ExportTilePng_Click`) |
| Four-corner Perspective Pins homography validator & premultiplied-alpha rectifier | Implemented (pending Windows build) | `Services/PerspectivePinEngine.cs` + `MainWindow.xaml` (`PinCanvas`, `PinTL`..`PinBL`) |
| Multi-format magic-byte image open (PNG, JPEG, WebP, BMP, GIF, TIFF) | Implemented (pending Windows build) | `MainWindow.xaml.cs` (`DetectImageMime`) |

## Planned Edit-mode tools — 2026-12-02

- [ ] Layer stack: create, rename, duplicate, delete, reorder, visibility and lock/unlock.
- [ ] Eraser: alpha-aware brush operating only on the selected unlocked layer.
- [ ] Clone Stamp: source-point/offset sampling, adjustable brush, alpha preservation and seamless edge wrapping.
- [ ] Layer-aware undo/redo, persistence and canonical visible-layer composite handoff to PBR.
- [ ] Verify the Windows .NET 10 build and compare behaviour with Android fixtures.

See `../docs/EDIT_LAYER_TOOLS_SPEC.md`. These items are planned, not implemented.
