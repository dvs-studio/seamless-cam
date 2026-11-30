# PBR-WINDOWS testing

## Automated
- Unit-test material settings validation, archive paths, numeric limits, normal-channel conversion and settings version migrations.
- Test the bridge schema parser with valid, missing, oversized and unknown-version payloads.
- Validate all .ssmat archives before allocating decoded textures.

## Manual Windows test matrix
- Clean Windows x64 machine with WebView2 Runtime present and absent.
- WebGL2 available, disabled by policy, and context-loss/recovery.
- Integrated GPU and discrete GPU; high-DPI 100%, 150%, 200%.
- Keyboard-only, mouse, pen/touch and Windows text scaling.
- Source PNG/JPEG/WebP, very large images, corrupt file and mismatched extension.
- MatCap import and environment image import; verify modes are distinct.
- Project save/reopen, missing map, checksum mismatch and malformed archive.
- Resize, maximize, monitor switch, sleep/resume and app restart.

## Parity
Compare per-channel output against Android fixture images. Report dimensions, color space, normal convention, algorithm version and numerical tolerance. Matching control labels are not parity proof.

Do not mark WebView2/GPU tests complete unless run on Windows with the named runtime and driver.