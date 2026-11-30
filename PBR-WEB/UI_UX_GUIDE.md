# PBR-WEB UI/UX guide

Use the Android Material theme concepts without forcing the Android layout into a desktop browser. The web editor uses a dark graphite default, restrained accent, clear panel separation and keyboard-accessible buttons.

## Workspace
- Top bar: brand, Open image, Save session, Export active map, appearance selector.
- Main stage: 3D preview takes the dominant workspace area.
- N-panel: channel tab strip, selected channel's centred 2D texture preview, pixel size, then channel-specific controls.
- The tab strip scrolls horizontally when all tabs cannot fit; the active tab remains visible.
- Compact windows use a bottom controls drawer; wide windows use a right-side panel.

## Channel controls
Expose only the selected channel's controls. Show value and units beside sliders. Keep generation and export separate from preview lighting. Busy, stale and empty states must be visible.

## Appearance
Implement Graphite Studio, Midnight Blue, Emerald Material, Bronze Atelier and Porcelain Light. The interface artwork toggle must remove artwork entirely when off. Use design tokens for text, surfaces, borders, accent, warning and success. Derive text on custom accents by contrast, never assume white is always readable.

## Preview
2D images fit without stretching. Checkerboard is behind transparency only. 3D preview includes geometry, perspective FOV, reset camera, Studio/MatCap/HDRI mode and an explicit fallback state if WebGL2 is missing.

## Accessibility and motion
Use semantic buttons, accessible names, visible focus, keyboard tab order and sufficient touch sizes. Support reduced-motion preferences. Small elements may enter around 180–225ms; longer panel travel should use decelerating entry and accelerating exit. Keep the editor usable without animation.