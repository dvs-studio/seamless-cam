# PBR-WINDOWS agent instructions

## Authoritative starting point
- Read this file and WINDOWS_BUILD_TASK.md completely before editing. The launch audit and active backlog at the top are authoritative; older dated phases below are historical context.
- Read AI_STUDIO_PROMPT.md, README.md, PROJECT_MAP.md, ARCHITECTURE.md, FEATURE_INDEX.md, CODE_BOOKMARKS.md, PBR_ENGINE.md, UI_UX_GUIDE.md, WINDOWS_API_GUIDE.md, FILE_FORMATS.md, BUILD_GUIDE.md, TESTING.md, SECURITY.md, DEPENDENCIES.md and RELEASE_GUIDE.md.
- Treat current main source and newest Windows Actions run as the baseline, not old summaries.

## Product boundary
- This is the independent Windows desktop product: PBR-WINDOWS/, a native C#/.NET 10 WPF application with a bundled local WebView2/WebGL2 preview.
- The root Vite page is not the desktop app. PBR-WEB/ is a separate browser editor. Android code under app/ is a separate app.
- Keep desktop source/assets in PBR-WINDOWS/. The root .github/workflows/pbr-windows-build.yml is the Windows validation workflow and may be updated when necessary.
- Do not edit Android Gradle/Kotlin, PBR-WEB/, root Vite/AI Studio shell, Blender add-on or other independent projects. Do not copy executable code between products; port agreed behaviour in C#.

## Current source truth
- Windows source already contains five-map C# PBR generation, WPF channel controls, local WebGL2 preview, .ssmat import/export, .ssproj.json projects, edit layers, eraser/clone, perspective pins, mirrored-edge blending, camera/IP capture and startup diagnostics.
- These are source claims, not blanket runtime acceptance. Report WPF compilation, algorithm smoke checks, startup smoke, interactive WebView2/WebGL2, camera/GPU and cross-platform round-trips separately.
- Do not repeat the original first-build or implement-the-five-maps tasks unless source or a failing test proves regression.
- --startup-smoke constructs MainWindow/XAML only. It does not display the window, trigger MainWindow.Loaded, initialize WebView2 or test GPU rendering.

## Engineering rules
- Preserve local-only operation: no CDN, remote scripts/fonts, telemetry, ads, remote upload or automatic code loading.
- WPF owns file dialogs and file access. Keep the WebView2 bridge versioned, typed, allow-listed and size-bounded.
- Keep WebView2 user data in the current user's Local AppData, not the install folder.
- Preserve .ssmat channel semantics and source immutability during map generation.
- Do not describe MatCap/HDRI as complete asset-based environments until separate inputs and verified rendering exist.
- Appearance is a placeholder until it actually changes the WPF resource palette.
- Never infer successful desktop launch from a successful build alone.
