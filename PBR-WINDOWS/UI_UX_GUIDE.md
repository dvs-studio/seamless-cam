# PBR-WINDOWS desktop UI/UX guide

Use a professional Windows Material-inspired appearance that works with mouse, pen and touch. Main surfaces should be layered and clear; use material translucency selectively, never behind dense text or map previews.

## Main layout
- Native WPF title bar/menu and top command toolbar.
- Dominant central 3D viewport hosted by local WebView2.
- Optional left source/project browser.
- Right material N-panel with horizontally or vertically navigable channel tabs, selected channel's centred 2D preview and controls.
- Bottom status strip for current source, map size, renderer and generation state.
- Panels can dock/collapse independently. Save named workspace presets.

## Five themes
Graphite Studio (default), Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light. Theme tokens include background, surface, elevated surface, border, accent, text, muted text, warning and success. Custom accent text must be contrast-aware.

## Artwork skin
Optional image skin with opacity. When disabled, layout reverts to pure theme tokens without empty image containers. Artwork remains decorative and behind all task controls.

## PBR N-panel
On desktop default dock is on right. Width resizable. Channel tabs always accessible; selected channel's 2D map preview remains centred and aspect-fitted above its controls. Checkerboard previews alpha. Keep 3D view dominant.

## Tool interaction
Use standard WPF keyboard navigation, clear menus, tooltips, 48px-class touch targets where touch is supported, high-DPI layout, scalable text and meaningful automation peers. Keep file actions in WPF rather than passing filesystem access into WebView2.

## Motion
Panel docking uses short, interruptible transitions. Avoid animating full map textures. Respect Windows reduced-motion preference. Selection and generation states use subtle fades/progress, not distracting looping animation.

## 3D preview lighting and environment controls — 2026-12-13

- Keep Base Color as the visible material albedo over the entire Sphere/Cube/Plane. Environment modes never replace the base-colour map.
- Provide separate **MatCap Influence** and **HDRI Influence** sliders. Keep HDRI exposure/rotation separate from contribution strength. At zero influence, show the ordinary material under Studio lighting.
- Add **Studio Lighting: Auto / Manual**. Manual mode displays selectable Key, Fill and Rim lights, each with a colour/tint control and intensity control, plus Reset.
- When a light is selected, a swipe/drag in the 3D viewport rotates that light around the model. While this gesture is active it must not also orbit the camera. With no selected light, the current camera orbit gesture remains unchanged.
- Make the selected light obvious and offer precise non-gesture controls; support mouse, pen and touch, pointer capture, cancel and keyboard access. Preview adjustments do not modify material maps.

## Camera capture interaction

Local camera and IP webcam capture are source-level features, not hardware-verified. Keep camera controls explicit: start, stop, device/source selection, capture/snapshot, visible permission/error status and release resources on close. A failed camera must not block the rest of the WPF workspace.
