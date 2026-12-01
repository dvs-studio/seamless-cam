# PBR-WEB — Nano Banana 2.1 icon generation specification

## Asset goal
Generate a coherent production icon family for Seamless Studio PBR. These are small functional controls in a technical material editor. They must read clearly at 16–24 CSS pixels, remain recognisable at high DPI and inherit currentColor.

Use Google Nano Banana 2.1 for artwork. See the official [DeepMind image prompt guide](https://deepmind.google/models/gemini-image/prompt-guide/) and [Nano Banana 2.1 model page](https://gemini.google/overview/image-generation/).

## Shared visual language
- Square 1:1 canvas.
- Generate a 1K master PNG per icon, then produce tightly cropped 128×128 or 256×256 production PNG.
- Actual transparent RGBA background; no coloured tile, badge, card, frame or background circle.
- One centred, single-colour near-black glyph. Build uses alpha as CSS mask, so UI applies currentColor.
- Geometric, precise, restrained studio-tool iconography: consistent 2.5–3 px apparent stroke at 128 px output, rounded joins/ends, simple silhouette and balanced negative space.
- Glyph occupies 72–78% of canvas with equal optical safe padding.
- Consistent 24-unit grid, stroke width and corner radii. Details must survive 16 px rendering.
- No words, letters, numerals, labels, watermark, signatures, mock UI, gradients, shadows, bevels, 3D extrusion, texture, glow or particles.
- Never generate a sheet of multiple production icons. Each icon is a separate image file with one glyph only.

## Master style-reference prompt
Generate one square visual style-reference board showing a curated set of simple monochrome interface glyphs for a premium offline PBR texture editor. Use precise geometric line/silhouette symbols, consistent stroke weight, rounded joins, restrained technical character and generous negative space. Include visual examples of import, save, export, orbit, sphere, cube, plane, normal map, height relief, colour palette and perspective pins. This board is a style reference only, not a production sprite sheet. Do not include text, letters, numbers, labels, UI panels, coloured tile backgrounds or shadows. Use the same visual language for every later individually generated icon.

## Per-icon generation template
For each icon below, generate one separate square PNG with an actual transparent RGBA background. Create only the named glyph. Match the supplied master style reference exactly: same stroke weight, line caps, corner treatment, optical scale, monochrome near-black glyph, clean vector-like edges and 72–78% safe-area occupancy. Keep the symbol centred and readable at 16 px. No text, labels, letters, numbers, border, tile, badge, background, shadow, gradient, bevel, 3D rendering or extra symbols. Do not combine multiple icons.

## Required icon catalogue

| File name | Visual description |
|---|---|
| open.png | Open-folder silhouette with a small upward import arrow entering the folder; arrow must not obscure folder outline. |
| save.png | Classic save/document silhouette with a small inset storage detail; no lettering. |
| export.png | Clear upward/outward arrow leaving a shallow tray; distinct from import. |
| palette.png | Artist palette outline with three large paint wells and thumb opening; avoid tiny dots. |
| chevron.png | One broad downward chevron for panel collapse/expand; no double arrow. |
| close.png | Simple X formed by two equal rounded diagonal strokes. |
| undo.png | One curved left-pointing return arrow with a clear tail. |
| redo.png | Mirrored curved right-pointing return arrow. |
| reset.png | Circular reset arrow around a small central dot; not a clock face. |
| fit.png | Four corner brackets pointing inward around a small central square. |
| one-to-one.png | Two balanced pixel-grid squares aligned as a one-to-one scale symbol; no written numbers. |
| orbit.png | Small sphere with elliptical orbit ring and one orbiting node. |
| zoom-in.png | Magnifying glass with a large plus sign inside. |
| zoom-out.png | Magnifying glass with a large minus sign inside. |
| perspective.png | Rectangular frame whose parallel edges converge toward a central vanishing point. |
| orthographic.png | Rectangular frame with parallel projection guides that remain parallel; distinct from perspective. |
| sphere.png | Simple shaded-free latitude/longitude wireframe sphere. |
| cube.png | Clean isometric wireframe cube with three visible faces. |
| plane.png | Flat rectangular plane in slight isometric view with a simple UV grid. |
| base-color.png | Single filled swatch inside a simple square outline; mask remains monochrome. |
| normal.png | Small tilted surface patch with one normal arrow rising from its centre. |
| height.png | Stepped height profile or contour stack with one upward relief arrow. |
| roughness.png | Surface split into smooth and rough halves using broad simple lines, not noise texture. |
| metallic.png | Simple metal ingot/bar with two broad highlight facets; no realistic reflection. |
| crop.png | Four crop-corner brackets around a rectangular image area. |
| transform.png | Square with four outward corner handles and a central pivot point. |
| perspective-pins.png | Four-corner quadrilateral with four distinct circular pins at TL/TR/BR/BL, joined by guide edges. |
| pin-corner.png | One large circular draggable pin attached to a short corner guide; legible small. |
| checkerboard.png | Four-by-four alternating transparent checker squares; simple and regular. |
| matcap.png | Sphere with a broad crescent highlight band, representing stylised MatCap shading. |
| environment.png | Horizon globe with curved latitude arc and small sun; represents equirectangular environment. |
| lighting.png | Simple studio softbox shape with a short beam toward a sphere. |
| relief.png | Flat surface with exaggerated offset surface contour and depth arrow; texture relief, not a mountain. |
| apply.png | Clear check mark inside a simple circle. |
| cancel.png | Simple X inside a simple circle, distinct from standalone close. |
| warning.png | Triangle outline with a large central exclamation stroke and dot. |
| info.png | Circle outline with simple vertical stem and dot; no typeface letter. |
| success.png | Standalone bold check mark inside a circle. |
| folder.png | Closed folder silhouette, distinct from open/import. |
| image.png | Landscape/photo frame with simple mountain ridge and sun circle. |

## Asset verification and processing
1. Check each master is square and contains exactly one glyph.
2. Confirm alpha exists and background pixels are transparent. RGBA colour type alone does not prove transparency.
3. If alpha is absent or background opaque, regenerate or use verified local alpha removal. Never ship a solid rectangle.
4. Crop to consistent optical bounds, retain safe padding and downsample with high-quality filter to 128×128 or 256×256 RGBA.
5. Remove stray single-pixel noise and verify antialiasing. Do not distort glyphs to force identical width; align optical size.
6. Optimize PNG losslessly and keep each production icon under 256 KiB where practical.
7. Store production files in assets/icons/<file-name>.png. Final HTML build embeds referenced PNGs as data-URI CSS masks.
8. Compare family at 16, 20, 24 and 32 px on Graphite Studio and Porcelain Light themes.

## Nano Banana 2.1 prompt examples
**Import:** Generate one transparent square icon showing an open folder with a clear upward import arrow entering the folder. Use the supplied Seamless Studio icon style reference. Single monochrome glyph, centred, 1K PNG, rounded geometric strokes, 75% occupancy, no tile/background, no text.

**Perspective Pins:** Generate one transparent square icon showing a four-corner perspective quadrilateral with four distinct circular draggable pins at TL, TR, BR and BL, joined by thin straight guide edges. Use the supplied style reference. Ensure all four pins remain visible at 16 px. No extra handles, text or background.

**Normal Map:** Generate one transparent square icon showing a small tilted square surface patch and one normal direction arrow emerging perpendicular from its centre. Use the supplied style reference. Keep arrow large and surface outline simple; no colour gradient or text.

**Height Relief:** Generate one transparent square icon showing three broad stepped surface levels and one short vertical relief arrow, representing a height map and parallax depth. Use the supplied style reference. Avoid a mountain silhouette or landscape metaphor.

## Integration rule
Do not replace missing generated icons with emoji, text characters, Unicode arrows or hand-authored SVG. If Nano Banana 2.1 is unavailable to the implementation agent, list missing assets and report the blocker; do not claim icon integration is complete.
