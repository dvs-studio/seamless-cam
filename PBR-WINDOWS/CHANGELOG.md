# PBR-WINDOWS changelog

## 2026-12-01 — POM relief, Geometry/Projection, Edit H/V Repeat, PNG Alpha & Perspective Pins
- **Calibrated POM & WebGL2 Preview (`Assets/Preview/preview.js`, `MainWindow.xaml`):** Added `Sphere`, `Cube`, and `Plane` meshes with UVs + tangent basis; `Perspective` and `Orthographic` projections; `UV 1×1..4×4` tiling; view-space MatCap lookup; CPU height/normal derivation; and adaptive `parallaxOcclusionMap()` (`Low` 6–12 / `Med` 10–20 / `High` 16–32 steps) with zero-relief bypass, midpoint, grazing clamp, shared displaced `fract(uv)`, and `MainWindow` controls.
- **Edit Tile & Transparent PNG Workflow (`MainWindow.xaml`, `MainWindow.xaml.cs`, `ViewModels/MainViewModel.cs`):** Added dedicated `Edit Tile & Perspective Pins` tab with independent `Repeat H (U/X)` / `Repeat V (V/Y)` switches decoupled from `PbrUvTiling`, Checkerboard/Grey/Dark/Light backdrop selector, RGBA BGRA32 decode + PNG export, and expanded `DetectImageMime` signatures (PNG, JPEG, WebP, BMP, GIF, TIFF).
- **Perspective Pins (`Services/PerspectivePinEngine.cs`, `MainWindow.xaml.cs`):** Implemented pure-C# convex/non-crossing quad validation (`ValidateQuad`), 8-DOF homography solver (`SolveHomography`), and premultiplied-alpha inverse BGRA32 rectifier (`RectifyBgra32`), wired to draggable `PinTL`..`PinBL` `Thumb` handles aligned to rendered `EditTileImage` bounds inside `PinCanvas`.
- **Verification note:** `Assets/Preview/preview.js` passed `node --check`. `.NET 10` (`net10.0-windows`) WPF compilation and WebView2 execution remain pending on a Windows/.NET 10 SDK host.

## 2026-12-01 — Displacement and Edit preview requirements documented
- Added shared specification for visible POM relief, independent Edit U/V repeat, transparent PNG tiles and four-corner Perspective Pins.
- Updated Windows agent boundary, feature index, bookmarks and renderer notes.