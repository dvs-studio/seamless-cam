## Implementation status — 2026-12-09

The original build audit below is historical. Windows now has a five-map PBR generator; non-destructive Levels/HSL Base Color grading; map-specific controls and previews; generated-map WebGL2 shading; canonical `.ssmat` import/export with map hashes and an embedded original source; File-menu local-camera/IP-camera capture; and a separate mirrored-edge raster-layer operation.

The mirrored-edge operation exposes opposite-source inset, fade distance, opacity and softness. It samples the flipped opposite side into a new layer; original edit layers remain intact. The default inset and fade distance are 30 px.

Baseline Windows package run [#48212562453](https://github.com/dvs-studio/seamless-cam/actions/runs/48212562453) passed and produced a self-contained x64 ZIP. The latest mirrored-edge additions need their own successful Windows workflow run before being treated as build-verified. Camera and GPU behaviour still require interactive Windows testing.


# PBR-WINDOWS — Windows application build and completion task

**Priority:** P0 — establish a real Windows build and test baseline before adding more features  
**Owner:** Google AI Studio implementation agent  
**Product boundary:** `PBR-WINDOWS/` only  
**Audited branch/commit:** `main` / `e9efa1339cfdff64abf27632316d322bc221c5da`  
**Audit date:** 2026-12-03

## 1. Why this task exists

The Windows build shown as **Skipped** in GitHub Actions was not a failed compilation. The run was:

- Workflow: [PBR-WINDOWS · Manual build](https://github.com/dvs-studio/seamless-cam/actions/workflows/pbr-windows-build.yml)
- Run: [#1 — 47099970318](https://github.com/dvs-studio/seamless-cam/actions/runs/47099970318)
- Event: `workflow_dispatch`
- Commit: `e9efa1339cfdff64abf27632316d322bc221c5da`
- Job: `windows-build`
- Conclusion: `skipped`

The workflow declares a required boolean input named `enable_build`, whose default is `false`, and the job has this condition:

```yaml
if: ${{ inputs.enable_build == true }}
```

The job is intentionally skipped unless the workflow is manually dispatched with **enable_build = true**. The run has no compiler output because the build steps did not execute. Do not report this as a compiler error or as proof that the Windows project is absent.

## 2. Honest assessment of the current Windows programme

A real, separate Windows application scaffold exists. It is not yet a completed or Windows-verified product.

### Existing checked-in foundation

- Standalone solution: `PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln`.
- WPF application project targeting `net10.0-windows`, with `UseWPF=true`.
- Pinned WebView2 dependency: `Microsoft.Web.WebView2 1.0.4370.26`.
- Native WPF window, view model, local WebView2 host and versioned/allow-listed preview bridge.
- Bundled product-local WebGL2 preview under `src/SeamlessStudio.Pbr.Windows/Assets/Preview/`.
- Local image opening with signature checks and BGRA32 decoding.
- Sphere/Cube/Plane preview, Perspective/Orthographic camera modes, UV tiling and a POM relief preview.
- Edit workspace with independent horizontal/vertical preview repeat, transparent-image backdrop, four-corner perspective pins, layer stack, layer lock, alpha eraser, clone stamp, undo/redo and `.ssproj.json` project save/load.
- C# services already present for edit layers and perspective rectification.

### Missing or unverified foundations

- A successful Windows .NET 10 restore and Debug/Release build was recorded on [run #10](https://github.com/dvs-studio/seamless-cam/actions/runs/47974387000), commit `603e70a3027219e4d85e47f5cee6301d6abdc02b` (0 warnings, 0 errors in each build). A dedicated test project is still absent, so automated test coverage is not yet established.
- The solution currently contains only the WPF application project. There is no Windows test project in the checked-in solution/tree.
- Existing `dotnet test` workflow step therefore does not yet establish meaningful Windows unit-test coverage.
- The preview currently derives simplified Height and Normal textures from the opened image at a fixed 256×256 working size. This is a preview convenience, not the full PBR map-generation pipeline.
- A complete Windows implementation of all five generated channels—Base Color/Albedo, Normal, Height/Displacement, Roughness and Metallic—is not present as a tested pipeline.
- The shared canonical `.ssmat` material archive reader/writer is not implemented in this Windows product. The current `.ssproj.json` editable-layer project is a different format and must remain distinct.
- WebView2 runtime behaviour, GPU rendering, high-DPI interaction, file handling and the full desktop workflow have not been validated on a real Windows desktop.
- MatCap/HDRI controls or preview modes must not be described as finished environment workflows until local asset loading, validation, rendering and (for useful glossy HDRI) roughness-aware prefiltering are implemented and tested.

The product must therefore be described as an **in-progress WPF/WebView2 scaffold with selected editing and preview features**, not as a complete Windows port.

## 3. Mandatory project boundaries and reading

Before editing, read these files completely:

1. `PBR-WINDOWS/AGENTS.md`
2. `PBR-WINDOWS/README.md`
3. `PBR-WINDOWS/PROJECT_MAP.md`
4. `PBR-WINDOWS/ARCHITECTURE.md`
5. `PBR-WINDOWS/FEATURE_INDEX.md`
6. `PBR-WINDOWS/CODE_BOOKMARKS.md`
7. `PBR-WINDOWS/PBR_ENGINE.md`
8. `PBR-WINDOWS/UI_UX_GUIDE.md`
9. `PBR-WINDOWS/WINDOWS_API_GUIDE.md`
10. `PBR-WINDOWS/FILE_FORMATS.md`
11. `PBR-WINDOWS/BUILD_GUIDE.md`
12. `PBR-WINDOWS/TESTING.md`
13. `PBR-WINDOWS/SECURITY.md`
14. `PBR-WINDOWS/DEPENDENCIES.md`
15. `PBR-WINDOWS/RELEASE_GUIDE.md`
16. `docs/PROJECT_BOUNDARIES.md`
17. `docs/CROSS_PLATFORM_PBR_SPEC.md`
18. `docs/SHARED_MATERIAL_FORMAT.md`
19. `docs/PBR_FEATURE_EXTRACTION.md`

Also inspect every current file in the Windows solution and its local preview assets before making changes. Treat the code currently on `main` as the baseline; do not rely on stale summaries.

**Hard boundary:** change only `PBR-WINDOWS/**` and, when a shared contract genuinely needs clarification, propose a separate documentation change rather than modifying Android or PBR-WEB. Do not edit `app/`, root Gradle files, `PBR-WEB/`, root Vite files or the AI Studio shell. Do not copy executable Kotlin or PBR-WEB source into the Windows product. Reimplement the agreed behaviour in C# and validate it against deterministic fixtures.

## 4. Phase P0 — make the first real Windows build happen

This is the first deliverable. Do not begin a broad feature expansion before this phase is green.

1. Inspect the complete solution, project file, XAML, C# code-behind, services, models, WebView2 assets and NuGet references.
2. Check the installed .NET 10 SDK and Windows Desktop targeting/runtime requirements on the Windows runner.
3. Let the updated GitHub Actions workflow run automatically for changes under `PBR-WINDOWS/**` (or dispatch it manually when needed). The former `enable_build` gate has been removed.
4. Run, in order:
   - `dotnet --info`
   - `dotnet restore PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln`
   - `dotnet build PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln --configuration Release --no-restore`
   - `dotnet test PBR-WINDOWS/SeamlessStudio.Pbr.Windows.sln --configuration Release --no-build`
5. Fix every real C#, XAML, WPF markup-compiler, project-reference, package restore and linker error. Do not suppress warnings/errors merely to obtain a green check.
6. Confirm that the project builds in both Debug and Release configurations.
7. Verify that the output contains the WPF executable and all required local preview assets. Verify the WebView2 package/runtime expectation separately.
8. Record exact run URL, commit SHA, job ID, compiler result and test count.

Keep automatic triggers scoped to `PBR-WINDOWS/**` and the workflow file, plus manual dispatch. Do not add schedule or release triggers. A skipped job is not a build result.

## 5. Phase P1 — add meaningful Windows automated tests

Create a real Windows test project and add it to the solution. Choose a maintained .NET test framework, pin exact package versions and document the choice. Keep tests deterministic and offline.

At minimum cover:

- `EditLayerEngine`: layer create/duplicate/delete/reorder, visibility, locked-layer guards, alpha-preserving composite, eraser, clone sampling, wrap-edge behaviour and invalid dimensions.
- `PerspectivePinEngine`: valid convex quad, crossed/concave/degenerate quad rejection, homography corner mapping, output dimensions and premultiplied-alpha resampling.
- Project JSON: round-trip, unsupported format/version, malformed JSON, excessive dimensions/layers/payloads and safe failure.
- Image import helpers: supported signatures, extension/signature mismatch, invalid bytes, oversized files and decoded pixel limits.
- PBR generators as they are implemented: deterministic output, dimensions, colour-space semantics, alpha policy, parameter bounds and periodic edge behaviour.

Extract pure logic from `MainWindow.xaml.cs` into testable services when necessary. Avoid tests that only assert that a method does not throw. Tests must verify meaningful pixel values, state transitions and boundary cases.

The solution's test command must report a non-zero discovered test count. Make the workflow fail if no tests are discovered; do not count a successful application build as a successful test suite.

## 6. Phase P2 — turn the preview scaffold into a real five-map PBR workflow

Implement the Windows material pipeline independently in C# using the semantics in the shared PBR documentation. Do not use the current 256×256 derived Height/Normal preview as a substitute for final map generation.

Required channels:

1. **Base Color / Albedo** — Levels and HSL controls, deliberate sRGB handling, preserve source alpha.
2. **Normal** — periodic wrapped derivatives, Scharr/Sobel choice where specified, normalized tangent-space vectors, explicit OpenGL +Y / DirectX -Y convention and green-channel conversion.
3. **Height / Displacement** — periodic scalar height generation, black/white levels, contrast, midpoint, smoothing, fine detail and explicit height scale/inversion. Keep exported height values independent from the preview POM strength.
4. **Roughness** — deterministic periodic micro/large variation, clear base-roughness behaviour, linear data.
5. **Metallic** — explicit user-controlled amount/mask/threshold behaviour; never silently infer that bright pixels are metallic.

Requirements:

- Use one immutable, confirmed canonical source buffer/revision for all five generators.
- All five outputs must have matching dimensions and the same source revision.
- A source transform, crop, layer edit or generation-setting change invalidates stale outputs.
- Preserve aspect ratio and alpha where semantically appropriate; do not silently stretch non-square images.
- Keep Base Color in sRGB and Normal/Height/Roughness/Metallic in linear/Non-Color data.
- Keep generation off the UI thread, cancellable where practical, and report progress/status.
- Add deterministic synthetic fixtures and compare Windows results with Android reference outputs. Document tolerances, channel conventions, dimensions and colour-space assumptions. Do not claim parity until the comparisons pass.

## 7. Phase P3 — connect the real maps to the 3D renderer

Replace the current source-derived placeholder textures with the five actual generated channel textures.

- Load Base Color, Normal, Height, Roughness and Metallic as separate GPU textures.
- Use a coherent tangent-space GGX/Schlick PBR model with explicit material parameters.
- Use the actual generated Height map for POM; keep relief preview strength independent from exported Height values.
- Keep the existing Sphere/Cube/Plane geometry, camera controls and repeat controls.
- Ensure the same displaced UV is used consistently for all channels.
- Preserve periodic wrap behaviour and avoid non-square texture distortion.
- Add a clear fallback if WebView2 or WebGL2 is unavailable. A failed renderer must not crash the native editor or lose the source/project.
- Implement actual local MatCap/HDRI selection only as a separately scoped feature. HDRI glossy reflections require roughness-aware prefiltering/PMREM or must be labelled clearly as an approximation.
- Handle WebView2 process failure and GPU context loss; re-upload the last valid CPU-side maps after renderer recreation.

## 8. Phase P4 — implement the shared material package

Implement Windows import/export for the canonical ZIP-based `.ssmat` / `.zip` format in `docs/SHARED_MATERIAL_FORMAT.md`.

- Both extensions must use the same internal manifest and semantic paths.
- Write and read Base Color, Normal, Height, Roughness and Metallic; include dimensions, bit depth/pixel format, colour spaces, normal convention, wrap mode, generator version/settings and SHA-256 hashes.
- Support relative paths only. Reject traversal, absolute/UNC/drive paths, symlinks, duplicate normalized paths, encrypted entries, invalid hashes, zip bombs, excessive entry counts/expanded bytes/compression ratios and oversized images.
- Preserve unknown optional manifest data where safe; reject unsupported mandatory major versions with a readable error.
- Import legacy Android ZIP layout as specified by the shared contract.
- Do not confuse `.ssproj.json` editable-layer projects with `.ssmat` material packages. Keep both formats and their responsibilities distinct.
- Add round-trip and malicious-archive tests before enabling the UI actions.

## 9. Phase P5 — complete the native Windows desktop experience

Keep WPF as the actual application shell. WebView2 is only the local GPU preview surface.

Complete and validate:

- Native open/import, save project, export individual maps, export material package, recent files and clear error reporting.
- A coherent PBR workspace with channel selection and a centred 2D map preview for the selected channel.
- Responsive panels, resizable layout, high-DPI scaling, keyboard navigation and useful mouse/pen/touch interaction.
- Five documented themes and artwork skin behaviour from the UI guide.
- Undo/redo for material edits, not just layer operations; slider drags should coalesce into sensible commands.
- Safe atomic autosave/recovery and versioned project persistence.
- No silent data loss when a preview process crashes or the user switches workspace.
- Native file dialogs and filesystem access remain in WPF. Never pass arbitrary local paths or shell/process access to renderer JavaScript.

Do not build every advanced panel as a non-functional visual placeholder. A control must either perform its documented action or be clearly marked as not implemented/disabled.

## 10. Phase P6 — Windows build, validation and test artifact

Update `.github/workflows/pbr-windows-build.yml` only as needed to validate the Windows product.

- Run automatically on push and pull-request changes affecting `PBR-WINDOWS/**` or the workflow file; retain `workflow_dispatch` for manual runs.
- Build Debug and Release, and report clearly when no test project exists rather than claiming tests passed.
- Restore, build Debug/Release as appropriate, run the real test project, and publish a Windows x64 validation output.
- Upload a clearly named CI validation artifact if packaging is implemented. This is a build artifact only, not a public release.
- Do not sign binaries, create a public GitHub release, publish installers, add secrets or alter repository visibility.
- Do not claim interactive WPF/WebView2/GPU tests ran merely because the workflow built the solution.

Manual Windows acceptance must separately verify:
- App starts on a clean Windows 10/11 x64 machine with documented .NET/WebView2 prerequisites.
- Missing WebView2 and unavailable WebGL2 produce readable fallbacks.
- Local image open, invalid image rejection, alpha preservation and non-square aspect.
- All five generated maps, channel previews and exports.
- Sphere/Cube/Plane, orbit/zoom, camera, UV tiling and visible relief.
- Layer editing, locks, eraser, clone stamp, undo/redo and project reopen.
- Perspective pins and transparent output.
- `.ssmat` and `.zip` round-trip plus legacy Android package import.
- High-DPI scaling, resize, keyboard navigation, file dialogs and no-network/offline operation.

## 11. Documentation that must be maintained

As implementation proceeds, update these Windows-owned documents:

- `FEATURE_INDEX.md`: distinguish implemented, compiled, unit-tested, Windows-runtime-tested and still missing.
- `BUILD_GUIDE.md`: exact SDK/runtime prerequisites and reproducible commands.
- `TESTING.md`: automated tests and manual Windows acceptance matrix.
- `ARCHITECTURE.md` / `PBR_ENGINE.md`: actual data flow and renderer contract.
- `FILE_FORMATS.md`: implemented formats only, including security limits.
- `DEPENDENCIES.md`: exact pinned dependencies and review notes.
- `CODE_BOOKMARKS.md` / `PROJECT_MAP.md`: new service and test locations.
- `CHANGELOG.md`: concise changes and verification evidence.
- `README.md`: honest product/build status.
- Root `docs/BUILD_DIAGNOSTICS.md` only if recording cross-product build facts is appropriate; do not mix Windows diagnostics into Android-only sections without clearly separating them.

## 12. Completion report format

At the end of each work session report:

1. Exact commit SHA and changed files.
2. Windows workflow run URL and whether it ran, skipped, failed or passed.
3. Restore result.
4. Debug and Release build results.
5. Number of discovered/passed/failed automated tests.
6. Publish/artifact result.
7. WebView2 runtime and GPU validation status.
8. Remaining known defects and the next concrete phase.

Use explicit labels:

- **Source implemented**
- **Windows compile verified**
- **Automated tests passed (N/N)**
- **Windows desktop runtime verified**
- **GPU/rendering verified**
- **Android output parity verified**

Never use one label as proof of another. A green build is not proof of UI correctness, GPU rendering, package interoperability or feature parity.

## Definition of done

The first compile milestone is complete: the automatic Windows workflow has run and the WPF application compiles in Debug and Release. The broader P0 validation milestone remains open until a real test project discovers and passes tests and a Windows x64 build artifact is available for inspection. The broader Windows product is complete only when the five-map pipeline, renderer integration, canonical material package, desktop workflows and manual Windows acceptance matrix are also verified.
