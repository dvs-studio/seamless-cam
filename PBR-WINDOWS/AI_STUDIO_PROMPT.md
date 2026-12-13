## Current AI Studio instruction — 2026-12-13 (supersedes older conflicting notes)

First read the active repair section at the top of `PBR-WINDOWS/WINDOWS_BUILD_TASK.md`. The current CI blocker is the xUnit project's missing `System.IO` namespace import; an explicit `GlobalUsings.cs` fix is committed and must be verified by Windows CI before pursuing later failures.

The checked-in renderer has separate asset-backed MatCap and HDRI inputs according to `FEATURE_INDEX.md`; do not regress or rebuild that input plumbing. The known visual repair is that the Sphere preview reportedly shows Base Color albedo only near the top while most of the sphere appears grey. Diagnose UVs, sampler binding, colour-space and final shading composition with solid-colour, quadrant/checker, gradient and photographic test textures. Base Color must remain the material albedo across the complete mesh.

MatCap and HDRI must supplement material response with stylised lighting/reflection, never replace Base Color. Add independent MatCap Influence and HDRI Influence sliders; keep HDRI exposure/rotation separate. Add Auto/Manual Studio three-point lighting, Key/Fill/Rim selection, swipe/drag in the viewport to rotate the selected light around the model, per-light colour and intensity, and reset. Camera hardware, WebView2 runtime and real GPU acceptance remain explicit TODOs in the task document; do not report them as verified without physical Windows testing.

#### Current instruction — 2026-12-11

The root Vite page is not the desktop application. The actual Windows programme is the WPF project under `PBR-WINDOWS/`. Read the launch-audit update at the top of `PBR-WINDOWS/WINDOWS_BUILD_TASK.md` first. A missing WebView2 Evergreen Runtime can stop the embedded 3D viewport, but source inspection does not prove it is the cause of a whole-app launch failure. Use `%LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log` and the new `--startup-smoke` result before diagnosing. Keep all Windows implementation changes inside `PBR-WINDOWS/`.

# Google AI Studio implementation prompt — PBR-WINDOWS only

Act as a senior Windows desktop, C#/.NET WPF and real-time rendering engineer. Continue the independent Seamless Studio PBR Windows application inside `PBR-WINDOWS/` only.

## Current priority — execute the Windows build task

Read and follow **`PBR-WINDOWS/WINDOWS_BUILD_TASK.md`** as the active implementation brief. It records the 2026-12-03 audit, explains why the only Windows workflow run was skipped, distinguishes the existing scaffold from missing product functionality, and defines phased build/test/PBR/package milestones.

The .NET 10 Windows restore and Debug/Release builds, deterministic PBR smoke checks, PBR-WEB regression suite, self-contained publish and ZIP artifact upload are already passing on recorded run #22. Do not repeat the obsolete first-build task. The current priority is to run and verify the packaged WPF startup smoke (`--startup-smoke`) introduced by the 2026-12-11 launch correction, then complete manual Windows 10/11 launch, WebView2/WebGL2, camera, GPU and cross-platform material acceptance. Follow the current launch audit at the top of `WINDOWS_BUILD_TASK.md`; historical audit phases below it are context, not current status.

The Windows app is already a substantial native WPF desktop programme. Checked-in source includes the five-map C# PBR pipeline, channel controls, local WebGL2/POM viewport, edit-layer and perspective-pin tools, .ssproj.json, canonical .ssmat import/export, local/IP camera capture and startup diagnostics. Do not redo those implemented systems. The product is still incomplete and not fully accepted: distinguish source presence from deterministic checks, WPF startup smoke, interactive WebView2/WebGL2, camera/GPU and cross-platform material validation. Current gaps include genuine asset-backed MatCap/HDRI, functional Appearance/theme controls, broader Windows tests and manual Windows acceptance.

## Mandatory project isolation

Read PBR-WINDOWS/AGENTS.md, README.md, PROJECT_MAP.md, ARCHITECTURE.md, FEATURE_INDEX.md, CODE_BOOKMARKS.md, PBR_ENGINE.md, UI_UX_GUIDE.md, WINDOWS_API_GUIDE.md, FILE_FORMATS.md, BUILD_GUIDE.md, TESTING.md, SECURITY.md, DEPENDENCIES.md and RELEASE_GUIDE.md. Also read root docs/PROJECT_BOUNDARIES.md, docs/CROSS_PLATFORM_PBR_SPEC.md, docs/SHARED_MATERIAL_FORMAT.md and docs/PBR_FEATURE_EXTRACTION.md.

Only change PBR-WINDOWS source/documentation. Do not edit Android app/, root Gradle configuration, PBR-WEB, root Vite/AI Studio shell or any other independent project. Never load or copy executable source from PBR-WEB. The `Assets/Preview` folder inside PBR-WINDOWS owns its renderer.

## Product architecture

