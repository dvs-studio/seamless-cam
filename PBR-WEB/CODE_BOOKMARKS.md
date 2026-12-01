# PBR-WEB code bookmarks — current and required symbols

## Existing starter entry points
- src/index.template.html — final semantic UI template; root index.html is generated output.
- src/app.js — importSourceFile, canvasFromImage, rebuildMaps, renderMapPreview, renderControls, selectChannel, downloadActiveMap, saveSession, loadPreviewImage, applyAppearance, initialiseUi.
- src/pbr-core.js — makeBaseColor, makeHeight, makeNormal, makeRoughness, makeMetallic, generateAll.
- src/gl-preview.js — PreviewRenderer, createSphere, perspective, makeTexture, setMaps, setMatcap, setEnvironment, draw, dispose.
- tools/build-single-file.mjs — one-file CSS/JS/icon embedding.

## Required future bookmarks
- src/app.js — workspace routing, command history, recovery snapshot, worker orchestration, progress/cancel, Edit repeat state, pin drag lifecycle, map export-all.
- src/pbr-core.js — crop/transform, alpha-aware resampling, homography solve/inverse, quad validation, Sobel/Scharr, levels/gamma and channel algorithms.
- src/gl-preview.js — createCube, createPlane, orthographic matrix, camera orbit/pan/zoom, tangent basis, normal mapping, POM, view-space MatCap, HDRI controls, PMREM, context restore/dispose.
- src/index.template.html — Edit workspace controls, full PBR tabs, generated icon slots, accessible state/status elements.
- assets/icons/*.png — generated icon masks; see ICON_GENERATION_SPEC.md.
- tools/build-single-file.mjs — root index and dist generation, PNG validation, marker and external-reference checks.
- tests/ — deterministic generator, homography, alpha and Android comparison fixtures.
