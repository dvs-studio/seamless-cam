# PBR-WEB — Seamless Studio offline PBR editor

A standalone HTML/CSS/JavaScript PBR editor, developed directly in this folder. It is independent of Android, PBR-WINDOWS and the root Vite/AI Studio shell.

## Run locally
Open PBR-WEB/dist/Seamless-Studio-PBR.html.
Regenerate it from editable source with: node PBR-WEB/tools/build-single-file.mjs
No package installation, development server, CDN or internet connection is required.

## Initial implementation scope
- Local source image import.
- Five channel tabs: Base Color, Normal, Height, Roughness and Metallic.
- A centred 2D map preview in the selected tab.
- A WebGL 3D material preview with Studio/MatCap/equirectangular image modes where supported.
- Browser-side map generation and local PNG download.
- A one-file packaging script.

The first map generators are an independent starter implementation, not an Android source port. Pixel parity must be measured against Android fixtures. The .ssmat archive, complete undo/redo, PMREM-quality HDRI and workspace presets remain tracked roadmap items.

## Offline and privacy
Images remain in the current browser session. There is no upload service, telemetry, analytics, ads SDK or remote font. Downloads are explicit user actions. This project has no GitHub Actions workflow.