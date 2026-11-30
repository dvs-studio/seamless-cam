# PBR-WINDOWS project map

- AGENTS.md — agent boundaries and security rules.
- README.md — developer startup.
- PROJECT_MAP.md — source navigation.
- ARCHITECTURE.md — WPF/WebView2 process split.
- FEATURE_INDEX.md — status and entry points.
- CODE_BOOKMARKS.md — stable symbol references.
- PBR_ENGINE.md — map and environment preview contract.
- UI_UX_GUIDE.md — Windows desktop layout and themes.
- WINDOWS_API_GUIDE.md — shell, file and WebView2 notes.
- FILE_FORMATS.md — images, current session and future .ssmat.
- BUILD_GUIDE.md — local SDK/build steps.
- TESTING.md — unit, integration and manual GPU tests.
- SECURITY.md — archive, bridge, navigation and dependency boundaries.
- DEPENDENCIES.md — dependency inventory and review policy.
- RELEASE_GUIDE.md — manually controlled private release policy.
- CHANGELOG.md — product-specific history.
- SeamlessStudio.Pbr.Windows.sln — standalone WPF solution.
- src/SeamlessStudio.Pbr.Windows/ — WPF app and view model.
- Assets/Preview/ — renderer HTML, CSS, JavaScript and shaders local to Windows product.
- Assets/Icons/ — native app icon assets.
- tests/ — Windows-specific tests.

Builds must not depend on PBR-WEB source or Android Gradle.