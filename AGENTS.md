## Displacement and Edit tile preview invariants

- Read `docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md` before changing PBR height/displacement, Edit repeat, perspective/crop or transparent image handling.
- Preserve the existing GLES2 `parallaxOcclusionMap()` path. Do not accidentally remove it during shader cleanup. Validate visible relief using a high-contrast height fixture, Plane geometry and an oblique camera.
- Edit-mode horizontal and vertical repeat are independent preview-only state. Never bind them to `pbrUvTiling` or use them to rewrite source pixels/maps.
- Perspective Pins is a four-corner planar homography with inverse resampling; it is not a 3D camera control and does not guarantee seamless edges.
- Preserve PNG alpha through transforms and edge QA. Add regression tests and update root plus platform-specific bookmarks and feature indexes.

## Android compile regression guard — 2026-12-01

- Before changing `MainActivity.kt` Compose layout scopes, inspect the complete nested `TopWorkspaceBar()` structure. The confirmed CI failure at line 425 was caused by an extra closing brace immediately after the screen-rotation `IconButton`, prematurely closing the inner toolbar `Row` before the Appearance/About buttons.
- Keep the logo, rotation, Appearance and About controls inside the same inner `Row`; close each IconButton, Row, Surface and function exactly once.
- Do not attempt to fix this parser error by upgrading Gradle/JDK/AGP/Kotlin or changing signing. Runs #56 and #57 completed environment setup successfully and failed only at Kotlin compilation.
- After source repair, compile debug and release variants, then run the complete Android CI task list. Confirm a new run on the corrected commit before recording CI as green. See `BUILD_DIAGNOSTICS.md`.


## Current Android CI diagnosis — 2026-12-01

- Latest main run #59 on commit 258cace6cf0e2bb73cd74c8672d131d9a1ba5862 failed before Kotlin compilation: Maven Central returned HTTP 429 while Gradle downloaded Kotlin classpath artifacts, including kotlin-stdlib-jdk8 2.1.0 and kotlin-reflect 2.0.21. This is a dependency-resolution/network failure, not evidence of a new source compile error.
- Runs #56–#58 reported the historical TopWorkspaceBar parser error at MainActivity.kt:425. Current source was re-inspected: nested composable scopes close correctly at lines 418–424 and line 425 is blank. Do not reintroduce the extra brace or change toolchain versions to address the old parser error.
- Android CI now retries the Gradle task group up to three times only for transient HTTP 429/502/503/504 or common DNS/timeout/reset diagnostics, with 30s then 60s backoff. Deterministic compiler/test/lint failures exit immediately. gradle/actions/setup-gradle is the single cache owner.
- See docs/BUILD_DIAGNOSTICS.md. A retry policy is not proof of a successful build; verify a fresh full CI run before claiming green.


## Current Android unit-test compilation diagnosis — 2026-12-01

- The retry-enabled Run #60 reached Kotlin test compilation; Maven Central throttling was no longer the blocker. The failure is in SeamlessStudioTestSuite.kt, not the app's TopWorkspaceBar parser.
- HeightMapGenerator.generate accepts exactly (baseTexture, params); the test incorrectly passed a seed argument twice. The height generator is deterministic and does not consume a seed. Remove those named arguments.
- SeamBlender exposes blendSeams(source, params, onProgress?, isCancelled?), not blend(source, params). Tests must call the public blendSeams API.
- These test-source API mismatches are corrected on main. Run the full Android CI again and inspect any subsequent compiler/test failures separately. Do not claim CI green until tests, lint, APK/AAB assembly and signing verification pass.


## Shared material archive and Blender importer contract — 2026-12-02

