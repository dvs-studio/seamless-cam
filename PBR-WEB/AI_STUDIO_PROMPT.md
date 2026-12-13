# Google AI Studio / coding-agent prompt — complete PBR-WEB from the incomplete starter

Act as a senior graphics engineer, browser image-processing engineer and offline-first application architect. Complete the real Seamless Studio PBR editor in PBR-WEB. The current starter app is incomplete. Do not simply restyle it, clone the small prototype, or return a screenshot/mock-up.

## Read first
Read PBR-WEB/AGENTS.md, COMPLETION_AUDIT_AND_REBUILD_PLAN.md, ICON_GENERATION_SPEC.md, ARCHITECTURE.md, FEATURE_INDEX.md, CODE_BOOKMARKS.md, PBR_ENGINE.md, UI_UX_GUIDE.md, FILE_FORMATS.md, OFFLINE_COMPATIBILITY.md, SINGLE_FILE_BUILD.md, TESTING.md and SECURITY.md. Then read root AGENTS.md, docs/PROJECT_BOUNDARIES.md, docs/CROSS_PLATFORM_PBR_SPEC.md, docs/PBR_FEATURE_EXTRACTION.md and docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md.

The root shared .ssmat specification is referenced by older notes but absent from the current tree. Create the shared archive contract before implementing .ssmat. Do not invent incompatible Web-only archive semantics.

## Product boundary
Work only in PBR-WEB and root shared-format documentation. Do not change Android, PBR-WINDOWS, root React/Vite, root Gradle or unrelated applications. Do not create GitHub Actions for PBR-WEB.

## Non-negotiable final delivery
The previous Web delivery was incomplete because root index.html remained a marker template and only dist output was inlined. Correct this.
- Maintain editable HTML template at PBR-WEB/src/index.template.html.
- Maintain editable CSS/JS modules in PBR-WEB/src/.
- Generate fully functional PBR-WEB/index.html with entire CSS embedded in a style element and all JavaScript embedded in classic inline script tags.
- Also generate dist/Seamless-Studio-PBR.html with the same contents.
- Embed every referenced generated icon PNG into the HTML as inline data-URI CSS mask. No local sibling assets may be needed at runtime.
- Root index.html must open directly by file:// when copied by itself to another folder, with network disabled.
- Do not claim completion while root index is a template or while a button/tab/slider is inert.

## Icons — use Nano Banana 2.1
Generate the complete icon family described in ICON_GENERATION_SPEC.md. Create a master style reference and generate each icon individually with it. Use transparent RGBA PNG, one monochrome glyph, consistent stroke/scale/negative space, no text, no background tile and no shadow. Verify alpha and optimize production files. Do not substitute emoji, icon fonts, hand-authored SVG or Unicode symbols. Use icon names from the specification and ensure every referenced slot has a matching PNG.

## Build a complete two-workspace editor

### Edit workspace
- Local PNG/JPEG/WebP import, image dimensions and colour information.
- Non-destructive crop, rotate, scale, pan, zoom and fit.
- Independent horizontal U/X and vertical V/Y repeat switches with all four combinations.
- Tile grid preview drawn in viewport, not by generating a huge repeated bitmap.
- Alpha-preserving PNG pipeline, checkerboard/solid background choices and correct compositing.
- Four-corner Perspective Pins tool with TL/TR/BR/BL handles, guides, aspect lock, output dimensions, reset/fit/apply/cancel and undo.
- Stable homography solve and inverse resampling, alpha-aware reconstruction and validation for convex/non-degenerate quadrilaterals.
- Perspective correction applies to one planar surface and must not be sold as automatic seamless-edge repair.

### PBR workspace
- Five tabs: Base Color, Normal, Height, Roughness and Metallic.
- Selected tab contains its own centred 2D map preview above its controls.
- Full control groups and semantics from Android PbrScreen.kt and processing classes; do not reduce to three generic sliders.
- Base Color: hue, saturation, lightness, levels, gamma.
- Normal: strength, detail, smoothing, contrast, invert green, OpenGL +Y / DirectX -Y, Sobel / Scharr.
- Height: scale, midpoint, contrast, brightness, levels, detail, smoothing, invert.
- Roughness: base, contrast, fine/large variation, highlight adjustment, smoothing/invert.
- Metallic: amount, mask strength, threshold, contrast, variation.
- Show output dimensions, generation state, progress, stale/dirty state, reset controls and meaningful errors.
- Export selected map and all five maps as PNG with correct colour-space and alpha semantics.

