# Android Compatibility & Hardware Support

## Supported API Levels

- **Minimum SDK**: API 24 (Android 7.0)
- **Compile & Target SDK**: API 36 (Android 16)
- **Graphics Baseline**: OpenGL ES 2.0 (`glEsVersion="0x00020000"`) — no Vulkan or OpenGL ES 3.0 requirement, no deprecated RenderScript.

## Version-Specific Guards

1. **Camera Permissions**: Runtime `CAMERA` permission requested before CameraX initialization; `android.hardware.camera` is declared `required="false"` so devices lacking a rear camera still install cleanly and can use Edit/PBR workspaces.
2. **Photo Picker & Unrestricted SAF Multi-File Fallback**: `EditScreen` checks `ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)` for Photo Picker multi-select (`PickMultipleVisualMedia`) and provides `ActivityResultContracts.OpenMultipleDocuments` (`arrayOf("*/*")`) both as a direct *"Browse Files (Any Name / Format)"* action and as the API 24–29 fallback so images stored without file extensions or with generic provider MIME types (`application/octet-stream`) remain selectable.
3. **Export Storage (MediaStore vs. Legacy)**:
   - API 29+ (`Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q`): Writes PNG/ZIP files via scoped `MediaStore.Images` / `MediaStore.Downloads` with `IS_PENDING` atomic publishing (zero storage permissions required).
   - API 24–28: Supports both Storage Access Framework (`CreateDocument`) and legacy public `Pictures`/`Downloads` output with `maxSdkVersion="28"` manifest declaration.
4. **4K Export Memory Protection**: `BitmapBridge.supports4096Export(context)` inspects `ActivityManager.isLowRamDevice` and `memoryClass`, automatically capping 4096 × 4096 requests to 2048 × 2048 on constrained devices to avoid `OutOfMemoryError`.
5. **Adaptive Window Layout**: `PbrScreen` uses `BoxWithConstraints` window dimensions (`maxWidth >= 720.dp` or landscape `maxWidth >= 600.dp`) rather than hardcoded device model lists, supporting phones, tablets, and foldables smoothly without losing editor state.
6. **Android 14+ Release APK Signing Fallback**: Release APKs use explicit release keystore properties when supplied; otherwise the local Gradle build uses the standard debug signing config unless `-PRELEASE_UNSIGNED=true`. CI creates a temporary PKCS12 test certificate when production signing secrets are absent and verifies APK certificates with `apksigner` after successful packaging. This is test signing, not a production identity.
7. **Runtime Orientation Toggle Under `configChanges`**: `MainActivity` toggles `SCREEN_ORIENTATION_PORTRAIT` and `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`; the manifest handles `orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden` so OpenGL surfaces, CameraX bindings, and staged capture buffers can survive rotation.

## Upgrade and signing identity

Android package upgrades require the installed package and incoming package to be signed with the same signing identity. CI's ephemeral test certificate changes between runs, so a CI test APK is not guaranteed to install over a prior CI build. For a clean test installation, uninstall the previous test-signed app first. For an actual user upgrade, use the same persistent production keystore that signed the installed app. Never commit keystores or passwords.

## CI verification note — 2026-11-29

Android CI run #12 passed on commit `0fd4a10ecfc6b7c1803454ecabc897b988f5811b`. It completed the 20-test JVM suite, lint, debug/release APK packaging, release AAB packaging, and `apksigner verify` for both APKs. Both APKs verified with APK Signature Scheme v2. The workflow uploaded eight build/report files (artifact ID `15310509494`, 48,622,813 bytes). This confirms the CI test-signing flow only; the generated certificate is ephemeral and is not a production upgrade identity. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).


## Image import & GLES2 compatibility — implemented architecture (2026-11-30)

