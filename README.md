# Seamless Studio — SEAMLESS-CAM

## Android build status — 2026-12-01

The original TopWorkspaceBar parser error from runs #56–#58 has been corrected. Run #59 then failed during dependency resolution due to Maven Central HTTP 429. A bounded CI retry policy was added; Run #60 passed dependency resolution and reached Kotlin unit-test compilation, exposing three stale test API calls in SeamlessStudioTestSuite.kt: two unsupported seed arguments to HeightMapGenerator.generate and one call to nonexistent SeamBlender.blend instead of blendSeams. Those test call sites have now been corrected. A fresh full CI run is still required; compilation, tests, lint and APK/AAB packaging are not yet confirmed green.

See docs/BUILD_DIAGNOSTICS.md for run-by-run evidence.

## PBR-WEB

The offline web editor has been rebuilt into `PBR-WEB/src/` and packaged cleanly via `PBR-WEB/tools/build-single-file.mjs` into byte-identical standalone `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html` builds with all **49** embedded icon masks (`dataSlots=0`, `httpUrls=0`). All **12** Node core tests (`node PBR-WEB/tests/pbr-core.test.mjs`) pass, including Edit Paint Layers, Layer Lock, Eraser, Clone Stamp, and `.ssmat` round-trip. Offline `file://` browser GPU checks remain pending.


## Current cross-platform status — 2026-12-02

- **Android / SEAMLESS-CAM:** The latest external CI baseline was run [#46770815229](https://github.com/dvs-studio/seamless-cam/actions/runs/46770815229) on commit `5e0f4174`. Subsequent local source changes (`test01`–`test50` in `SeamlessStudioTestSuite.kt`) add Edit Paint Layers (`EditLayerEngine.kt`), Layer Lock, alpha Eraser, wrap-aware Clone Stamp, canonical `.ssmat`/`.zip` package import/export (`CanonicalPackageCodec` in `MaterialExporter.kt` + `ProjectRepository.kt`), off-screen GLES2 RGBA 360° sphere thumbnail capture (`PbrMaterialRenderer.kt`), and `PixelBuffer.deepCopy()` / `PixelBuffer.resized()` compatibility methods. These require a fresh Android CI run and physical-device testing (JDK/Android SDK are unavailable in this container).
- **PBR-WEB:** Rebuilt offline editor (`PBR-WEB/index.html` & `PBR-WEB/dist/Seamless-Studio-PBR.html`) with Edit/PBR workspaces, Android-parity channel generators, Perspective Pins, Edit Paint Layers (`EditLayerStack`, Lock, Eraser, Clone Stamp, IndexedDB WIP persistence, JSON editable project save/load), WebGL2 POM/MatCap/HDRI preview, `.ssmat` ZIP round-trip, `49` embedded icon masks, and `12/12` passing Node tests. Desktop/mobile Chromium & Firefox `file://` WebGL2 validation remains pending.
- **PBR-WINDOWS / PC:** Independent .NET 10 WPF + WebView2 implementation now includes `EditLayerEngine.cs` (BGRA32 layer stack, Layer Lock, Eraser, wrap-aware Clone Stamp, `.ssproj.json` persistence, visible-composite handoff), Perspective Pins, Edit H/V repeat, and calibrated POM (`Assets/Preview/preview.js` passes `node --check`; XAML/C# checked for XML & syntax balance). Windows `.NET 10` MSBuild compilation and WebView2 runtime tests remain pending on a Windows host.
- **Blender Material Importer (`blender-addon/`):** Built installable `blender-addon/dist/seamless_studio_importer.zip` (`19,973` bytes) supporting canonical `.ssmat`/`.zip` and legacy Android ZIP import regardless of extension rename, batch selection, channel review/reassignment, fallback thumbnail UI, Principled BSDF wiring, and optional Image Titan integration adapter. Passes all **6** Python archive & mock-Blender unit tests (`python3 -m unittest discover -s blender-addon/tests -v`); live Blender 3.0–3.6+ GUI import validation remains pending.

Implementation briefs and contracts: [docs/EDIT_LAYER_TOOLS_SPEC.md](docs/EDIT_LAYER_TOOLS_SPEC.md), [docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md](docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md), and [docs/SHARED_MATERIAL_FORMAT.md](docs/SHARED_MATERIAL_FORMAT.md).



## Android compile status — 2026-12-02

Android CI run [#46859233578](https://github.com/dvs-studio/seamless-cam/actions/runs/46859233578) on `bd6cc1d9` failed debug and release Kotlin compilation because Edit-layer code called missing `PixelBuffer.deepCopy()` and `PixelBuffer.resized()` methods. Both compatibility methods have now been added inside `PixelBuffer` (`copy()` and positive-validated periodic `resizeBilinear()`), `CanonicalPackageCodec.sha256Hex` uses `Locale.US`, and `test49`–`test50` (**50 pure-JVM tests total**) have been added in `SeamlessStudioTestSuite.kt`. A fresh Android CI run (`:app:compileDebugKotlin`, `:app:compileReleaseKotlin`, `testDebugUnitTest`, `lintDebug`, APK/AAB assembly, and `apksigner verify`) is still required because JDK/Gradle are unavailable inside this container; earlier green CI runs do not validate the Edit-layer commit. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).
