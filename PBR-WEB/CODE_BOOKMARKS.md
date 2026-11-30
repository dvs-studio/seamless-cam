# PBR-WEB code bookmarks

Symbol names, not line numbers, are the durable references.

- index.html — main DOM and accessibility identifiers.
- src/app.css — :root theme tokens; .workspace responsive grid; .n-panel; mobile breakpoints.
- src/app.js — state; initialiseUi(); importSourceFile(file); rebuildMaps(); renderMapPreview(); renderControls(); downloadActiveMap(); saveSession(); setStatus(message).
- src/pbr-core.js — clamp01(value); sampleLumaWrapped(data,width,height,x,y); makeBaseColor(source,settings); makeHeight(source,settings); makeNormal(height,settings); makeRoughness(source,settings); makeMetallic(source,settings).
- src/gl-preview.js — PreviewRenderer; createSphereMesh(); compileShader(); createProgram(); uploadTexture(); setPreviewMode(mode); setMaps(maps); draw().
- tools/build-single-file.mjs — reads HTML, CSS, JS and SVG icons, then writes the self-contained output.

After moving or renaming a symbol, update this file and FEATURE_INDEX.md in the same change.