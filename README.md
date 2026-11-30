# Seamless Studio

Seamless Studio is a native Android texture-capture, seamless-image editing and PBR material-authoring application. The Android product uses Kotlin, Jetpack Compose, CameraX and OpenGL ES 2.0. This repository also contains two intentionally independent PBR products: an offline single-file HTML editor and a native Windows WPF application.

The products share a documented feature contract and material interchange specification. They do not share executable application source, runtime dependencies or build pipelines.

## Android application features

### Capture
- CameraX capture with a tiled 3 × 3 live inspection view.
- Capture pause/resume, aspect ratio, framing and orientation-aware review.
- Non-destructive crop, transform, scale, rotate and position workflow.
- Local image import and full-resolution source handling.

### Seamless editing
- CPU image-processing pipeline is the canonical source for final material pixels.
- Seam blending, periodic deformation, tileable noise and image transform tools.
- Source/revision tracking to identify stale generated maps.
- Local WIP recovery.

### PBR Material Studio
- Five current generated maps: Albedo/Base Color, Normal, Displacement/Height, Roughness and Metallic.
- Dedicated channel settings and regeneration controls.
- Interactive GLES2 preview: Cube, Sphere and Plane; GGX microfacet shading, Schlick Fresnel, studio lighting, parallax occlusion mapping, orbit and 1×–4× UV tiling.
- Perspective default; optional orthographic mode; adjustable and persisted FOV.
- Responsive N-panel: portrait bottom sheet; landscape left/right dual triggers control one translucent panel.
- Per-channel centred 2D preview with zoom/pan, fit-to-view, checkerboard and pixel dimensions.
- QA inspection, individual map export and full material ZIP export.

### Projects and interface
- Recoverable work-in-progress and saved material projects.
- Five appearance presets: Graphite Studio, Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light.
- Artwork skin toggle/opacity/accent settings.
- About dialogue with creator and support contacts.
- Device-adaptive phone/tablet layout.

MatCap, true equirectangular HDRI/roughness-prefiltered environment lighting, complete undo/redo, workspace presets and .ssmat interchange are shared roadmap items until implementation and tests are complete.

## Independent PBR applications

| Directory | Application | Build |
|---|---|---|
| PBR-WEB/ | Standalone offline HTML/CSS/JS PBR editor | Direct development; no GitHub Actions |
| PBR-WINDOWS/ | Native C#/.NET WPF app with local WebView2/WebGL preview | Own manual workflow, disabled by default |

The root src/, package.json and Vite setup are a separate AI Studio shell. Do not reuse it as PBR-WEB.

## Build Android

Requirements: JDK 17, Android SDK 36, Gradle wrapper 8.13, AGP 8.10.1, Kotlin 2.2.10. Run at the repository root:

    ./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease

CI builds and tests the Android project only. CI does not prove camera behaviour, launcher visuals, touch ergonomics or GLES rendering on physical hardware.

## Project documentation

Read AGENTS.md and docs/PROJECT_BOUNDARIES.md first. Cross-platform behaviour is defined in docs/CROSS_PLATFORM_PBR_SPEC.md; portable material files are defined in docs/SHARED_MATERIAL_FORMAT.md. Each independent application has its own AGENTS.md, project map, architecture, feature index, code bookmarks and changelog.

## Security and privacy

The repository is currently in its existing visibility state; do not change it. The owner may choose private visibility later. Do not introduce advertising, analytics, telemetry, remote asset loading, external scripts or cloud uploads without explicit approval. Keep all local media on-device unless the user explicitly exports it. Do not commit production signing keys.
