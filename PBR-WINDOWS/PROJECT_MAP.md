# PBR-WINDOWS project map

- `AGENTS.md` — agent boundaries and security rules.
- `README.md` — developer startup and current build status.
- `WINDOWS_BUILD_TASK.md` — phased Windows build, testing, PBR completion and active post-launch backlog.
- `AI_STUDIO_PROMPT.md` — Google AI Studio implementation prompt.
- `PROJECT_MAP.md` — source navigation.
- `ARCHITECTURE.md` — WPF/WebView2 process split.
- `FEATURE_INDEX.md` — source, build, test and runtime status.
- `CODE_BOOKMARKS.md` — stable symbol references.
- `PBR_ENGINE.md` — map and environment preview contract.
- `UI_UX_GUIDE.md` — Windows desktop layout and 5 themes.
- `WINDOWS_API_GUIDE.md` — shell, file and WebView2 notes.
- `FILE_FORMATS.md` — images, `.ssproj.json`, canonical `.ssmat`/`.zip`, and `appearance.json`.
- `BUILD_GUIDE.md` — local SDK/build steps.
- `TESTING.md` — unit, smoke and manual Windows acceptance matrix.
- `SECURITY.md` — archive, bridge, navigation and dependency boundaries.
- `DEPENDENCIES.md` — dependency inventory and review policy.
- `RELEASE_GUIDE.md` — manually controlled private release policy.
- `CHANGELOG.md` — product-specific history.
- `SeamlessStudio.Pbr.Windows.sln` — standalone WPF, smoke-test, and xUnit solution.
- `src/SeamlessStudio.Pbr.Windows/` — WPF app, Appearance dialog, ViewModels, Services (`PbrMapGenerator`, `MirroredEdgeBlender`, `EditLayerEngine`, `PerspectivePinEngine`, `MaterialPackageCodec`, `ImageSignatureValidator`, `ThemeManager`, `PreviewBridge`).
- `Assets/Preview/` — renderer HTML, CSS, JavaScript (`preview.js`, `capture.js`) and WebGL2 shaders local to Windows product.
- `Assets/Icons/` — native app icon assets.
- `tests/PbrMapGenerator.SmokeTests/` — deterministic console smoke harness.
- `tests/SeamlessStudio.Pbr.Windows.Tests/` — comprehensive xUnit automated test suite.

Builds must not depend on `PBR-WEB` source or Android Gradle.
