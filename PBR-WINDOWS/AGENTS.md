# PBR-WINDOWS agent instructions

You are working only on the native Windows PBR application. Read this file, PROJECT_MAP.md, ARCHITECTURE.md, FEATURE_INDEX.md and CODE_BOOKMARKS.md before editing source.

## Project boundary
- This is a native C#/.NET WPF Windows desktop application.
- Do not edit Android app/ or root Gradle files to fix a Windows issue.
- Do not import, compile, copy or reference executable code from PBR-WEB or Android.
- The local WebView2 preview renderer belongs to this folder. Never load PBR-WEB files or remote resources at runtime.
- The shared root documents are behaviour/file-format contracts, not source libraries.
- The repository-root .github/workflows/pbr-windows-build.yml is the GitHub workflow owned by this product. GitHub does not discover workflow files under PBR-WINDOWS/.github.

## Technology
- Target .NET 10 LTS and WPF. Keep the WPF window and controls native.
- Use Microsoft.Web.WebView2 only as an embedded, local preview surface. It is not the app shell.
- WPF owns menus, file pickers, settings, docking, accessibility, theming, project file operations and export.
- Renderer HTML, CSS, JS and shaders live under Assets/Preview and are compiled/copied into this product.
- Do not add a native GL interop layer unless performance evidence shows WebView2/WebGL is insufficient.

## Renderer and PBR semantics
- Current feature contract: ../../docs/CROSS_PLATFORM_PBR_SPEC.md.
- MatCap and equirectangular HDRI are different modes. MatCap is a view-aligned stylised image lookup, not physical IBL.
- Equirectangular reflection should use roughness-aware prefiltered environment mips/PMREM. If only a single panorama sample is available, mark it preview-quality.
- WebView2 WebGL2 is the first renderer. Gracefully handle disabled/unsupported WebGL, graphics-driver failure and runtime absence.
- Never let preview lighting or camera changes rewrite generated map pixels.
- Android owns the canonical reference outputs, but no Kotlin source is shared. Maintain parity fixtures and document tolerances.

## Security
- No ads, analytics, telemetry, remote uploads, remote JS/CSS/fonts/shaders or cloud processing without explicit approval.
- Configure WebView2 local virtual-host mapping. Block navigation away from the local app origin and deny unapproved new windows/downloads.
- Expose only a small typed/versioned JS bridge. Never expose arbitrary filesystem APIs to web content.
- Validate all bridge JSON, file paths, image dimensions and project archives.
- Imported project files are untrusted. Reject ZIP traversal, symlinks, oversized entries, decompression bombs and checksum mismatches.
- Keep signing credentials and production secrets outside the repository.

## Editing discipline
1. Read the feature entry in FEATURE_INDEX.md and symbol location in CODE_BOOKMARKS.md.
2. Make a focused change in PBR-WINDOWS only.
3. Add tests and update docs/bookmarks/changelog.
4. Build with dotnet in this folder.
5. Do not report native Windows UI or GPU testing unless executed on Windows.

## CI rules
- Web application has no CI. Android workflow is separate.
- Windows workflow is at repository-root .github/workflows/pbr-windows-build.yml.
- It has only workflow_dispatch and enable_build defaults false. Do not add push/pull_request/schedule/release triggers.
- No automatic releases, package publishing, signing or public artifact upload.