### 3D preview
- Sphere, Cube and Plane mesh selector; all have valid UVs/normals and Plane has subdivisions for useful POM preview.
- Perspective default, Orthographic optional, adjustable FOV, orbit in both axes, pan, zoom and reset.
- GGX/Fresnel preview uses all five maps. Current shader omits Normal and Height and is incomplete.
- Implement tangent-space normal mapping and visible POM relief. Test with high-contrast height image on Plane at an oblique angle. Zero relief must match baseline.
- POM is texture-space parallax and does not change silhouette. Keep preview sample quality separate from map/export resolution.
- MatCap is a view-space normal lookup and stylised reflection mode.
- HDRI is a separate equirectangular environment mode with exposure, rotation and intensity. Add prefiltered roughness mips/PMREM before claiming full roughness-aware IBL; otherwise label preview-only.
- Handle WebGL2 unavailable, shader compile failure, context loss/restoration, resize, hidden tab, image replacement and full GPU cleanup. 2D workflow remains usable without WebGL2.

### Appearance and interaction
- Graphite Studio, Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light.
- Complete colour tokens, optional artwork skin toggle/opacity and editable accent.
- Fix accent cascade so custom accent wins over theme declarations; compute readable foreground contrast.
- Wide layout: right N-panel. Phone layout: expandable bottom drawer. Channel tabs scroll horizontally.
- Semantic accessible controls, keyboard focus, reduced motion, adequate touch sizes and no dead buttons.
- Implement real Fit and 1:1 zoom; do not wire both to same redraw function.

### Material project and recovery
- Create missing root shared .ssmat format specification first.
- Implement secure versioned ZIP import/export with manifest, five relative map paths, dimensions, colour-space metadata, normal convention, checksums, settings, preview state and optional MatCap/HDRI assets.
- Reject path traversal, absolute paths, duplicate names, symlinks, excessive entries, huge expanded size, suspicious compression ratios, bad hashes and extreme image dimensions.
- Unknown required major version fails clearly; unknown optional metadata is preserved.
- Implement command-based undo/redo, grouped slider drags, bounded memory and safe autosave/recovery. Storage on file:// is optional only; explicit local project save/restore must work.

## Engineering rules
- Plain HTML/CSS/JavaScript, Canvas2D and WebGL2; no React build and no npm runtime.
- No remote scripts/styles/fonts/CDNs, third-party network APIs, analytics, telemetry, ads or background uploads. The only proposed network exception is a user-entered local IP camera endpoint after explicit consent, subject to CORS/mixed-content limits and the local-camera security policy.
- Use workers or chunked processing for large images. Keep pixel functions deterministic and independent from DOM.
- Zero is a valid slider value; do not use truthiness defaults that silently replace zero.
- Keep material data separate from camera/lighting/display state.
- Release object URLs, ImageBitmap, canvases, GPU textures, buffers and programs when replaced or disposed.
- Treat user images and archives as untrusted inputs.

## Tests and completion evidence
- Unit-test every map generator, homography and alpha-aware resampler.
- Test 1×1, non-square, transparent, gradient, high-frequency, wrapped-edge and large images.
- Add Android-generated fixtures and report pixel-difference tolerances; do not claim parity without recorded comparisons.
- Test POM visually on a high-contrast Plane at an oblique camera.
- Build root index and dist; assert all CSS/JS/icons are embedded, no markers remain, no external URL exists and no local runtime reference remains.
- Open both files via file:// with network disabled; test Chromium and Firefox, desktop/tablet/phone, WebGL2 unavailable and context restore.
- Update AGENTS, feature index, bookmarks, changelog, engine docs and test records.
- Report implemented, tested, browser-verified and still-missing items separately. Do not claim a feature merely because a prompt or documentation mentions it.


## Optional camera input expansion — proposed, not implemented

Add a local **Camera** source based on `navigator.mediaDevices.getUserMedia()`: explicit user-started permission, camera selection, local `<video>` preview, capture-to-canvas into the existing Edit/PBR pipeline, Stop/release and clear denied/unavailable/disconnected states. Do not request audio, upload the stream or ask permission on page load.

Also specify an optional **IP Camera** address field for user-entered snapshot/MJPEG HTTP(S) endpoints, with explicit Connect/Disconnect, in-memory-only credentials and CORS-readable frame capture. Do not perform LAN scanning. Explain that CORS may allow an image to display but still prevent canvas pixel readback; HTTPS pages can be blocked from insecure HTTP camera endpoints by mixed-content policy; RTSP does not play directly in normal browser APIs and requires a user-provided WebRTC/browser-compatible gateway. Preserve manual snapshot-file import and the existing offline editor when camera access is unavailable.

See the camera proposal in `PBR-WEB/ARCHITECTURE.md`, `SECURITY.md` and `TESTING.md`. This is a recommended extension only; do not mark it implemented until browser/device testing passes.
