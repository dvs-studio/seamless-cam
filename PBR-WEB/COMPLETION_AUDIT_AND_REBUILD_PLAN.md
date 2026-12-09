## Implementation update — 2026-12-09

The earlier audit's implementation backlog is superseded for the two features below. PBR-WEB now implements a second seam route named **Mirror Opposite Edges**, without removing multiscale blending. It uses mirrored opposite-side sampling, configurable source inset, bleed distance, opacity and softness, premultiplied-alpha compositing, corner blending and exact periodic edge equality. Its default inset and fade distance are both 30 px.

A collapsible pre-PBR Base Color panel now includes input/output black/white levels, gamma, hue, saturation and lightness. Only the derived Base Color map is regenerated from these settings. The original source is preserved for height, normal, roughness and metallic processing.

The single-file root and `dist` distributions have been regenerated identically. JavaScript parse validation and direct mirrored-edge runtime smoke checks passed. The checked-in test suite was extended; a full Node test-suite run and browser/WebGL2 offline acceptance remain outstanding.


# PBR-WEB — Source audit, incompleteness report and completion plan

> **Implementation Update (2026-12-02):** Phases 0–5 plus Edit Paint Layers (`EditLayerStack`, Layer Lock, Eraser, Clone Stamp, IndexedDB WIP recovery, editable JSON project save/load) have been implemented across `src/index.template.html`, `src/app.css`, `src/pbr-core.js`, `src/gl-preview.js`, `src/app.js`, `assets/icons/*.png` (40 Nano Banana 2.1 glyphs converted to `128x128` RGBA PNGs, `iconMasks=49` embedded), `tools/build-single-file.mjs`, and `tests/pbr-core.test.mjs`. All **12** unit test suites pass (`node PBR-WEB/tests/pbr-core.test.mjs`) and deterministic byte-identical builds (`PBR-WEB/index.html` === `PBR-WEB/dist/Seamless-Studio-PBR.html`, `sha256: be2b290cd1ff2695341b01395772be9055c10cc7e76776345f4760c1ff0e3850`) succeed cleanly. **Phase 6 (`file://` offline Chromium/Firefox browser & WebGL2 GPU session)** remains pending outside the headless Linux container.

Original audit basis below: source files on main at commit 258cace6cf0e2bb73cd74c8672d131d9a1ba5862 prior to the 2026-12-01 rebuild.

## Executive finding

The previous Web delivery was incomplete. It contained a basic page template, a small set of heuristic pixel functions, a single-sphere WebGL preview and a packaging script. It did not implement the full Edit workspace, full Android-derived channel controls, full material shader, displacement/POM, geometry/camera options, perspective pins, independent repeat preview, material archive, robust history/recovery or production icon set.

Current index.html is a template containing SINGLE_FILE_STYLES and SINGLE_FILE_SCRIPT markers. The existing build helper injects CSS/JS only into dist/Seamless-Studio-PBR.html and leaves root index.html incomplete. That is not an acceptable final deliverable. Root index.html itself must become the fully inlined standalone app, with an identical dist copy.

## What the current source actually contains

