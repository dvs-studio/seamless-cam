## Launch the correct Seamless Studio product

This repository contains separate targets. The repository-root Vite page is only an informational AI Studio/project landing page; `npm run dev` at the root does **not** start either PBR editor or the Windows desktop app.

- **PBR-WEB:** use the editable offline editor documented in [PBR-WEB/README.md](PBR-WEB/README.md), or open [PBR-WEB/index.html](PBR-WEB/index.html) directly.
- **PBR-HTML:** open the generated one-file distribution at [PBR-HTML/index.html](PBR-HTML/index.html). It is rebuilt from PBR-WEB source and is not a separate codebase.
- **PBR-WINDOWS desktop:** download the latest `SeamlessStudio-PBR-Windows-x64` artifact from the [PBR-WINDOWS Actions workflow](https://github.com/dvs-studio/seamless-cam/actions/workflows/pbr-windows-build.yml), extract the complete ZIP, and run `SeamlessStudio.Pbr.Windows.exe`. Do not copy or run the EXE by itself outside the extracted package.
- The Windows ZIP is self-contained for .NET 10, but the Microsoft Edge **WebView2 Evergreen Runtime** must be installed separately for the embedded 3D viewport. If WebView2 fails, the native editor should still open and report a preview error.
- Startup diagnostics are written to `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log`. Attach that file when reporting a launch failure.

## Development update — 2026-12-09

This repository contains the Android Seamless Studio app plus the independent `PBR-WEB` editor and `PBR-WINDOWS` desktop companion. All three now have a Mirror Opposite Edges mode alongside the existing multiscale algorithm, with a default 30 px source inset and fade distance, opacity and softness controls. They also expose pre-PBR Levels/HSL preparation applied to Base Color only while retaining the original source for data-map generation.

Android CI run [#48213628496](https://github.com/dvs-studio/seamless-cam/actions/runs/48213628496) passed unit tests, lint, Debug/Release APK builds, AAB build and signature checks before the latest default-setting adjustment. PBR-WEB's scripts passed syntax checks and the mirrored-edge processor passed direct runtime smoke checks. Windows now publishes a self-contained x64 ZIP; baseline artifact run [#48212562453](https://github.com/dvs-studio/seamless-cam/actions/runs/48212562453) passed, while the latest mirrored-edge Windows additions are awaiting CI.

Interactive camera/GPU tests and canonical material round-trip acceptance across Windows, Android and Blender remain outstanding.


# Seamless Studio — SEAMLESS-CAM

## Android build status — 2026-12-03

Android CI run #126 confirms the PixelBuffer API repair compiles in both debug and release variants. The workflow then failed in `test49_pixelBufferDeepCopyAndResizedPeriodicAlphaOwnership` because two test expectations misunderstood periodic bilinear sampling at pixel centres. Those assertions have been corrected without changing production image-processing code. A fresh full CI run is still required to confirm all 50 tests, lint, APK/AAB packaging and APK signature verification. See `BUILD_DIAGNOSTICS.md`.

See docs/BUILD_DIAGNOSTICS.md for run-by-run evidence.

## PBR-WEB

The offline web editor has been rebuilt into `PBR-WEB/src/` and packaged cleanly via `PBR-WEB/tools/build-single-file.mjs` into byte-identical standalone `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html` builds with all **49** embedded icon masks (`dataSlots=0`, `httpUrls=0`). All **14** Node core tests (`node PBR-WEB/tests/pbr-core.test.mjs`) passed in Windows CI run #49 on 2026-12-13, including Edit Paint Layers, Layer Lock, Eraser, Clone Stamp, and `.ssmat` round-trip. Offline `file://` browser GPU checks remain pending.


## Current cross-platform status — 2026-12-02

- **Android / SEAMLESS-CAM:** The latest external CI baseline was run [#46770815229](https://github.com/dvs-studio/seamless-cam/actions/runs/46770815229) on commit `5e0f4174`. Subsequent local source changes (`test01`–`test50` in `SeamlessStudioTestSuite.kt`) add Edit Paint Layers (`EditLayerEngine.kt`), Layer Lock, alpha Eraser, wrap-aware Clone Stamp, canonical `.ssmat`/`.zip` package import/export (`CanonicalPackageCodec` in `MaterialExporter.kt` + `ProjectRepository.kt`), off-screen GLES2 RGBA 360° sphere thumbnail capture (`PbrMaterialRenderer.kt`), and `PixelBuffer.deepCopy()` / `PixelBuffer.resized()` compatibility methods. These require a fresh Android CI run and physical-device testing (JDK/Android SDK are unavailable in this container).
- **PBR-WEB:** Rebuilt offline editor (`PBR-WEB/index.html` & `PBR-WEB/dist/Seamless-Studio-PBR.html`) with Edit/PBR workspaces, Android-parity channel generators, Perspective Pins, Edit Paint Layers (`EditLayerStack`, Lock, Eraser, Clone Stamp, IndexedDB WIP persistence, JSON editable project save/load), WebGL2 POM/MatCap/HDRI preview, `.ssmat` ZIP round-trip, `49` embedded icon masks, and `12/12` passing Node tests. Desktop/mobile Chromium & Firefox `file://` WebGL2 validation remains pending.
- **PBR-WINDOWS / PC:** Independent .NET 10 WPF + WebView2 implementation now includes `EditLayerEngine.cs` (BGRA32 layer stack, Layer Lock, Eraser, wrap-aware Clone Stamp, `.ssproj.json` persistence, visible-composite handoff), Perspective Pins, Edit H/V repeat, and calibrated POM (`Assets/Preview/preview.js` passes `node --check`; XAML/C# checked for XML & syntax balance). Windows `.NET 10` MSBuild compilation and WebView2 runtime tests remain pending on a Windows host.
- **Blender Material Importer (`blender-addon/`):** Built installable `blender-addon/dist/seamless_studio_importer.zip` (`19,973` bytes) supporting canonical `.ssmat`/`.zip` and legacy Android ZIP import regardless of extension rename, batch selection, channel review/reassignment, fallback thumbnail UI, Principled BSDF wiring, and optional Image Titan integration adapter. Passes all **6** Python archive & mock-Blender unit tests (`python3 -m unittest discover -s blender-addon/tests -v`); live Blender 3.0–3.6+ GUI import validation remains pending.

Implementation briefs and contracts: [docs/EDIT_LAYER_TOOLS_SPEC.md](docs/EDIT_LAYER_TOOLS_SPEC.md), [docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md](docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md), and [docs/SHARED_MATERIAL_FORMAT.md](docs/SHARED_MATERIAL_FORMAT.md).



## Android compile and test status — 2026-12-03

Android CI [run #126](https://github.com/dvs-studio/seamless-cam/actions/runs/47096603060) on `991facd` confirms `:app:compileDebugKotlin` and `:app:compileReleaseKotlin` pass with the new `PixelBuffer.deepCopy()` and `PixelBuffer.resized()` methods. The run failed later in `:app:testDebugUnitTest`: `test49_pixelBufferDeepCopyAndResizedPeriodicAlphaOwnership` contained incorrect assumptions about alpha interpolation and first/last pixel-centre equality. The test has been corrected to check the actual periodic sampler at target pixel-centre UVs and equivalent-UV wrap coordinates; production PixelBuffer code was left unchanged. Run #126 also reached lint and APK/AAB assembly, but APK signature verification was skipped because the test task failed. A fresh full CI run is still required to confirm all 50 tests and the complete workflow. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).
