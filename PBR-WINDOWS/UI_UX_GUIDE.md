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