1. **Unrestricted Multi-Format Decoding (`BitmapBridge` + `ImageFormatInspector`):**
   - `content://` URIs are spooled **once** to an app-private seekable temp cache file (deleted in `finally`), avoiding multi-open failures on one-shot document/cloud `ContentProvider` streams.
   - `ImageFormatInspector` identifies magic bytes across JPEG, PNG, WebP, GIF, BMP, ICO, WBMP, HEIF/HEIC, AVIF, and TIFF/DNG while ignoring generic/misleading `"application/octet-stream"` or extension mismatches, and returns `shouldAttemptPlatformDecode(...) == true` unconditionally so any image decodable by Android works regardless of filename or extension.
   - On API 28+, `BitmapBridge` attempts `ImageDecoder.decodeBitmap` first and **falls back automatically** to `BitmapFactory` + single-pass `ExifInterface` orientation normalization (which is also the primary path on API 24–27). Wide/hardware bitmaps are safely normalized to `ARGB_8888` (with a `Canvas` draw fallback).
   - Multi-image batches import sequentially into app-private WIP/project storage so RAM remains bounded to one active decoded bitmap at a time; if trailing items fail, the last successfully decoded image still promotes cleanly to Edit.
2. **Aspect-Preserving GLES2 Textures (`GlTextureLayout`):**
   - Preserves GLES 2.0 baseline (`glEsVersion="0x00020000"`) without requiring universal NPOT `GL_REPEAT`. Non-square sources fit within runtime `GL_MAX_TEXTURE_SIZE` or use GLES2-safe POT backing with periodic edge gutters and calibrated UV scale/bias (`SeamlessPreviewRenderer` & `PbrMaterialRenderer`), surviving GL context loss via automatic CPU map re-upload.
3. **Device verification scope:** While pure-JVM tests (`test21`, `test34`) cover layout math and container inspection, Photo Picker/SAF provider quirks, OEM hardware codecs (HEIF/AVIF/DNG), CameraX capture alignment, and physical `GLSurfaceView` context loss still require on-device testing on API 24 and API 34+ hardware. See [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).



## 2026-11-30 — adaptive phone/tablet workspace rules

Use available application window dimensions, not device-model checks. Android width breakpoints: compact below 600dp, medium 600–840dp, expanded 840–1200dp, large 1200–1600dp and extra-large at/above 1600dp. Height matters too: compact height below 480dp describes almost all phone landscape windows. A medium-width/compact-height window is not automatically a useful two-pane tablet layout.

Keep touch controls near or above 48 × 48dp. Use scalable SP text and flexible/scrollable containers so accessibility font scaling does not crop labels. Do not compress icon controls below usable sizes to fit the tab strip.

The PBR N-panel opens from the bottom in portrait and from either side in supported landscape. Landscape is translucent; portrait is opaque. A compact-height phone may use a compact fallback rather than an unusably narrow full-height dock. Recalculate when rotating, split-screening or resizing.

Device acceptance matrix: small/large phones and 7–13 inch tablets in both orientations; compact-height landscape; split-screen where supported; enlarged fonts; TalkBack labels; trigger hit targets; selected tab preservation; camera setting persistence; centred map previews.


## Shared material ZIP / .ssmat export and transparent sphere thumbnail — planned (2026-12-02)

- The current Android exporter in `MaterialExporter.kt` writes a legacy ZIP containing root-level `Albedo.*`, `Normal.png`, `Displacement.png`, `Roughness.png`, `Metallic.png`, and optional `material-settings.json`, `source_original.png`, and `preview_tiled_3x3.png`. Do not describe this legacy archive as canonical `.ssmat` yet.
- Planned export options: branded `.ssmat` and standard `.zip`. Both must use the same canonical writer, manifest and internal paths; only the outer extension changes.
- Planned import compatibility: Android and the Blender add-on must read both canonical packages and legacy Android ZIPs, regardless of whether the user renames `.zip` to `.ssmat` or vice versa.
- Planned thumbnail: capture the actual 360-degree PBR sphere from `PbrMaterialRenderer` using an off-screen RGBA framebuffer on the GL thread. Keep the background transparent, save `preview/thumbnail.png`, restore GL state and release resources. The visible surface currently clears with an opaque background, so transparent off-screen rendering is a new feature, not an existing capability.
- Thumbnail capture is optional and must not block package export. Blender uses a generic fallback when the thumbnail is missing or invalid.
- Detailed implementation, security limits, schema, legacy aliases and acceptance tests: [docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md](docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md) and [docs/SHARED_MATERIAL_FORMAT.md](docs/SHARED_MATERIAL_FORMAT.md).
