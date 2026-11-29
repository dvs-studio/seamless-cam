# Android Compatibility & Hardware Support

## Supported API Levels

- **Minimum SDK**: API 24 (Android 7.0)
- **Compile & Target SDK**: API 36 (Android 16)
- **Graphics Baseline**: OpenGL ES 2.0 (`glEsVersion="0x00020000"`) — no Vulkan or OpenGL ES 3.0 requirement, no deprecated RenderScript.

## Version-Specific Guards

1. **Camera Permissions**: Runtime `CAMERA` permission requested before CameraX initialization; `android.hardware.camera` is declared `required="false"` so devices lacking a rear camera still install cleanly and can use Edit/PBR workspaces.
2. **Photo Picker & SAF Fallback**: `EditScreen` checks `ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)` before launching the Android Photo Picker, falling back automatically to `ActivityResultContracts.OpenDocument` on older API 24–29 builds.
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


## Image import and GL preview repair boundaries

Keep minSdk 24 and the Photo Picker/SAF URI grant model. The current Edit screen supports one PickVisualMedia ImageOnly result or one OpenDocument image/*. Its BitmapBridge decoder uses BitmapFactory; that does not guarantee every modern gallery format is supported.

Use ImageDecoder on API 28+ only for supported platform formats, with a BitmapFactory fallback for API 24–27. Test JPEG, PNG and WebP on the baseline; document HEIF/HEIC and AVIF availability by API/device. Where unsupported on API 24–27, show a clear message or add a justified compatible decoder. Add bounded sequential multi-import; do not load all full-resolution items into RAM. Persist an app-private copy of the active source.

Preserve GLES2. Do not require NPOT repeat universally. The current GL uploader distorts non-square textures to 512×512. Use GL_OES_texture_npot only when the runtime supports the required repeat wrapping; otherwise fit into a GLES2-safe backing allocation with periodic gutters and correct UV scale/bias.