| Area | Current evidence | Audit status |
|---|---|---|
| Local image import | app.js accepts PNG/JPEG/WebP, file input, 48 MiB limit | Starter implementation |
| Image working size | canvasFromImage downsizes longest edge to 2048 | Partial; no full memory policy |
| Five maps | pbr-core.js generates Base Color, Normal, Height, Roughness and Metallic | Heuristic starter algorithms only |
| Channel controls | Three generic sliders per channel | Incomplete; not Android semantics |
| 2D map preview | One canvas displays selected channel | Partial; Fit and 1:1 both just redraw |
| Map export | Downloads only active map PNG | Partial; no export-all |
| Session save | Development JSON with embedded source data URL | Partial; no load/recovery and not .ssmat |
| Themes | Five CSS token sets exist | Partial; custom accent is shadowed by body theme rules |
| Artwork | CSS toggle/opacity exists | Partial; visual and accessibility checks absent |
| WebGL2 | GGX-like preview with one sphere and base/rough/metal textures | Incomplete |
| MatCap | Local image input and basic normal.xy lookup | Partial; not verified view-space mapping |
| HDRI | Local equirectangular image lookup | Partial; no roughness prefilter, exposure, rotation or intensity |
| Camera | Perspective matrix and horizontal model rotation | Incomplete; no orthographic, vertical orbit, pan or zoom |
| Meshes | createSphere() only | Incomplete; Cube and Plane absent |
| Normal map shader | Normal map generated but not sampled | Missing |
| Height/POM shader | Height map generated but not sampled; no POM | Missing |
| Edit workspace | No dedicated Edit workspace | Missing |
| U/V repeat preview | No independent horizontal/vertical Edit repeat | Missing |
| Transparent PNG tile workflow | Some source alpha survives canvas processing; no complete alpha-aware transform/warp path | Missing |
| Perspective Pins | No pin handles or homography solver | Missing |
| Undo/redo | No command history | Missing |
| .ssmat | No ZIP archive round-trip; shared root spec also absent | Missing |
| Autosave/recovery | No recovery workflow | Missing |
| Workspace presets | Not implemented | Missing |
| Tests | No PBR-WEB test suite or Android comparison fixtures | Missing |
| WebGL lifecycle | No context-lost/restored handling; incomplete disposal and no app teardown | Missing |
| Single-file delivery | Builder writes dist only; root index remains a marker template | Fails delivery requirement |
| Icons | Five hand-authored SVG placeholders; no Nano Banana 2.1 PNG family | Fails requested asset workflow |
| Browser verification | No recorded file:// offline test | Unverified |

## Confirmed source defects to fix

1. Custom accent cascade: applyAppearance writes --accent on documentElement. Each body[data-theme] selector declares its own --accent, so the theme-scoped value shadows the root custom value. Apply custom accent at the body/theme token scope and compute readable foreground contrast.
2. Zero-valued slider bug: makeBaseColor uses settings.saturation || 1. A valid saturation value of zero is replaced by 1. Use nullish/default validation, not truthiness, for numeric settings.
3. Fake Fit and 1:1 actions: both call renderMapPreview without changing zoom, scale or viewport transform. Implement real fit-to-view and one-source-pixel-to-one-screen-pixel.
4. Panel collapse styling: panelToggle toggles a collapsed class, but current CSS has no matching collapsed-state behaviour. Implement accessible collapse/expand state.
5. Map generation blocks the UI: rebuildMaps reads complete ImageData and generates all five maps synchronously for each slider interaction. Add worker/chunked processing, progress and cancellation, and invalidate only affected maps.
6. 3D preview omits two core maps: generated Normal and Height maps are not uploaded or sampled. Add tangent basis and normal mapping, then calibrated POM.
7. MatCap coordinate space: current shader uses N.xy after model transformation without a proper view-space normal transform. Implement a correct view-aligned lookup.
8. Environment mode is not full PBR IBL: it samples one equirectangular image directly and ignores roughness-aware prefiltering. Label preview-only until PMREM/prefiltered mips exist.
9. WebGL lifecycle: no context-lost/restored handlers, incomplete resource deletion and no teardown path from app.js. Add lifecycle tests.
10. Working image and save duplication: app stores a source canvas and a full data URL. Repeated large imports create avoidable memory pressure. Define one canonical source representation and bounded derived buffers.

## Required implementation phases

### Phase 0 — Honest, reproducible delivery
- Move editable HTML shell to src/index.template.html.
- Update tools/build-single-file.mjs to read the template and all local sources.
- Generate root index.html with CSS and JS injected inline; also write identical dist/Seamless-Studio-PBR.html.
- Embed each generated PNG icon as an inline CSS alpha mask.
- Fail build for missing icons, invalid PNG signature, non-square/oversized images, missing alpha channel, unresolved markers, external URLs or remaining local references.
- Do not call this phase complete while root index.html remains a template.

