## Implementation and verification — 2026-12-09

- [x] Five-map PBR generation and Levels/HSL Base Color grading are implemented; the source buffer remains immutable for the other data maps.
- [x] Dedicated Base Color, Normal, Height, Roughness and Metallic controls and 2D map preview are implemented.
- [x] The bundled WebGL2 preview consumes all five generated maps and uses a GGX-style microfacet lighting response; GPU behaviour still needs interactive Windows validation.
- [x] `.ssmat`/`.zip` packages contain the canonical five semantic map entries, manifest, hashes and optional `source/original.png`; import validates archive size, paths, dimensions and hashes.
- [x] File-menu camera capture supports the default/selected Windows video input and IP webcam snapshot or MJPEG feed. Device/permission tests remain manual.
- [x] Mirror Opposite Edges is a separate Edit raster layer with inset, fade distance, opacity and softness; the original layers remain below it.
- [x] Windows workflow publishes a self-contained x64 ZIP and runs deterministic smoke checks. Latest recorded pre-startup-smoke package: [Actions run #48216052605](https://github.com/dvs-studio/seamless-cam/actions/runs/48216052605). The current change adds a published-EXE WPF startup smoke; its first result is pending.
- [ ] Interactive Windows, WebView2, GPU and camera acceptance tests.
- [ ] Round-trip one canonical material package across Windows, Android and Blender.


# PBR-WINDOWS feature index

Status distinguishes checked-in source + JS syntax verification from Windows `.NET 10` MSBuild / WebView2 GPU execution (not available in the Linux container).

## Current verification status — 2026-12-03

- [x] Windows .NET 10 restore/build verified — run #10 passed with SDK 10.0.404; Debug and Release builds each reported 0 warnings and 0 errors.
- [ ] Dedicated Windows automated test project — **not present**; CI reports this honestly as a warning.
- [ ] Dedicated Windows automated test project — **not present in the solution/tree**.
- [ ] Windows WebView2 desktop runtime/GPU acceptance — **not yet performed**.
- [ ] Five-map production generation pipeline — **not implemented/verified as a complete Windows pipeline**. Current preview derives simplified Height and Normal textures from the opened source image.
- [ ] Canonical `.ssmat` / `.zip` material package import/export — **not implemented in PBR-WINDOWS**.
- [x] Standalone WPF solution and application project exist.
- [x] Windows workflow runs automatically for pushes and pull requests touching `PBR-WINDOWS/**` or the workflow file; manual dispatch is also available. Historical run #1 was skipped under the old `enable_build=false` gate. Current run #10 passed restore and Debug/Release compilation.

See [WINDOWS_BUILD_TASK.md](WINDOWS_BUILD_TASK.md) for the required phases and acceptance criteria.

| Feature | Status | Entry point |
|---|---|---|
| Visible POM displacement preview (`Low` / `Med` / `High`, midpoint, depth `0..2`) | Implemented (shader syntax verified; pending Windows build) | `Assets/Preview/preview.js` (`parallaxOcclusionMap`) + `MainWindow.xaml` |
| Sphere / Cube / Plane meshes, Perspective / Orthographic projection, UV tiling `1..4` | Implemented (pending Windows build) | `Assets/Preview/preview.js` + `MainWindow.xaml.cs` |
| Independent Edit `Repeat H (U/X)` & `Repeat V (V/Y)` switches (`1..5`, preview-only) | Implemented (pending Windows build) | `ViewModels/MainViewModel.cs` + `MainWindow.xaml.cs` |
| Transparent PNG RGBA preservation & Checkerboard/Grey/Dark/Light backdrops | Implemented (pending Windows build) | `MainWindow.xaml.cs` (`DecodeBgraForEdit`, `BuildCheckerBrush`, `ExportTilePng_Click`) |
| Four-corner Perspective Pins homography validator & premultiplied-alpha rectifier | Implemented (pending Windows build) | `Services/PerspectivePinEngine.cs` + `MainWindow.xaml` (`PinCanvas`, `PinTL`..`PinBL`) |
| Multi-format magic-byte image open (PNG, JPEG, WebP, BMP, GIF, TIFF) | Implemented (pending Windows build) | `MainWindow.xaml.cs` (`DetectImageMime`) |
| Edit Paint Layers (`EditLayerStack` CRUD/visibility/lock) + `DisplayTitle` binding | Implemented (syntax & XML checked; pending Windows build) | `Services/EditLayerEngine.cs` + `ViewModels/MainViewModel.cs` + `MainWindow.xaml` |
| Alpha-clearing Eraser & Clone Stamp (`Active`/`Composite`, Alt/pick source, seamless wrap) | Implemented (pending Windows build) | `Services/EditLayerEngine.cs` (`ApplyEraserStroke`, `ApplyCloneStampStroke`) + `MainWindow.xaml.cs` |
| Layer-aware Undo/Redo (`Ctrl+Z`/`Ctrl+Y`), `Esc` cancel, `.ssproj.json` save/load & composite PBR handoff | Implemented (pending Windows build) | `MainWindow.xaml.cs` + `Services/EditLayerEngine.cs` (`EditableProjectDocumentDto`) |

## Edit-mode layer painting tools — 2026-12-02 (implemented in source; external .NET 10 Windows runtime pending)

- [x] Layer stack: create, rename, duplicate, delete, reorder, visibility, and lock/unlock (`Services/EditLayerEngine.cs`, `MainWindow.xaml`, `MainWindow.xaml.cs`).
- [x] Eraser: alpha-aware BGRA32 brush operating only on the selected unlocked layer (`ApplyEraserStroke`).
- [x] Clone Stamp: source-point/offset sampling, adjustable size/hardness/opacity, `Active`/`Composite` sampling modes, alpha preservation, and seamless edge wrapping (`ApplyCloneStampStroke`).
- [x] Layer-aware undo/redo, `.ssproj.json` editable project persistence, and canonical visible-layer composite handoff (`FlattenVisible`) to WebView2 PBR preview.
- [ ] Run external `.NET 10` (`net10.0-windows`) WPF MSBuild compile, `dotnet test`, WebView2 UI acceptance checks, and Android output fixture comparison on a Windows host.

See `../docs/EDIT_LAYER_TOOLS_SPEC.md`.