- Before changing material package import/export, read `docs/SHARED_MATERIAL_FORMAT.md` and `docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md`.
- Treat `.ssmat` and `.zip` as two extensions for the same ZIP container and canonical manifest. Import by ZIP signature and internal structure, never by extension alone. A valid archive must continue to import after the user renames its extension.
- Preserve legacy Android ZIP import: root-level `Albedo.*`, `Normal.png`, `Displacement.png`, `Roughness.png`, `Metallic.png`, optional `material-settings.json`, `source_original.png` and `preview_tiled_3x3.png`.
- Android's canonical writer must produce one package structure for both extensions. Keep the reader backward-compatible with existing legacy ZIPs.
- The thumbnail is optional presentation data. Android should capture the real 360-degree PBR sphere to a transparent PNG through an off-screen RGBA GLES2 framebuffer; a capture failure must not block export. Blender must show a generic thumbnail fallback and still import the maps.
- Do not invent absent channels. Current Android generated output is Base Color/Albedo, Normal, Height/Displacement, Roughness and Metallic; AO, Emission and Bump are not currently generated.
- Keep archive parsing independent of Blender node creation. Use standard Principled nodes as a guaranteed fallback. Integrate Image Titan only after inspecting its real node identifiers and socket API; do not guess custom-node identifiers.
- Do not mark the feature complete until archive tests, Blender 3.6 import and Android device thumbnail tests pass. Update feature indexes and changelog with evidence.


## Android compile regression guard — PixelBuffer/Edit layer API (2026-12-02)

- Read the latest Android failure entry in `BUILD_DIAGNOSTICS.md` before modifying Edit-layer code.
- `PixelBuffer` now declares `fun deepCopy(): PixelBuffer = copy()` and `fun resized(targetWidth: Int, targetHeight: Int): PixelBuffer = resizeBilinear(targetWidth, targetHeight)` directly inside `class PixelBuffer` (with positive-dimension validation and the existing periodic bilinear sampler preserved), keeping stack-level `EditLayerStack.deepCopyBuffers()` and `EditLayerStack.resized()` separate.
- Preserve the existing periodic resize sampler for seamless tile buffers unless a separate, tested non-periodic resize is intentionally introduced.
- Regression coverage (`test49`–`test50` in `SeamlessStudioTestSuite.kt`) tests independent pixel-array ownership, same-size copy, target dimensions, periodic boundaries, alpha preservation, non-positive dimension rejection, `EditLayerStack.duplicateLayer()` / `deepCopyBuffers()` / `resized()`, and WIP/project layer manifest round-trips.
- Do not change Gradle/JDK/AGP/Kotlin/Android SDK or signing to address unresolved Kotlin symbols. Confirm both `:app:compileDebugKotlin` and `:app:compileReleaseKotlin` before running and reporting the full CI suite.
- CI run #46859233578 on `bd6cc1d9` was a source compile failure; source repair is applied locally, and fresh CI verification on the repaired commit is still required before claiming green.


## Android CI follow-up — PixelBuffer compile recovered, test49 assertion corrected (2026-12-03)

- Android CI run #126 on commit `991facd0843b4196bc05596c6c2b92ee5054f634` confirms both `:app:compileDebugKotlin` and `:app:compileReleaseKotlin` now pass. The earlier missing `PixelBuffer.deepCopy()` / `resized()` compile failure is no longer the current blocker.
- Run #126 fails later in `:app:testDebugUnitTest`, specifically `test49_pixelBufferDeepCopyAndResizedPeriodicAlphaOwnership` at `SeamlessStudioTestSuite.kt:1704`. The test incorrectly expected an upscaled pixel-centre sample to retain the exact alpha of one source row, and incorrectly treated first/last output pixel centres as equivalent seam coordinates.
- Preserve production `PixelBuffer.resizeBilinear()`: it samples periodic UVs at target pixel centres and uses premultiplied-alpha interpolation. Do not change the sampler to force the first and last output columns to match.
- Regression test correction: compare a representative resized output pixel with `samplePeriodicBilinear()` at the exact target pixel-centre UV; validate alpha remains within the fixture's source range; test periodicity using equivalent UVs (`u` and `u + 1`, including a negative coordinate) rather than comparing different pixel centres.
- Run #126 also reached lint and APK/AAB assembly tasks; the workflow remains failed because one JVM test failed, and the separate APK-signature verification step was skipped. A fresh full CI run is required after this test correction. See `BUILD_DIAGNOSTICS.md`.
