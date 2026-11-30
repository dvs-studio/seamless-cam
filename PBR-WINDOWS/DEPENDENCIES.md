# PBR-WINDOWS dependencies

## Initial direct dependencies
- .NET 10 LTS Windows Desktop/WPF SDK via the target framework.
- Microsoft.Web.WebView2 1.0.4370.26 for embedded local preview.

Do not add a 3D/game engine or additional GPU interop library until a written performance/compatibility evaluation establishes the need.

## Review procedure
- Pin exact NuGet package versions.
- Review license, package publisher, release history, security advisory status and transitive dependencies.
- Prefer Microsoft-hosted official packages for the runtime bridge.
- Avoid unverified binary downloads or install scripts.
- Do not use floating package versions.
- Record each added/removed dependency in this file and CHANGELOG.md.

## Renderer choice
The initial preview is WebGL2 through local WebView2. Potential future native backend candidates include Direct3D11 or OpenGL2. D3D9/D3DImage is a compatibility option, not a current dependency. Do not ship several redundant backends without measured need.