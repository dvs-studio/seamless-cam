# Offline and file:// compatibility

The distributed file must be a self-contained HTML document. CSS, JavaScript, icons and any bundled presets are embedded. There is no service worker, localhost server, remote request or external dependency.

## Browser limitations
- file:// origin rules vary by browser. Do not use ES modules, fetch local sibling files or expect relative-resource requests to succeed.
- User-selected files can be read from a file input because the user grants access through the picker.
- Downloads use Blob/object URL + a user-clicked anchor; browser download settings still apply.
- IndexedDB/localStorage behaviour on file origins is browser-dependent; they are optional conveniences, never the sole save mechanism.
- A browser may refuse WebGL2 due to driver, policy or resource limits; preserve 2D editing and show a visible fallback.
- HDR/EXR decode support is not guaranteed. PNG/JPEG/WebP are the baseline image inputs.

## Packaging test
Build from a clean checkout, copy only dist/Seamless-Studio-PBR.html to another local folder, disconnect network and open it directly. No other project folder or source asset may be required.