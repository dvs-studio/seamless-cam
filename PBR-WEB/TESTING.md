# PBR-WEB testing

## Build checks
From repository root: node PBR-WEB/tools/build-single-file.mjs. Check that dist/Seamless-Studio-PBR.html exists and contains inlined CSS, JavaScript and icons. Search the built file for unresolved build markers and external network URLs.

## Browser/file URL checks
- Open the exact dist file through file:// with network disabled.
- Import PNG, JPEG and WebP from disk.
- Replace the source repeatedly and confirm memory/object URLs are released.
- Generate each of five maps and inspect dimensions, alpha and edge wrap.
- Export a PNG and open it independently.
- Resize through compact phone width, tablet and desktop width.
- Test WebGL2 absent/context lost fallback.
- Import a MatCap and a 2:1 environment image; confirm modes are separate.
- Confirm no request to remote domains, no analytics and no ads.

## Algorithm checks
Pure functions should be deterministic for identical settings. Test wrapped edge samples, 1×1 images, small dimensions, large aspect ratios, transparent pixels, grayscale ramps and missing/invalid images. Add Android output fixtures before claiming parity.

## Status honesty
Build success is not browser validation. Browser file:// test is not GPU compatibility proof on all devices. Record browser and GPU used.