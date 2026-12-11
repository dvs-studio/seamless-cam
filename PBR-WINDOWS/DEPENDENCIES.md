# PBR-WINDOWS dependencies

## Direct dependencies (`SeamlessStudio.Pbr.Windows`)
- .NET 10 LTS Windows Desktop/WPF SDK (`net10.0-windows`, pinned via `global.json` SDK `10.0.404`).
- `Microsoft.Web.WebView2` `1.0.4370.26` for embedded local preview.

## Test project dependencies (`SeamlessStudio.Pbr.Windows.Tests`)
- `Microsoft.NET.Test.Sdk` `18.13.0`
- `xunit` `2.9.3` (Apache-2.0)
- `xunit.runner.visualstudio` `2.8.2` (Apache-2.0)

Do not add a 3D/game engine or additional GPU interop library until a written performance/compatibility evaluation establishes the need.

## Review procedure
- Pin exact NuGet package versions.
- Review license, package publisher, release history, security advisory status and transitive dependencies.
- Prefer Microsoft-hosted official packages for the runtime bridge and test host.
- Avoid unverified binary downloads or install scripts.
- Do not use floating package versions.
- Record each added/removed dependency in this file and `CHANGELOG.md`.

## Renderer choice
The initial preview is WebGL2 through local WebView2. Potential future native backend candidates include Direct3D11 or OpenGL2. D3D9/D3DImage is a compatibility option, not a current dependency. Do not ship several redundant backends without measured need.