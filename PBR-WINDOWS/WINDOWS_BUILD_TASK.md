## Windows CI verification — 2026-12-13

The explicit `System.IO` global import is now verified by [PBR-WINDOWS run #46](https://github.com/dvs-studio/seamless-cam/actions/runs/49054264515), commit `e98e36decba13489b364cd5a6d6cf143d50c3023`.

**Passed on the GitHub Windows runner:**
- .NET 10 restore.
- WPF Debug and Release builds.
- Bundled preview JavaScript syntax checks.
- Windows xUnit: **32/32 passed, 0 failed, 0 skipped**.
- Deterministic PBR algorithm smoke checks.
- Separate PBR-WEB core regression suite.
- Self-contained Windows x64 publish.
- Published EXE `--startup-smoke`, with `STARTUP_SMOKE_PASS` confirming MainWindow and its WPF/XAML visual tree constructed.
- Runnable ZIP packaging and Actions artifact upload.

This closes the immediate test namespace / compile blocker and verifies a successful published WPF construction smoke. It does **not** close actual visible desktop launch, WebView2 runtime initialisation, WebGL2/GPU rendering, Sphere albedo correctness, camera hardware or material appearance acceptance. The renderer and hardware TODOs above remain open for AiStudio/physical Windows verification.


## Active repair and renderer acceptance update — 2026-12-13

This section supersedes older task statements below wherever they conflict. The source now contains a substantial PBR Windows application; the remaining items must be reported separately as compile-verified, test-verified, visually verified or hardware-verified.

### P0 — clear the current Windows compile blocker

The latest completed build, [run #38](https://github.com/dvs-studio/seamless-cam/actions/runs/48810908483), restored successfully and then failed in Debug compilation of the xUnit project. The compiler could not resolve `System.IO` names (`Path`, `Directory`, `File`, `InvalidDataException`) in:
- `ThemeManagerAndBridgeTests.cs`
- `MaterialPackageCodecTests.cs`
- `EditLayerEngineTests.cs`
- `StartupDiagnosticsTests.cs`

Although the project enables implicit usings, an explicit test-project-wide global import is now committed:
`PBR-WINDOWS/tests/SeamlessStudio.Pbr.Windows.Tests/GlobalUsings.cs` — `global using System.IO;`

Repair commit: `dc271fa4fabced79c17a2cac89d845caddd12b55`. The next Windows workflow must confirm the fix. Do not mark the suite green merely because the file was added. After Debug succeeds, require Release compilation, non-zero xUnit discovery with zero failures, deterministic PBR smoke tests, PBR-WEB regression tests, self-contained publish, and the published `--startup-smoke`.

The earlier WPF construction-order correction in commit `fc4f13184398f22073feed3951ef1e27e5c69ebf` added `IsInitialized`/null guards and initial-state synchronisation for the `ToolInspectRadio` event. Run #38 failed before startup smoke, so that correction remains **source implemented, startup-smoke unverified**.

### P1 — repair sphere albedo/material preview

**Observed user defect:** the Sphere preview appears predominantly grey; the albedo/base-colour texture is visible mainly near the top while roughly 90% of the sphere does not display the expected texture colour. Treat this as a visual defect, not as a cosmetic preference.

AiStudio should inspect `Assets/Preview/preview.js`, sphere UV generation, vertex-to-fragment UV interpolation, Base Color texture binding/upload, colour-space conversion and the final fragment composition. Check for:
- Incorrect or collapsed spherical UVs, pole/seam handling, inverted V, or an interpolation/mapping branch that only resolves the upper region.
- Base Color texture not bound consistently for every fragment, a stale/uninitialised sampler, or a later grayscale/default-material branch overriding the albedo result.
- Incorrect sRGB/linear conversion or lighting/tone-map logic that removes most of the albedo chroma.
- A normal/tangent basis or geometry-specific branch that is accidentally used to derive Base Color coordinates.

Use deterministic visual fixtures: a solid saturated colour, a 2×2 quadrant/checker albedo, a vertical colour gradient and a photographic texture. Compare Sphere against Cube and Plane, rotate through all sides and inspect poles and the UV seam. The full visible sphere must retain the base-colour pattern; lighting/environment may shade it but must not convert most of the material into neutral grey. Do not work around the defect by replacing the albedo with MatCap/HDRI colour or by tinting the mesh uniformly.

### P1 — MatCap and HDRI must contribute lighting/reflections, not replace albedo

Separate local asset loading and GPU texture paths are already listed as source implemented in `FEATURE_INDEX.md`; the remaining requirement is correct shader composition and visual acceptance.

- Base Color remains the material's albedo/reflectance and is always sampled as the material colour.
- MatCap is a view-space environment lookup that contributes stylised lighting and reflection. It must be blended with the material response, not displayed as a replacement diffuse texture.
- HDRI is a separate equirectangular environment that contributes environment illumination and specular reflections. Preserve the roughness-aware prefiltered lookup; do not use the HDRI image as the object's albedo.
- Add an independent, clearly labelled **MatCap Influence** slider and **HDRI Influence** slider (normalised 0–100% contribution). Keep HDRI exposure and rotation independent from influence. Zero influence must return to the ordinary material + Studio-lighting appearance; increasing influence must add environment response without erasing albedo, Normal, Roughness or Metallic map effects.
- Changing environment assets or their strength is preview state only; it must not regenerate or modify any of the five exported material maps.

### P1 — manually steer the Studio three-point lights

Add a documented and implemented **Auto / Manual 3-Point Lighting** toggle to the preview controls. Manual mode exposes Key, Fill and Rim light selection. Once a light is selected, a swipe/drag in the 3D viewport rotates that selected light around the model; it must not orbit the camera while the selected-light drag is active. With no light selected, normal camera navigation remains unchanged.

Provide an individual colour picker/tint and intensity control for each light, plus a reset-to-default arrangement. Keep the three lights visually identifiable in the UI and provide a clear selected-light state. The operation changes preview lighting only, not material pixels or generated maps. Preserve touch support, pointer capture/cancel handling and an accessible non-gesture control for precise adjustment.

### P2 — real Windows camera hardware acceptance (TO DO)

Source contains local camera and IP webcam capture entry points, but the feature is **not hardware-verified**. Test on a real Windows 10/11 machine:
- Built-in camera and at least one external USB/UVC webcam; device enumeration, selection/switching, preview, snapshot/capture, resolution changes where supported, release on close, and unplug/replug.
- Camera denied/unavailable, device busy in another application, no camera present, permission errors, and repeated open/close without leaked handles.
- IP webcam snapshot and MJPEG endpoints with valid/invalid address, reconnect/disconnect, authentication/error feedback and local-network restrictions.
- Confirm the WPF shell remains usable if camera startup fails. Record device model, Windows edition/build, driver, endpoint type and exact error; do not fake a hardware pass in CI.

### P2 — WebView2 runtime and GPU rendering acceptance (TO DO)

Keep both items open until tested on actual supported Windows hardware:
- WebView2 Evergreen Runtime presence/absence, local host mapping, visible viewport initialisation, meaningful fallback with the WPF shell usable.
- WebGL2 shader compile/link, sphere/cube/plane, POM, MatCap/HDRI blending, three-point lights, resize, context loss/restoration, GPU texture replacement/disposal and driver stability.
- Record WebView2 version, browser process architecture, GPU model/driver and startup/renderer logs. `--startup-smoke` is not a GPU/WebView2 test.

### Scope boundary for this handoff

The direct code repair in this pass is the explicit `System.IO` test-project import. The sphere shader/albedo defect, environment blending controls, manual three-point lighting, camera hardware and WebView2/GPU acceptance are assigned to AiStudio or a real Windows test machine; documentation records them as pending and does not claim implementation. Keep the Windows desktop, PBR-WEB and Android codebases separate.

---

## Launch audit and current execution delta — 2026-12-11

### What the repository actually contains

This is not a blank Hello World desktop project. `PBR-WINDOWS/src/SeamlessStudio.Pbr.Windows/` contains a .NET 10 WPF application with a native XAML workspace, substantial C# main-window logic, a view model, edit-layer and perspective-pin services, a five-map PBR generator, mirrored-edge processor, versioned WebView2 bridge, and bundled local WebGL2 preview assets. The Windows product is a real programme with substantial checked-in implementation.

The repository-root React/Vite page is a separate informational landing screen for the Android project. It is not the PBR editor. `PBR-WEB/` is the browser editor; `PBR-WINDOWS/` is the Windows desktop application. Do not attempt to launch the WPF programme using the root `npm run dev` command.

### Why a desktop launch may appear to fail

The checked-in app uses WPF to construct the native workspace. The main window then initialises WebView2 and maps the local `Assets/Preview` directory to `https://seamless.local/`.

The most likely *preview-only* startup dependency is the Microsoft Edge WebView2 Evergreen Runtime. The self-contained ZIP includes the .NET runtime, but it does not bundle the Evergreen WebView2 browser runtime. A missing runtime can prevent the 3D viewport from starting. Existing code catches WebView2 initialisation exceptions, so that condition should not stop the native WPF shell from opening.

A true whole-application launch failure cannot be attributed to WebView2 from source inspection alone. Before assigning a single root cause, inspect the startup log generated by the new diagnostics. Other possibilities include running the wrong entry point, extracting/running only the EXE instead of the complete ZIP, file security/permissions, damaged download/extraction, or a WPF/XAML construction exception. Do not report any of these as confirmed unless the log or a Windows reproduction proves it.

### Current CI evidence

The latest historical Windows run is [#22](https://github.com/dvs-studio/seamless-cam/actions/runs/48216052605), on commit `fb087c78f9a9277150b68544fefa3d1a76f1c801`. It passed .NET restore, Debug and Release builds, preview JS syntax checks, seven deterministic PBR algorithm smoke checks, PBR-WEB regression tests, self-contained win-x64 publishing, ZIP packaging and artifact upload. Artifact: `SeamlessStudio-PBR-Windows-x64`, ID `16242098909`, expiry 2027-01-08.

Important limitation: that run did not instantiate or launch the packaged WPF GUI. A successful compile/package was not proof that the programme opens.

### Diagnostic corrections committed in this update

- Removed implicit `StartupUri` handling and create the main window through an explicit, logged WPF startup path. Failures now write a diagnostic and show the log location rather than disappearing without context.
- Added `StartupDiagnostics.cs`. Logs include OS/runtime/process architecture, app base directory, main-window construction, WebView2 runtime detection, local preview path, WebView2 user-data folder, renderer startup and caught exceptions.
- Store WebView2 user data under the current user's Local AppData folder, rather than relying on an implicit default or writable installation directory.
- Added the internal `--startup-smoke` command-line path. It constructs the actual `MainWindow` and XAML visual tree without displaying a window, then exits with status 0; failures return non-zero.
- Extended the automatic Windows workflow to execute the published EXE with `--startup-smoke`. This is an application/XAML startup check, not an interactive GPU/WebView2 acceptance test.

### Required next steps for AI Studio

1. Read all files listed in `PBR-WINDOWS/AI_STUDIO_PROMPT.md` and this task file before source changes.
2. Run the updated Windows workflow. Confirm `--startup-smoke` passes on the published self-contained executable.
3. Inspect the startup diagnostics produced on CI where available. Do not equate the startup smoke with interactive WebView2 or WebGL2 validation.
4. Test the downloaded ZIP on Windows 10 and Windows 11 after full extraction. Verify main-window visibility and the local WebView2 viewport separately.
5. If the WPF shell opens but the viewport fails, record the exact WebView2 exception and runtime version. If the process exits before the window appears, attach `startup.log` and fix the exact WPF/XAML/runtime error.
6. Keep the existing security boundary: no external navigation, CDN, remote scripts, telemetry, uploads or unrestricted WebView2 bridge. Do not edit Android, PBR-WEB or root Vite source as part of this Windows task.
7. Update README, BUILD_GUIDE, TESTING, FEATURE_INDEX, CODE_BOOKMARKS and CHANGELOG from actual new CI and manual test results. Do not claim interactive desktop launch passed until a real Windows desktop test is recorded.

## Active post-launch development backlog — 2026-12-11

This queue supersedes outdated scaffold/build/PBR phases retained below for historical context. Do not repeat completed five-map generation, .ssmat source implementation, basic WPF scaffolding or the first Windows build.

### P0 current finding — startup smoke exits 1; diagnostic capture required
- On commit d2f34364, Windows workflow run #36 passed restore, Debug/Release builds, JS syntax, seven Windows algorithm smoke checks, fourteen separate PBR-WEB regression checks and self-contained publish.
- The published executable was launched in --startup-smoke mode and exited with code 1. This is a failed application startup smoke, not a timeout. The workflow step currently reported the log path but did not print the log contents before failing.
- The next workflow revision adds an unconditional diagnostic-log dump step after the smoke, so the application exception and last successful startup marker are visible even when the test fails.
- Do not infer the root exception from exit code 1. Read the captured startup.log from the next run, fix the exact issue, and only then mark WPF/XAML smoke as passing.

### P0 — verify the published startup smoke
- Run the root .github/workflows/pbr-windows-build.yml on latest main and inspect the published-EXE startup smoke step.
- The workflow must launch the self-contained EXE with --startup-smoke, enforce a 60-second limit, require exit code 0 and verify STARTUP_SMOKE_PASS in %LOCALAPPDATA%\SeamlessStudio\PBR-WINDOWS\Logs\startup.log.
- On construction failure, smoke mode must not show a modal dialog; it must log and exit non-zero.
- This smoke constructs MainWindow and its XAML tree only. It does not call Show, trigger MainWindow.Loaded, initialise WebView2, verify browser runtime or render a GPU frame.

### P1 — reproduce the user's actual launch failure
- Repository inspection cannot prove why a particular PC refuses to launch. Obtain that machine's startup log and classify the last successful stage.
- If there is no process-start entry, confirm the user ran the extracted PBR-WINDOWS/SeamlessStudio.Pbr.Windows.exe, not the root Vite page, Android project, ZIP preview, copied EXE alone or an obsolete artifact.
- If WPF construction/display fails, fix the exact logged XAML/constructor/dependency exception.
- If WebView2 preview initialization fails, the native WPF workspace should remain open. Repair the preview/runtime path rather than misclassifying it as whole-app failure.
- Verify Windows edition/build and x64 compatibility. The ZIP is self-contained for .NET 10 but uses the external WebView2 Evergreen Runtime for its embedded browser viewport. Microsoft deployment guidance: https://learn.microsoft.com/en-us/microsoft-edge/webview2/concepts/distribution
- Do not silently download or execute a runtime installer. Show a clear preview fallback and an explicit user-directed prerequisite link.

### P2 — genuine MatCap and HDRI inputs
- preview.js mode 1 currently uses Base Color sampled with view-space-normal-derived UVs as its MatCap approximation.
- Mode 2 reflects the view vector and samples the same Base Color texture with equirectangular coordinates. There is no independent HDRI image input, environment texture or roughness-aware PMREM/prefiltered chain.
- Add separate local WPF file pickers and bounded image validation for MatCap and equirectangular HDRI. Keep both distinct from all five material maps and the original source.
- Add orientation/rotation, exposure and intensity. HDRI specular reflection must be roughness-aware (PMREM or equivalent).
- Keep assets local/offline, dispose replaced GPU textures, validate size/colour space and use the existing allow-listed bridge without sending filesystem paths to JavaScript.

### P3 — functional Appearance and themes
- Appearance_Click currently only displays a message; it does not switch themes.
- Implement Graphite Studio (default), Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light using shared WPF resource tokens.
- Add custom accent with contrast checks, optional artwork skin with visibility/opacity, and persistent settings. Artwork-off must leave clean theme surfaces.
- Theme changes must not regenerate material maps. Test menus, tabs, native controls, hover/focus/disabled states and high-DPI scaling in each theme.

### P4 — meaningful Windows regression coverage
- tests/PbrMapGenerator.SmokeTests is a deterministic console smoke harness, not a comprehensive .NET test suite.
- The fourteen Node tests under PBR-WEB belong to the separate browser product; do not count them as Windows tests.
- Add maintained Windows tests for PbrMapGenerator, MirroredEdgeBlender, EditLayerStack, PerspectivePinEngine, .ssproj.json, .ssmat, image signature/dimension limits, bridge validation and startup diagnostics.
- Include valid and invalid fixtures, expected pixels, alpha/colour-space semantics, size boundaries, archive traversal/duplicates/hash/CRC, corruption and round-trip tests. CI must fail if zero tests are discovered.
- Keep existing smoke checks; do not remove them as a substitute for the real suite.

### P5 — manual Windows acceptance
- Test a fully extracted x64 ZIP on supported Windows 11 and Windows 10 LTSC/Enterprise environments. Current .NET 10 Windows support table: https://learn.microsoft.com/en-us/dotnet/core/install/windows
- Verify the visible native window opens, can move/resize/close and remains usable when WebView2 is unavailable.
- With Evergreen Runtime present, verify MainWindow.Loaded, local https://seamless.local/ navigation, WebGL2 shader compilation, sphere/cube/plane, POM, all five maps and no CDN/network dependency.
- Test missing WebView2/WebGL2 fallback, local camera permissions/device switching, IP camera snapshot/MJPEG, edit tools, project persistence, .ssmat import/export and Windows ↔ Android ↔ Blender fixture exchange.
- Record Windows edition/build, architecture, GPU driver, WebView2 version and startup log. Track visible WPF launch, WebView2, WebGL2/GPU, camera and material interchange separately from CI compile/smoke.

### Acceptance rule
A green compile or --startup-smoke does not complete the desktop app. Update README, BUILD_GUIDE, TESTING, FEATURE_INDEX, CODE_BOOKMARKS and CHANGELOG with evidence; leave untested items explicitly pending.

## Historical implementation snapshot — 2026-12-09 (superseded by active backlog above)

The original build audit below is historical. Current source already has a five-map PBR generator; non-destructive Levels/HSL Base Color grading; map-specific controls and previews; generated-map WebGL2 shading; canonical `.ssmat` import/export with map hashes and an embedded original source; File-menu local-camera/IP-camera capture; and a separate mirrored-edge raster-layer operation.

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
