# Edit-mode layer painting tools — implementation specification

**Status:** Planned / not implemented as of 2026-12-02. This document is the shared backlog contract for Android SEAMLESS-CAM, PBR-WINDOWS and PBR-WEB.

## Goal

Extend the existing Edit workspace with raster paint layers and three editing operations: **Clone Stamp**, **Eraser**, and **Layer Lock**. These tools must preserve the existing crop/transform, perspective-pin, seamless-preview and canonical Edit-to-PBR handoff behaviour.

## Layer stack

- Keep the imported source image immutable as the original/recovery source.
- Add an editable layer stack above the source. Each layer owns its own RGBA pixel content and stable ID.
- Provide create, rename, duplicate, delete, reorder, visibility and lock/unlock operations.
- A locked layer is read-only: painting, erasing, cloning, moving, deleting and reordering it must be blocked until it is unlocked. Show a visible lock state.
- Editing one layer must not destructively modify other layers or the original source.
- Persist layer order, IDs, names, visibility, lock state, dimensions and pixel assets in the platform's editable project/WIP storage.

## Eraser

- Eraser operates only on the selected, unlocked layer and reduces/clears that layer's alpha; it must not paint a background colour over transparency.
- Expose brush size, softness/hardness and strength/opacity controls consistent with the brush system.
- Preserve premultiplied-alpha correctness during resampling/compositing and keep transparent PNG export intact.
- Support continuous strokes with predictable undo/redo and cancellation.

## Clone Stamp

- Let the user choose a source point, then paint sampled pixels onto the selected, unlocked destination layer.
- Keep the source offset stable during a stroke; allow the user to reselect the source point for a new stroke.
- Expose brush size, softness/hardness and strength/opacity.
- Define sampling modes explicitly in the UI (active layer vs visible composite) rather than silently changing what is sampled.
- When seamless/wrap editing is enabled, source sampling and destination strokes must wrap across opposite tile edges without a discontinuity. When wrap is disabled, respect the image boundary.
- Clone operations must preserve alpha and must not mutate the original source or other layers.

## Canonical handoff and persistence

- Edit operations are layer-aware and participate in undo/redo and WIP recovery.
- The PBR generators must consume one confirmed flattened composite of the visible layers, at the committed source revision. Hidden layers are excluded; locked layers remain visible if their visibility is enabled.
- Keep the layer stack editable in the saved project. Flatten only for the canonical PBR source and export derivative; do not replace the editable layer data with the flattened result.
- Do not silently extend or break .ssmat in this task. The current .ssmat contract describes material/map interchange, not a full editable paint document. Persist layer stacks in the platform project/WIP format first; a future versioned interchange extension requires a separate format decision.

## Cross-platform delivery

- **Android:** Compose touch-first controls, stylus/finger stroke input, efficient bitmap/tile processing and bounded memory use.
- **Windows:** WPF desktop controls with mouse/stylus support and parity for layer operations and brush semantics.
- **PBR-WEB:** Pointer/touch support and local-only image processing, matching the same layer semantics.
- Share test fixtures and expected output images so the three implementations can be compared without sharing platform-specific rendering code.

## Acceptance checklist

- [ ] Layer CRUD, reorder, visibility and lock/unlock work and persist after reopening a project.
- [ ] Locked layers reject all destructive edits and cannot be accidentally removed or reordered.
- [ ] Eraser creates real transparency and preserves the other layers and original source.
- [ ] Clone Stamp uses the selected sampling mode and stable source offset; alpha is preserved.
- [ ] Clone Stamp and Eraser wrap correctly across both axes when seamless editing is enabled.
- [ ] Undo, redo, cancel and WIP recovery restore the exact layer pixels and stack state.
- [ ] PBR maps are generated from the committed visible-layer composite and share one source revision.
- [ ] Android, Windows and Web pass the same alpha, wrap, lock and compositing fixtures.
