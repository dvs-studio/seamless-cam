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

## Root index delivery requirement

The root PBR-WEB/index.html must be the generated, fully self-contained application, not a template. The editable template belongs at src/index.template.html. The build helper injects CSS into a style element, JavaScript into classic inline scripts and generated icon PNGs as data-URI masks, then writes root index.html and an identical dist copy. Both files must open by file:// when copied alone to a clean folder with networking disabled.