- Native C#/.NET 10 LTS WPF application. WPF is the application, not a browser wrapper.
- WPF owns native title/menu, toolbars, file/folder operations, settings, docking, accessibility, keyboard shortcuts, project persistence and export.
- Embedded local WebView2 owns only the first 3D preview viewport. Keep HTML, JS, CSS and shaders bundled under this Windows product.
- Use a small typed, versioned allow-listed WPF/WebView2 bridge. Do not give renderer scripts unrestricted filesystem, shell or process access.
- Start with bundled local WebView2/WebGL2 because it is the simplest supported shader route. Keep `IPreviewRenderer` abstraction for potential D3D11 or OpenGL2 backend later. Only add native D3D9/11/OpenGL interop after a measured need and a hardware compatibility analysis.
- Test WebView2 Runtime and WebGL2 availability; display a helpful fallback rather than crashing.

## Required PBR workspace

- Professional WPF Material-inspired interface and the same five theme definitions as Android/Web: Graphite Studio default, Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light.
- Artwork skin with show/hide and opacity, plus custom accent. Artwork off must result in clean solid material surfaces.
- Central 3D material preview, native top toolbar, optional left project/source browser, right N-panel, status/footer and responsive DPI-aware layout.
- Right N-panel has five channel tabs. Horizontal/scrollable tab navigation. Every selected channel presents a centred aspect-fit 2D map preview above that channel's controls.
- Workspace docking, panel resizing, saved workspace presets and keyboard navigation.

## Extract controls and writer from Android without source sharing

Use root docs/PBR_FEATURE_EXTRACTION.md to map current Android source. Read current code at:
- `PbrScreen.kt` for Base Color, Normal, Height, Roughness and Metallic controls.
- `StudioViewModel.kt` for state, dirty/revision handling, generation and saved WIP/project behaviour.
- `StudioModels.kt` for serialised settings and defaults.
- `PbrPipeline.kt` and each processor under `processing/pbr/` for channel algorithms.
- `PbrMaterialRenderer.kt` and `PbrMeshBuilder.kt` for shader, mesh, tangent, UV and preview behaviour.
- `MaterialExporter.kt` for current map/ZIP writer. Current ZIP is not the future .ssmat format.

Preserve Android control semantics. Reimplement in C# and validate output against small deterministic Android fixtures. Never claim numerical parity without side-by-side outputs, dimension/colour-space checks and documented tolerances.

## Renderer and environments

- Perspective default with adjustable FOV; Orthographic is selectable.
- Cube, Sphere and Plane meshes, orbit/zoom/reset and UV tiling.
- GGX microfacet/Schlick Fresnel PBR preview with independent Studio lighting.
- The source contains separate local MatCap and equirectangular HDRI asset inputs (see FEATURE_INDEX.md and CODE_BOOKMARKS.md); do not replace this work with Base Color reuse.
- Base Color remains material albedo. MatCap and HDRI contribute lighting/reflection only; implement separate MatCap Influence and HDRI Influence sliders, retaining HDRI exposure/rotation and roughness-aware reflection.
- Add Auto/Manual 3-point lighting with Key/Fill/Rim selection, selected-light viewport swipe/drag orbit, per-light colour/intensity and reset. See WINDOWS_BUILD_TASK.md for exact interaction and acceptance tests.
- Preview environment and camera changes never alter generated texture data.
- Keep WebView2 assets local; no CDN, remote script, remote fonts or remote navigation.

## Materials and projects

Implement a versioned .ssmat archive from root `docs/SHARED_MATERIAL_FORMAT.md`. Include manifest, relative paths, five channel files, dimensions, SHA-256 hashes, colour spaces, normal convention, generator version, material settings and optional MatCap/HDRI assets. Reject path traversal, absolute paths, symlinks, zip bombs, duplicate paths, invalid hashes, huge images and unknown mandatory major versions.

## Editing and history

Implement full command-based undo/redo. Coalesce slider drags into one command; preview camera and lighting changes are view state, not material commands. Safe autosave uses atomic temp/write/replace logic and retains a recoverable previous file. Workspace presets are independent from material project contents.

## Security and build

- Validate image file signatures and decoded dimensions; do not trust extension.
- WPF owns file picker and file reads. Do not send local paths to JavaScript.
- Bridge messages must have explicit version, type allow-list and size limits.
- Block external WebView2 navigation, new windows, permissions and downloads unless explicitly required.
- No ads, analytics, telemetry, remote uploads or code loading.
- Pin NuGet versions and audit transitive packages.
- Build/test only `PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln`.
- Workflow is repository root `.github/workflows/pbr-windows-build.yml`. It automatically runs for pushes and pull requests affecting `PBR-WINDOWS/**` or the workflow file, and also supports `workflow_dispatch`. There is no `enable_build` input. It restores/builds, checks local preview JavaScript, runs deterministic algorithm and PBR-WEB regressions, publishes a self-contained x64 package, executes the published EXE using `--startup-smoke`, packages the ZIP and uploads the artifact. Do not revert it to the obsolete manual-only boolean-gated workflow.

## Completion report

Update all PBR-WINDOWS code bookmarks, feature index, changelog and tests. Report WPF compilation, unit tests, WebView2 runtime tests, GPU tests and material parity as separate outcomes. Do not claim physical Windows or GPU validation unless run on that environment. Follow the exact completion-report template in WINDOWS_BUILD_TASK.md.
