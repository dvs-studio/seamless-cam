# PBR-WINDOWS architecture

## Process and ownership
WPF is the application shell. It owns native menus, title bar, window state, navigation, property panels, file pickers, local project store, drag/drop integration, keyboard shortcuts, accessibility, theme settings and exports.

WebView2 hosts a local renderer only. The preview's HTML/JS/shader files are shipped inside PBR-WINDOWS/Assets/Preview. Use a local virtual host mapping such as https://seamless.local/preview/ backed by the product's own directory. That virtual host is mapped locally by WebView2 and must not resolve to the internet. Deny other navigation and new windows.

## Message bridge
Use versioned messages, e.g. { version: 1, type: 'setMaterial', payload: {...} }. Keep message types allow-listed: loadImage, setMaps, setPreviewMode, setCamera, setTheme, requestStatus. Validate payload dimensions, channels, numeric bounds and local asset IDs. JS should not receive arbitrary absolute filesystem paths or shell commands. WPF reads files and transfers bounded byte data or opaque session tokens.

## Rendering backend choice
First backend: bundled WebView2/WebGL2. Reasons: it provides a supported shader path without maintaining custom D3D9/OpenGL interop in the first version. This is a preview subsystem only; it does not make the application a browser app.

Keep an IPreviewRenderer boundary so later native Direct3D11 or OpenGL2 backends can be tested without rewriting WPF controls. D3D9 is a compatibility fallback candidate only if a measured need exists; do not support every backend in the first iteration.

## Data flow
Open dialog → validate file → bounded decode → immutable source model → independent map generators → map data → WPF 2D preview/export + WebView2 preview texture transfer. Camera, environment and lighting do not invalidate generated map pixels.

## Independent implementation
Reimplement the documented semantics here. Do not link Android/Kotlin or PBR-WEB code. The common .ssmat and PBR docs are specifications, not shared libraries.