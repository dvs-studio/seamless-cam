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
