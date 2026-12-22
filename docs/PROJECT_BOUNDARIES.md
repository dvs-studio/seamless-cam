# Project boundaries and build ownership

This repository contains three separate applications. Treat them as independent deliverables maintained in one repository, not as modules of one application.

| Product | Owns | Does not own |
|---|---|---|
| Android | app/, root Gradle configuration, gradle/, wrapper and Android workflow | PBR-WEB/, PBR-WINDOWS/ |
| PBR-WEB | PBR-WEB/** | Android Gradle, WPF solution, root Vite shell |
| PBR-WINDOWS | PBR-WINDOWS/** | Android Gradle, PBR-WEB source, root Vite shell |

The existing root src/, package.json and Vite files form a separate AI Studio shell. Do not convert it into PBR-WEB.

\`PBR-HTML/index.html\` is a generated, standalone distribution owned by PBR-WEB. Its editable source remains exclusively under PBR-WEB/src/; the PBR-WEB build helper writes this mirror together with its normal standalone outputs. Do not maintain a second PBR-HTML source tree.

## Agent entry points

Android: root AGENTS.md, PBR_SYSTEM.md, ANDROID_COMPATIBILITY.md, IMAGE_PROCESSING.md, DEVELOPMENT.md, BUILD_AND_RELEASE.md, BUILD_DIAGNOSTICS.md.

Web: PBR-WEB/AGENTS.md, PROJECT_MAP.md, ARCHITECTURE.md, FEATURE_INDEX.md, CODE_BOOKMARKS.md.

Windows: PBR-WINDOWS/AGENTS.md, PROJECT_MAP.md, ARCHITECTURE.md, FEATURE_INDEX.md, CODE_BOOKMARKS.md.

A product agent updates its own changelog, project map, bookmarks, feature index and tests. It may propose changes to a root contract but must not modify another product's source folder.

## Build isolation

Android uses root Gradle. PBR-WEB uses a local Node built-in packager and has no dedicated GitHub Actions workflow. PBR-WINDOWS uses its own .NET WPF solution and Windows workflow. That workflow triggers on push, pull requests and manual dispatch for PBR-WINDOWS, PBR-WEB, PBR-HTML or workflow changes; it builds/tests the Windows app and runs the PBR-WEB standalone-packaging and core regression checks. This does not merge the applications or make PBR-WEB depend on Windows at runtime.

## Shared documentation only

- docs/CROSS_PLATFORM_PBR_SPEC.md defines common features/semantics.
- docs/SHARED_MATERIAL_FORMAT.md defines .ssmat archive metadata and paths.
- Neither file is executable source. Do not create cross-project source libraries or build-time links.

## Security

Do not change GitHub repository visibility. Do not add advertising, analytics, telemetry, network uploads, external scripts, remote assets or remote code without explicit owner approval. Pin and review dependencies. Treat imported files and archives as untrusted. Do not expand Android permissions silently. Keep signing keys out of source control.