### Phase 1 — UI shell and icon production
- Generate all icons using Nano Banana 2.1 per ICON_GENERATION_SPEC.md.
- Implement complete Edit and PBR workspace navigation and toolbar actions.
- Make every button, tab, selector, slider, zoom action, reset action and dialog functional.
- Complete responsive phone/tablet/desktop layout, keyboard access and contrast handling.

### Phase 2 — Edit image workflow
- Implement local import, crop, rotate, scale and resolution controls.
- Implement independent U and V repeat preview with all four combinations.
- Implement transparent PNG checkerboard and solid background options.
- Implement Perspective Pins homography, validation, alpha-aware inverse resampling and apply/cancel.
- Preserve original pixels until explicit Apply; support undo/redo.

### Phase 3 — Pixel pipeline
- Port Android control semantics and algorithms independently.
- Add correct Base Color, Normal, Height, Roughness and Metallic settings.
- Keep data maps linear and Base Color sRGB. Preserve alpha where applicable.
- Add deterministic fixture tests and pixel-difference reports against Android output. Record algorithm versions and approved tolerances.

### Phase 4 — 3D renderer
- Add Sphere, Cube and Plane, correct UV/tangent basis and perspective/orthographic camera.
- Add orbit, pan, zoom, reset and fit.
- Upload and use all five maps in the shader.
- Implement normal mapping and visible POM relief. Test high-contrast height map on Plane at an oblique angle.
- Implement view-space MatCap and separate HDRI environment controls.
- Do not claim roughness-aware IBL until PMREM/prefiltered mips exist.

### Phase 5 — Material files and recovery
- Create missing root docs/SHARED_MATERIAL_FORMAT.md shared archive contract before .ssmat code.
- Implement secure .ssmat import/export and round-trip tests.
- Implement bounded undo/redo, grouped gestures, safe autosave and explicit recovery download/import.
- Keep preview-only state separate from material data.

### Phase 6 — Verification and release
- Build root index.html and dist copy from a clean checkout.
- Open both via file:// with network disabled.
- Copy each file alone to a clean folder and confirm no sibling-file dependency.
- Test browser sizes, WebGL2 fallback, context loss/restoration, large image processing, alpha and GPU resource release.
- Update feature index, bookmarks, changelog, engine docs and this audit with actual evidence.

## Completion definition

The application is complete only when full Edit and PBR workflows are implemented, all channel controls have correct semantics, generated icons are integrated, .ssmat and recovery work, root index is fully inlined, deterministic tests pass and exact output is verified via file:// with network disabled. A successful Node packaging command alone is not feature completion.

## 2026-12-01 import interaction correction
Source inspection found that image decoding existed but the UI relied on hidden-input label activation and had no drag-and-drop event path. The correction uses explicit buttons to activate the native file picker, adds one shared drop handler for both preview viewports, prevents browser navigation when files are dropped, resets the input so the same file can be selected again, and reports validation/decode errors in the status bar. This is source implementation; desktop browser and Android device verification remains pending. Regenerate the standalone HTML with `node PBR-WEB/tools/build-single-file.mjs` after source changes.

## Standalone icon packaging resolution (2026-12-02)
The previous 2026-12-01 snapshot noted omitted icon slots in a Contents API rebuild; running `node PBR-WEB/tools/build-single-file.mjs` twice locally has now restored all **49** `.icon-mask` spans (`dataSlots=0`, `httpUrls=0`) in byte-identical `PBR-WEB/index.html` and `PBR-WEB/dist/Seamless-Studio-PBR.html` (`sha256: be2b290cd1ff2695341b01395772be9055c10cc7e76776345f4760c1ff0e3850`).
