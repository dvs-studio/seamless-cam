# Seamless Studio Android UI/UX redesign

## Layout rules

Use current window width and height, not device-name detection:
- Compact width <600dp.
- Medium 600–840dp.
- Expanded 840–1200dp.
- Large 1200–1600dp.
- Extra-large ≥1600dp.
- Compact height <480dp is common on landscape phones and must be considered separately.

A compact-height landscape phone is not automatically a tablet. Use the side dock only when available width and height can support its content; otherwise use a compact, usable fallback. Recalculate on rotation, split-screen and freeform resizing.

## PBR N-panel

Portrait:
- Collapsed handle at bottom; expand upward and collapse downward.
- Opaque surface, compact/medium/expanded detents.
- Keep selected map tab when panel closes; do not cover the entire editor by default.

Supported landscape:
- Two visible edge triggers, left and right.
- Both operate one panel instance. Left trigger means panel enters from left; right trigger means panel enters from right.
- Active-edge trigger closes the panel; opposite-edge trigger moves the same panel to the opposite edge.
- Panel has a semi-transparent surface only in landscape and remains readable against the 3D scene. Do not call alpha blending "backdrop blur".
- Include in-panel close action and preserve active channel.

## Tabs and 2D previews

Five current tabs: Base Color/Albedo, Normal, Height/Displacement, Roughness, Metallic. Horizontal scroll keeps all tabs accessible. Swipe may complement but not replace visible tab controls.

Each tab shows its own centred 2D preview, aspect-fitted by default, with pan/zoom, Fit and 1:1, checkerboard background for transparency, dimensions and source revision. Controls for the selected map appear below. Tab changes must not cause needless generator reruns or 3D context recreation.

## Camera and motion

Perspective is default; orthographic optional. FOV range 25–85 degrees, default 50 degrees. Camera changes do not mutate PBR maps and persist with material/WIP state. Trackball orbit and preview zoom are not material edits.

Recommended motion: about 225ms for mobile entrance and 195ms for exit, with decelerating entrance and accelerating exit. Tablet transitions may be roughly 30% longer for longer travel. Respect system animation scale/reduced motion. Do not reprocess textures as a side effect of opening a panel.

## Appearance

Five presets: Graphite Studio (default), Midnight Blue, Emerald Material, Bronze Atelier, Porcelain Light. Each theme specifies background, surface, elevated surface, divider, accents, primary/secondary text, muted text, status colours and on-accent contrast.

Appearance controls: artwork on/off, artwork opacity, custom accent colour. Default text colour is contrast-aware. A future manual text-colour override remains optional and defaults off. Artwork off must remove the image and use clean solid theme surfaces. Artwork on remains a subdued skin and cannot obscure texture previews.

## Typography and controls

Use SP typography and flexible content height. Body/control labels should generally be 13–16sp; tiny technical metadata may be smaller but not the primary way to operate a tool. 48 × 48dp touch targets are preferred. Keep system font scaling, long translations and accessibility labels in mind. Use monospace only for coordinates, dimensions and numeric fields.

## Required quality gates

Test small/large phones and 7–13 inch tablets in portrait and landscape; compact-height landscape; split-screen; increased font scale; TalkBack; left/right panel trigger; tab retention; preview aspect ratio; launcher icon; About intents; appearance persistence; renderer context loss.

## Planned, not yet claimed complete

Full undo/redo, lighting preset library, saved workspace layouts, before/after A/B view, advanced-control collapse, persistent help tooltips, MatCap/HDRI renderer modes and .ssmat interchange.
