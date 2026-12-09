(function () {
  "use strict";

  const $ = id => document.getElementById(id);
  const Core = window.PBRCore;
  const AUTOSAVE_KEY = "seamless_studio_pbr_draft_v1";

  const CHANNELS = {
    baseColor: {
      title: "Base Color",
      colorSpace: "sRGB",
      description: "sRGB base surface albedo (preserves PNG alpha).",
      controls: [
        { key: "hueShift", label: "Hue shift", type: "range", min: -180, max: 180, step: 1, unit: "°", def: 0 },
        { key: "saturation", label: "Saturation", type: "range", min: 0, max: 2.5, step: 0.01, unit: "", def: 1 },
        { key: "lightness", label: "Lightness", type: "range", min: -0.6, max: 0.6, step: 0.01, unit: "", def: 0 },
        { key: "inputBlack", label: "Input black", type: "range", min: 0, max: 0.98, step: 0.01, unit: "", def: 0 },
        { key: "inputWhite", label: "Input white", type: "range", min: 0.02, max: 1, step: 0.01, unit: "", def: 1 },
        { key: "gamma", label: "Gamma", type: "range", min: 0.2, max: 3, step: 0.02, unit: "", def: 1 },
        { key: "outputBlack", label: "Output black", type: "range", min: 0, max: 0.98, step: 0.01, unit: "", def: 0 },
        { key: "outputWhite", label: "Output white", type: "range", min: 0.02, max: 1, step: 0.01, unit: "", def: 1 }
      ]
    },
    normal: {
      title: "Normal",
      colorSpace: "Linear",
      description: "Tangent-space normal map with periodic edge matching.",
      controls: [
        { key: "strength", label: "Strength", type: "range", min: 0.05, max: 10, step: 0.05, unit: "", def: 2.5 },
        { key: "fineDetail", label: "Fine detail", type: "range", min: 0, max: 1.5, step: 0.02, unit: "", def: 0.35 },
        { key: "smoothing", label: "Smoothing", type: "range", min: 0, max: 1.5, step: 0.02, unit: "", def: 0.15 },
        { key: "contrast", label: "Contrast", type: "range", min: 0.2, max: 3, step: 0.02, unit: "", def: 1 },
        { key: "convention", label: "Axis convention", type: "select", options: [["opengl", "OpenGL (+Y)"], ["directx", "DirectX (-Y)"]], def: "opengl" },
        { key: "operator", label: "Gradient filter", type: "select", options: [["scharr", "Scharr 3×3"], ["sobel", "Sobel 3×3"]], def: "scharr" },
        { key: "invertGreen", label: "Invert green channel", type: "checkbox", def: false }
      ]
    },
    height: {
      title: "Height",
      colorSpace: "Linear",
      description: "Linear height field used for POM relief and displacement exports.",
      controls: [
        { key: "heightScale", label: "Height scale", type: "range", min: 0, max: 1.5, step: 0.02, unit: "", def: 0.5 },
        { key: "midpoint", label: "Midpoint", type: "range", min: 0.1, max: 0.9, step: 0.01, unit: "", def: 0.5 },
        { key: "contrast", label: "Contrast", type: "range", min: 0.1, max: 3, step: 0.02, unit: "", def: 1 },
        { key: "brightness", label: "Brightness", type: "range", min: -0.5, max: 0.5, step: 0.01, unit: "", def: 0 },
        { key: "blackLevel", label: "Black level", type: "range", min: 0, max: 0.98, step: 0.01, unit: "", def: 0 },
        { key: "whiteLevel", label: "White level", type: "range", min: 0.02, max: 1, step: 0.01, unit: "", def: 1 },
        { key: "fineDetail", label: "Fine detail", type: "range", min: 0, max: 1.5, step: 0.02, unit: "", def: 0.3 },
        { key: "smoothing", label: "Smoothing", type: "range", min: 0, max: 1.5, step: 0.02, unit: "", def: 0.1 },
        { key: "invertHeight", label: "Invert height", type: "checkbox", def: false }
      ]
    },
    roughness: {
      title: "Roughness",
      colorSpace: "Linear",
      description: "Linear surface roughness combining micro-pores and periodic FBM.",
      controls: [
        { key: "baseRoughness", label: "Base roughness", type: "range", min: 0, max: 1, step: 0.01, unit: "", def: 0.55 },
        { key: "contrast", label: "Contrast", type: "range", min: 0.1, max: 3, step: 0.02, unit: "", def: 1.1 },
        { key: "fineVariation", label: "Fine variation", type: "range", min: 0, max: 1, step: 0.01, unit: "", def: 0.25 },
        { key: "largeVariation", label: "Large variation", type: "range", min: 0, max: 1, step: 0.01, unit: "", def: 0.2 },
        { key: "highlightBehavior", label: "Highlight focus", type: "range", min: 0, max: 1, step: 0.01, unit: "", def: 0.5 },
        { key: "smoothing", label: "Smoothing", type: "range", min: 0, max: 1.5, step: 0.02, unit: "", def: 0.1 },
        { key: "invert", label: "Invert roughness", type: "checkbox", def: false }
      ]
    },
    metallic: {
      title: "Metallic",
      colorSpace: "Linear",
      description: "Linear dielectric-to-conductor mask controlled explicitly by user threshold.",
      controls: [
        { key: "metallicAmount", label: "Metallic amount", type: "range", min: 0, max: 1, step: 0.01, unit: "", def: 0 },
        { key: "maskStrength", label: "Mask strength", type: "range", min: 0, max: 1, step: 0.01, unit: "", def: 0.6 },
        { key: "threshold", label: "Threshold", type: "range", min: 0.02, max: 0.98, step: 0.01, unit: "", def: 0.62 },
        { key: "contrast", label: "Contrast", type: "range", min: 0.2, max: 4, step: 0.05, unit: "", def: 1.2 },
        { key: "variation", label: "Variation", type: "range", min: 0, max: 1, step: 0.01, unit: "", def: 0.15 }
      ]
    }
  };

  const WIP_DB_NAME = "seamless_studio_pbr_wip_db";
  const WIP_STORE_NAME = "drafts";
  const WIP_RECORD_KEY = "active_wip";

  const state = {
    workspace: "pbr",
    activeChannel: "baseColor",
    editSubTab: "crop",
    sourceName: "",
    sourceRevision: 0,
    originalBuffer: null,     // Imported decoded canonical buffer (<= 2048px working cap, kept immutable)
    rectifiedBuffer: null,    // Result after applying Perspective Pins (null = none)
    layerStack: null,         // Editable RGBA layer stack above original source
    editingRenameLayerId: null,
    workingTileBuffer: null,  // Edit-processed buffer fed into PBR generators
    workingTileCanvas: null,
    mapBuffers: {},
    mapCanvases: {},
    dirtyMaps: new Set(["baseColor", "normal", "height", "roughness", "metallic"]),
    pendingTask: null,
    previewRenderer: null,
    extraManifestMetadata: null,
    wipSaveTimer: null,

    brush: {
      tool: "inspect",        // "inspect" | "eraser" | "clone"
      size: 32,
      hardness: 0.75,
      opacity: 1,
      wrapEdges: true,
      sampleMode: "active",   // "active" | "composite"
      pickingSource: false,
      cloneSource: null,      // { x, y } in layer pixels
      hoverPoint: null,       // { x, y } in layer pixels
      liveSourcePoint: null   // { x, y } during clone stroke
    },

    edit: {
      cropZoom: 1,
      cropPanX: 0,
      cropPanY: 0,
      scale: 1,
      rotationDegrees: 0,
      offsetX: 0,
      offsetY: 0,
      fillPolicy: "transparent",
      seamAlgorithm: "multiscale",
      seamLevel: 0,
      blendWidth: 0.18,
      blendSoftness: 0.65,
      mirrorSourceOffsetPx: 30,
      mirrorBlendDistancePx: 30,
      mirrorOpacity: 1,
      outWidth: 1024,
      outHeight: 1024,
      beforeAfterOriginal: false,
      repeatH: false,
      repeatV: false,
      tileCountX: 3,
      tileCountY: 3,
      backdrop: "checker",
      checkerScale: 1,
      viewZoom: 0, // 0 = Fit
      viewPanX: 0,
      viewPanY: 0
    },

    pins: {
      topLeft: { x: 0.12, y: 0.12 },
      topRight: { x: 0.88, y: 0.12 },
      bottomRight: { x: 0.88, y: 0.88 },
      bottomLeft: { x: 0.12, y: 0.88 },
      transparentOutside: true,
      lockAspect: false,
      outWidth: 1024,
      outHeight: 1024,
      applied: false
    },

    mapView: {
      mode: "fit", // "fit" | "one" | "custom"
      scale: 1,
      panX: 0,
      panY: 0,
      drag: null
    },

    settings: Core.defaultPbrSettings(),
    relief: { enabled: true, depthAmount: 0.65, midpoint: 0.5, quality: "medium" },
    preview: {
      geometry: "sphere",
      projection: "perspective",
      mode: "studio",
      fov: 48,
      uvTiling: 1,
      envExposure: 0,
      envRotation: 0,
      envIntensity: 1
    },

    history: [],
    future: [],
    lastCommittedSnap: null,
    lastCommittedMetaJson: ""
  };

  function setStatus(msg) {
    $("statusMessage").textContent = msg;
  }

  function cloneMetaSnapshot() {
    return JSON.parse(JSON.stringify({
      settings: state.settings,
      edit: {
        cropZoom: state.edit.cropZoom,
        cropPanX: state.edit.cropPanX,
        cropPanY: state.edit.cropPanY,
        scale: state.edit.scale,
        rotationDegrees: state.edit.rotationDegrees,
        offsetX: state.edit.offsetX,
        offsetY: state.edit.offsetY,
        fillPolicy: state.edit.fillPolicy,
        seamAlgorithm: state.edit.seamAlgorithm,
        seamLevel: state.edit.seamLevel,
        blendWidth: state.edit.blendWidth,
        blendSoftness: state.edit.blendSoftness,
        mirrorSourceOffsetPx: state.edit.mirrorSourceOffsetPx,
        mirrorBlendDistancePx: state.edit.mirrorBlendDistancePx,
        mirrorOpacity: state.edit.mirrorOpacity,
        outWidth: state.edit.outWidth,
        outHeight: state.edit.outHeight
      },
      pins: state.pins,
      sourceRevision: state.sourceRevision
    }));
  }

  function cloneFullSnapshot() {
    const snap = cloneMetaSnapshot();
    snap.layerStack = Core.cloneLayerStack(state.layerStack);
    snap.rectifiedBuffer = state.rectifiedBuffer ? Core.cloneBuffer(state.rectifiedBuffer) : null;
    return snap;
  }

  function commitHistory(label, forcePixelCommit) {
    const meta = cloneMetaSnapshot();
    const metaJson = JSON.stringify(meta);
    if (!forcePixelCommit && metaJson === state.lastCommittedMetaJson) return;
    if (state.lastCommittedSnap) {
      state.history.push({ snap: state.lastCommittedSnap, label: label || "Edit" });
      if (state.history.length > 20) state.history.shift();
    }
    state.future = [];
    state.lastCommittedMetaJson = metaJson;
    state.lastCommittedSnap = cloneFullSnapshot();
    updateUndoRedoButtons();
    saveAutosaveDraft();
  }

  function applySnapshot(snap) {
    state.settings = Object.assign(Core.defaultPbrSettings(), snap.settings || {});
    Object.assign(state.edit, snap.edit || {});
    state.pins = Object.assign({}, state.pins, snap.pins || {});
    state.sourceRevision = Number.isFinite(snap.sourceRevision) ? snap.sourceRevision : state.sourceRevision;
    if (snap.layerStack) {
      state.layerStack = Core.cloneLayerStack(snap.layerStack);
    }
    if (snap.rectifiedBuffer !== undefined) {
      state.rectifiedBuffer = snap.rectifiedBuffer ? Core.cloneBuffer(snap.rectifiedBuffer) : null;
    }
    state.editingRenameLayerId = null;
    state.lastCommittedMetaJson = JSON.stringify(cloneMetaSnapshot());
    state.lastCommittedSnap = cloneFullSnapshot();
    syncEditInputsFromState();
    renderLayerPanel();
    reprocessWorkingTile();
    markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
    renderControls();
    rebuildDirtyMaps();
    updateUndoRedoButtons();
    saveAutosaveDraft();
  }

  function updateUndoRedoButtons() {
    $("undoButton").disabled = state.history.length === 0;
    $("redoButton").disabled = state.future.length === 0;
  }

  function undo() {
    if (!state.history.length) return;
    const current = cloneFullSnapshot();
    const prev = state.history.pop();
    state.future.push({ snap: current, label: prev.label });
    applySnapshot(prev.snap);
    setStatus("Undid " + (prev.label || "change"));
  }

  function redo() {
    if (!state.future.length) return;
    const current = cloneFullSnapshot();
    const next = state.future.pop();
    state.history.push({ snap: current, label: next.label });
    applySnapshot(next.snap);
    setStatus("Redid " + (next.label || "change"));
  }

  function bufferToCanvas(buf) {
    const c = document.createElement("canvas");
    c.width = buf.width;
    c.height = buf.height;
    const ctx = c.getContext("2d");
    const imgData = new ImageData(new Uint8ClampedArray(buf.data), buf.width, buf.height);
    ctx.putImageData(imgData, 0, 0);
    return c;
  }

  function imageToBuffer(img, maxEdge) {
    const natW = img.naturalWidth || img.width || 0;
    const natH = img.naturalHeight || img.height || 0;
    if (natW <= 0 || natH <= 0 || natW > 16384 || natH > 16384 || (natW * natH) > 67108864) {
      throw new Error("Image dimensions exceed safety bounds (max 16384px / 64MP).");
    }
    const cap = maxEdge || 2048;
    const scale = Math.min(1, cap / Math.max(natW, natH));
    const w = Math.max(1, Math.round(natW * scale));
    const h = Math.max(1, Math.round(natH * scale));
    const c = document.createElement("canvas");
    c.width = w;
    c.height = h;
    const ctx = c.getContext("2d", { willReadFrequently: true });
    ctx.drawImage(img, 0, 0, w, h);
    const id = ctx.getImageData(0, 0, w, h);
    return Core.createBuffer(w, h, id.data);
  }

  function decodeBlobToImage(blob) {
    return new Promise((resolve, reject) => {
      const url = URL.createObjectURL(blob);
      const img = new Image();
      let settled = false;
      const finish = (callback, value) => {
        if (settled) return;
        settled = true;
        URL.revokeObjectURL(url);
        callback(value);
      };
      img.onload = () => finish(resolve, img);
      img.onerror = async () => {
        // Some mobile browsers decode formats through createImageBitmap even
        // when HTMLImageElement decoding fails.
        if (typeof createImageBitmap === "function") {
          try {
            const bitmap = await createImageBitmap(blob);
            finish(resolve, bitmap);
            return;
          } catch (_) {}
        }
        finish(reject, new Error("This browser cannot decode the selected image. Try PNG or JPEG."));
      };
      img.src = url;
    });
  }

  async function detectImageFileSignature(file) {
    const head = new Uint8Array(await file.slice(0, 16).arrayBuffer());
    if (head.length >= 8 && head[0] === 137 && head[1] === 80 && head[2] === 78 && head[3] === 71) return "image/png";
    if (head.length >= 3 && head[0] === 0xff && head[1] === 0xd8 && head[2] === 0xff) return "image/jpeg";
    if (head.length >= 12 && head[0] === 0x52 && head[1] === 0x49 && head[2] === 0x46 && head[3] === 0x46 &&
        head[8] === 0x57 && head[9] === 0x45 && head[10] === 0x42 && head[11] === 0x50) return "image/webp";
    if (head.length >= 6 && head[0] === 0x47 && head[1] === 0x49 && head[2] === 0x46 && head[3] === 0x38) return "image/gif";
    if (head.length >= 2 && head[0] === 0x42 && head[1] === 0x4d) return "image/bmp";
    if (head.length >= 4 && head[0] === 0x00 && head[1] === 0x00 && head[2] === 0x01 && head[3] === 0x00) return "image/x-icon";
    if (head.length >= 12 && head[4] === 0x66 && head[5] === 0x74 && head[6] === 0x79 && head[7] === 0x70) return "image/avif";
    return null;
  }

  async function importSourceFile(file) {
    if (!file) return;
    try {
      if (file.size <= 0 || file.size > 48 * 1024 * 1024) throw new Error("Choose a non-empty image up to 48 MiB.");
      setStatus("Checking local image…");
      const sigMime = await detectImageFileSignature(file);
      if (!sigMime) throw new Error("Unsupported image. Choose PNG, JPEG, WebP, GIF, BMP, or AVIF.");
      setStatus("Decoding " + (file.name || "image") + "…");
      const img = await decodeBlobToImage(file);
      let buffer;
      try {
        buffer = imageToBuffer(img, 2048);
      } finally {
        if (img && typeof img.close === "function") img.close();
      }
      loadDecodedSource(buffer, file.name || "material-image");
      commitHistory("Import image");
      setStatus("Loaded " + (file.name || "image") + " (" + buffer.width + "×" + buffer.height + ") · local only");
    } catch (err) {
      setStatus(err && err.message ? err.message : "Image import failed.");
    }
  }

  function openImagePicker() {
    const input = $("sourceFile");
    if (!input) {
      setStatus("Image picker is unavailable: the file input is missing.");
      return;
    }
    // Clear before opening so selecting the same file twice still emits change.
    input.value = "";
    // showPicker is preferred on supporting Chromium browsers, but must run
    // synchronously inside this trusted click. Safari falls back to click().
    if (typeof input.showPicker === "function") {
      try {
        input.showPicker();
        return;
      } catch (_) {
        // Fall through to the cross-browser file-input click.
      }
    }
    try {
      input.click();
    } catch (err) {
      setStatus("Could not open the image picker. Try the browser's file menu or reload the editor.");
    }
  }

  function hasDraggedFiles(event) {
    const transfer = event.dataTransfer;
    return Boolean(transfer && ((transfer.files && transfer.files.length) ||
      (transfer.types && Array.from(transfer.types).includes("Files"))));
  }

  function bindImageImportEvents() {
    const input = $("sourceFile");
    const shell = document.querySelector(".app-shell");
    if (!input || !shell) return;

    input.addEventListener("change", event => {
      const selected = event.currentTarget.files && event.currentTarget.files[0];
      // Reset immediately after capturing the File object. This permits the
      // exact same image to be selected again on desktop and mobile browsers.
      event.currentTarget.value = "";
      if (selected) void importSourceFile(selected);
    });
    input.addEventListener("cancel", () => setStatus("Image selection cancelled."));
    document.querySelectorAll("[data-open-image]").forEach(button => {
      button.addEventListener("click", event => {
        event.preventDefault();
        openImagePicker();
      });
    });

    const dropTargets = [document.querySelector(".model-frame"), $("editViewportFrame")].filter(Boolean);
    dropTargets.forEach(target => {
      target.addEventListener("dragenter", event => {
        if (!hasDraggedFiles(event)) return;
        event.preventDefault();
        target.classList.add("drag-over");
      });
      target.addEventListener("dragover", event => {
        if (!hasDraggedFiles(event)) return;
        event.preventDefault();
        if (event.dataTransfer) event.dataTransfer.dropEffect = "copy";
        target.classList.add("drag-over");
      });
      target.addEventListener("dragleave", event => {
        if (!event.relatedTarget || !target.contains(event.relatedTarget)) target.classList.remove("drag-over");
      });
    });

    document.addEventListener("dragover", event => {
      if (hasDraggedFiles(event)) event.preventDefault();
    });
    document.addEventListener("drop", event => {
      if (!hasDraggedFiles(event)) return;
      event.preventDefault();
      dropTargets.forEach(target => target.classList.remove("drag-over"));
      if (!shell.contains(event.target)) return;
      const files = Array.from(event.dataTransfer.files || []);
      const selected = files.find(file => !file.type || file.type.startsWith("image/")) || files[0];
      if (files.length > 1) setStatus("Multiple files dropped; importing the first image only.");
      if (selected) void importSourceFile(selected);
    });
  }

  function bumpSourceRevision() {
    state.sourceRevision += 1;
    const revChip = $("editRevisionChip");
    if (revChip) revChip.textContent = "Rev " + state.sourceRevision;
  }

  function updateBrushHeaderStatus() {
    const active = Core.getActiveLayer(state.layerStack);
    const badge = $("editActiveLayerBadge");
    const lockedBanner = $("editLockedBanner");
    const pickBtn = $("pickCloneSourceBtn");
    if (badge) {
      badge.textContent = active ? ("Layer: " + active.name + (active.visible ? "" : " (Hidden)")) : "Layer: None";
    }
    if (lockedBanner) {
      lockedBanner.hidden = !(active && active.locked);
    }
    if (pickBtn) {
      pickBtn.hidden = state.brush.tool !== "clone";
      pickBtn.classList.toggle("active", state.brush.pickingSource);
    }
  }

  function renderLayerPanel() {
    const list = $("editLayerList");
    if (!list) return;
    list.replaceChildren();
    updateBrushHeaderStatus();
    if (!state.layerStack || !state.layerStack.layers.length) {
      list.innerHTML = '<p class="empty-controls">Open a source image to edit raster layers.</p>';
      return;
    }

    const layers = state.layerStack.layers;
    for (let vi = layers.length - 1; vi >= 0; vi -= 1) {
      const layer = layers[vi];
      const isActive = layer.id === state.layerStack.activeLayerId;
      const card = document.createElement("div");
      card.className = "layer-card" + (isActive ? " active" : "") + (layer.locked ? " locked" : "");
      card.setAttribute("role", "listitem");

      const top = document.createElement("div");
      top.className = "layer-card-top";

      if (state.editingRenameLayerId === layer.id) {
        const input = document.createElement("input");
        input.type = "text";
        input.value = layer.name;
        input.maxLength = 64;
        input.className = "layer-select-btn";
        input.style.border = "1px solid var(--accent)";
        const commitRename = () => {
          const nextName = input.value.trim();
          state.editingRenameLayerId = null;
          if (nextName && nextName !== layer.name) {
            const res = Core.renameLayer(state.layerStack, layer.id, nextName);
            if (!res.ok) setStatus(res.reason);
            else {
              commitHistory("Rename layer", true);
              setStatus("Renamed layer to " + res.layer.name);
            }
          }
          renderLayerPanel();
        };
        input.addEventListener("keydown", ev => {
          if (ev.key === "Enter") { ev.preventDefault(); commitRename(); }
          else if (ev.key === "Escape") { state.editingRenameLayerId = null; renderLayerPanel(); }
        });
        input.addEventListener("blur", commitRename);
        top.append(input);
        setTimeout(() => { input.focus(); input.select(); }, 0);
      } else {
        const selectBtn = document.createElement("button");
        selectBtn.type = "button";
        selectBtn.className = "layer-select-btn";
        selectBtn.textContent = layer.name + (layer.locked ? " [Locked]" : "");
        selectBtn.title = "Select " + layer.name + " (" + layer.width + "×" + layer.height + ")";
        selectBtn.addEventListener("click", () => {
          state.layerStack.activeLayerId = layer.id;
          renderLayerPanel();
        });
        top.append(selectBtn);
      }

      const actions = document.createElement("div");
      actions.className = "layer-card-actions";

      const makeMini = (label, title, cls, disabled, onClick) => {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "layer-mini-btn" + (cls ? " " + cls : "");
        b.textContent = label;
        b.title = title;
        b.disabled = Boolean(disabled);
        b.addEventListener("click", onClick);
        return b;
      };

      actions.append(
        makeMini(layer.visible ? "Hide" : "Show", "Toggle layer visibility", layer.visible ? "" : "hidden-layer", false, () => {
          Core.toggleLayerVisibility(state.layerStack, layer.id);
          bumpSourceRevision();
          reprocessWorkingTile();
          markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
          renderLayerPanel();
          commitHistory("Toggle layer visibility", true);
        }),
        makeMini(layer.locked ? "Unlock" : "Lock", "Lock or unlock layer edits", layer.locked ? "active-lock" : "", false, () => {
          const res = Core.toggleLayerLock(state.layerStack, layer.id);
          renderLayerPanel();
          commitHistory(res.locked ? "Lock layer" : "Unlock layer", true);
          setStatus((res.locked ? "Locked " : "Unlocked ") + layer.name);
        }),
        makeMini("Rename", "Rename unlocked layer", "", layer.locked, () => {
          state.editingRenameLayerId = layer.id;
          renderLayerPanel();
        }),
        makeMini("Dup", "Duplicate layer", "", false, () => {
          const res = Core.duplicateLayer(state.layerStack, layer.id);
          if (res.ok) {
            bumpSourceRevision();
            reprocessWorkingTile();
            markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
            renderLayerPanel();
            commitHistory("Duplicate layer", true);
            setStatus("Duplicated " + layer.name);
          }
        }),
        makeMini("Up", "Move layer up in stack", "", layer.locked || vi === layers.length - 1, () => {
          const res = Core.moveLayer(state.layerStack, layer.id, +1);
          if (!res.ok) { setStatus(res.reason); return; }
          bumpSourceRevision();
          reprocessWorkingTile();
          markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
          renderLayerPanel();
          commitHistory("Move layer up", true);
        }),
        makeMini("Down", "Move layer down in stack", "", layer.locked || vi === 0, () => {
          const res = Core.moveLayer(state.layerStack, layer.id, -1);
          if (!res.ok) { setStatus(res.reason); return; }
          bumpSourceRevision();
          reprocessWorkingTile();
          markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
          renderLayerPanel();
          commitHistory("Move layer down", true);
        }),
        makeMini("Del", "Delete unlocked layer", "", layer.locked || layers.length <= 1, () => {
          const res = Core.deleteLayer(state.layerStack, layer.id);
          if (!res.ok) { setStatus(res.reason); return; }
          bumpSourceRevision();
          reprocessWorkingTile();
          markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
          renderLayerPanel();
          commitHistory("Delete layer", true);
        })
      );

      card.append(top, actions);
      list.append(card);
    }
  }

  function loadDecodedSource(buffer, name, preservedState) {
    state.sourceName = name || "material.png";
    state.originalBuffer = Core.cloneBuffer(buffer);
    state.rectifiedBuffer = preservedState && preservedState.rectifiedBuffer
      ? Core.cloneBuffer(preservedState.rectifiedBuffer)
      : null;
    state.layerStack = preservedState && preservedState.layerStack
      ? Core.cloneLayerStack(preservedState.layerStack)
      : Core.createLayerStack(Core.cloneBuffer(buffer), "Base Texture");
    state.sourceRevision = preservedState && Number.isFinite(preservedState.sourceRevision)
      ? preservedState.sourceRevision
      : 1;
    state.editingRenameLayerId = null;
    state.brush.cloneSource = null;
    state.brush.pickingSource = false;
    state.pins.applied = Boolean(preservedState && preservedState.pinsApplied);
    if (!preservedState) {
      state.edit.outWidth = buffer.width;
      state.edit.outHeight = buffer.height;
      state.pins.outWidth = buffer.width;
      state.pins.outHeight = buffer.height;
      resetPinsToInset();
    }
    state.edit.beforeAfterOriginal = false;
    state.edit.viewZoom = 0;
    state.edit.viewPanX = 0;
    state.edit.viewPanY = 0;
    syncEditInputsFromState();

    $("emptyHint").hidden = true;
    $("editEmptyHint").hidden = true;
    $("generateMaps").disabled = false;
    $("saveSsmatButton").disabled = false;
    $("exportAllButton").disabled = false;
    $("editDownloadPng").disabled = false;
    $("editSendToPbr").disabled = false;
    if ($("editSaveProjectJson")) $("editSaveProjectJson").disabled = false;
    if ($("editRevisionChip")) $("editRevisionChip").textContent = "Rev " + state.sourceRevision;
    $("sourceInfo").textContent = state.sourceName + " · " + buffer.width + "×" + buffer.height;
    $("sourceInfo").title = state.sourceName;
    $("editAlphaChip").hidden = !Core.hasTransparency(buffer);

    renderLayerPanel();
    reprocessWorkingTile();
    markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
    renderControls();
    renderEditViewport();
    rebuildDirtyMaps();
    state.history = [];
    state.future = [];
    state.lastCommittedMetaJson = JSON.stringify(cloneMetaSnapshot());
    state.lastCommittedSnap = cloneFullSnapshot();
    updateUndoRedoButtons();
    saveAutosaveDraft();
  }

  function getActiveEditSource() {
    if (state.edit.beforeAfterOriginal && state.originalBuffer) {
      return state.originalBuffer;
    }
    if (state.layerStack && state.layerStack.layers.length) {
      return Core.flattenVisibleLayers(state.layerStack);
    }
    if (state.pins.applied && state.rectifiedBuffer) {
      return state.rectifiedBuffer;
    }
    return state.originalBuffer;
  }

  function reprocessWorkingTile() {
    const src = getActiveEditSource();
    if (!src) return;
    let processed;
    if (state.edit.beforeAfterOriginal) {
      processed = src;
    } else {
      const transformed = Core.applyEditTransformAndCrop(src, {
        targetWidth: state.edit.outWidth,
        targetHeight: state.edit.outHeight,
        cropZoom: state.edit.cropZoom,
        cropPanX: state.edit.cropPanX,
        cropPanY: state.edit.cropPanY,
        scale: state.edit.scale,
        rotationDegrees: state.edit.rotationDegrees,
        offsetX: state.edit.offsetX,
        offsetY: state.edit.offsetY,
        fillPolicy: state.edit.fillPolicy,
        highQuality: true
      });
      processed = state.edit.seamAlgorithm === "mirror"
        ? Core.blendMirroredEdges(
            transformed,
            state.edit.mirrorSourceOffsetPx,
            state.edit.mirrorBlendDistancePx,
            state.edit.mirrorOpacity,
            state.edit.blendSoftness
          )
        : Core.blendSeams(
            transformed,
            state.edit.seamLevel,
            state.edit.blendWidth,
            state.edit.blendSoftness
          );
    }
    state.workingTileBuffer = processed;
    state.workingTileCanvas = bufferToCanvas(processed);

    const qa = Core.evaluateEdgeQa(processed);
    const chip = $("editQaChip");
    chip.textContent = qa.passed ? "Edge QA: Pass" : "Edge QA: Seam Δ" + Math.max(qa.horizontal.maxDiff, qa.vertical.maxDiff);
    chip.classList.toggle("stale", !qa.passed);
    $("editOverlaySize").textContent = processed.width + " × " + processed.height + " px" + (Core.hasTransparency(processed) ? " · Alpha" : "");
    renderEditViewport();
  }

  function markDirty(keys) {
    (keys || []).forEach(k => state.dirtyMaps.add(k));
    updateChannelStatusChip();
  }

  function updateChannelStatusChip() {
    const chip = $("channelState");
    const isDirty = state.dirtyMaps.has(state.activeChannel);
    const generated = Boolean(state.mapCanvases[state.activeChannel]);
    chip.textContent = !generated ? "Waiting" : isDirty ? "Stale" : "Current";
    chip.classList.toggle("stale", isDirty);
  }

  function rebuildDirtyMaps(forceAll) {
    if (!state.workingTileBuffer) return;
    if (state.pendingTask) {
      state.pendingTask.cancel();
      state.pendingTask = null;
    }
    const keys = forceAll
      ? ["baseColor", "height", "normal", "roughness", "metallic"]
      : Array.from(state.dirtyMaps);
    if (!keys.length) return;

    $("progressBanner").hidden = false;
    $("progressText").textContent = "Generating " + keys.length + " map(s)…";
    setStatus("Generating " + keys.join(", ") + "…");

    state.pendingTask = Core.scheduleChunkedMaps(state.workingTileBuffer, state.settings, keys, {
      onProgress: (k, idx, total) => {
        $("progressText").textContent = "Generating " + CHANNELS[k].title + " (" + (idx + 1) + "/" + total + ")…";
      },
      onComplete: results => {
        state.pendingTask = null;
        $("progressBanner").hidden = true;
        Object.keys(results).forEach(k => {
          state.mapBuffers[k] = results[k];
          state.mapCanvases[k] = bufferToCanvas(results[k]);
          state.dirtyMaps.delete(k);
        });
        renderPrePbrBaseColorPreview();
        $("mapEmpty").hidden = true;
        updateChannelStatusChip();
        renderMapPreview();
        if (state.previewRenderer) {
          state.previewRenderer.setNormalConvention(state.settings.normal.convention);
          state.previewRenderer.setMaps(state.mapCanvases);
        }
        setStatus("Maps ready · " + state.workingTileBuffer.width + "×" + state.workingTileBuffer.height);
      },
      onError: err => {
        state.pendingTask = null;
        $("progressBanner").hidden = true;
        setStatus("Map generation failed: " + String(err.message || err));
      }
    });
  }

  function renderPrePbrBaseColorPreview() {
    const target = $("editPrepBaseColorPreview");
    const source = state.mapCanvases.baseColor;
    if (!target || !source) return;
    const maxEdge = 320;
    const scale = Math.min(1, maxEdge / Math.max(source.width, source.height));
    target.width = Math.max(1, Math.round(source.width * scale));
    target.height = Math.max(1, Math.round(source.height * scale));
    const ctx = target.getContext("2d");
    ctx.clearRect(0, 0, target.width, target.height);
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = "high";
    ctx.drawImage(source, 0, 0, target.width, target.height);
    target.hidden = false;
  }

  // Real 2D Map Preview Canvas with actual Fit / 1:1 / Pan & Zoom
  function renderMapPreview() {
    const frame = $("mapPreviewFrame");
    const canvas = $("mapCanvas");
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const cw = Math.max(1, Math.floor(frame.clientWidth * dpr));
    const ch = Math.max(1, Math.floor(frame.clientHeight * dpr));
    if (canvas.width !== cw || canvas.height !== ch) {
      canvas.width = cw;
      canvas.height = ch;
    }
    const ctx = canvas.getContext("2d");
    ctx.clearRect(0, 0, cw, ch);

    const img = state.mapCanvases[state.activeChannel];
    if (!img) {
      $("mapEmpty").hidden = false;
      $("mapDimensions").textContent = "No image";
      return;
    }
    $("mapEmpty").hidden = true;

    let drawScale;
    if (state.mapView.mode === "one") {
      drawScale = 1 * dpr;
      state.mapView.scale = 1;
    } else if (state.mapView.mode === "fit") {
      drawScale = Math.min((cw * 0.92) / img.width, (ch * 0.92) / img.height);
      state.mapView.scale = drawScale / dpr;
      state.mapView.panX = 0;
      state.mapView.panY = 0;
    } else {
      drawScale = state.mapView.scale * dpr;
    }

    const dw = img.width * drawScale;
    const dh = img.height * drawScale;
    const dx = (cw - dw) * 0.5 + state.mapView.panX * dpr;
    const dy = (ch - dh) * 0.5 + state.mapView.panY * dpr;
    ctx.imageSmoothingEnabled = drawScale < 2;
    ctx.drawImage(img, dx, dy, dw, dh);

    $("mapDimensions").textContent = img.width + " × " + img.height + " px";
    $("mapChannelName").textContent = CHANNELS[state.activeChannel].title;
    $("mapZoomReadout").textContent = state.mapView.mode === "fit"
      ? "Fit (" + Math.round((drawScale / dpr) * 100) + "%)"
      : Math.round((drawScale / dpr) * 100) + "%";
  }

  // Real Edit Tile Preview Viewport with Independent H / V Repeat Switches + Alpha Backdrop + Brush Overlays
  function layerPointToTileUv(lx, ly) {
    if (!state.layerStack) return [0.5, 0.5];
    const srcW = state.layerStack.width;
    const srcH = state.layerStack.height;
    const outW = state.workingTileCanvas ? state.workingTileCanvas.width : srcW;
    const outH = state.workingTileCanvas ? state.workingTileCanvas.height : srcH;
    const rx = (lx + 0.5) / srcW;
    const ry = (ly + 0.5) / srcH;
    const rotRad = (state.edit.rotationDegrees || 0) * (Math.PI / 180);
    const cosA = Math.cos(rotRad);
    const sinA = Math.sin(rotRad);
    const scale = state.edit.scale || 1;
    const dx = (rx - 0.5) * cosA - (ry - 0.5) * sinA;
    const dy = (rx - 0.5) * sinA + (ry - 0.5) * cosA;
    const uCrop = dx * scale + 0.5 + (state.edit.offsetX || 0) * 0.5;
    const vCrop = dy * scale + 0.5 + (state.edit.offsetY || 0) * 0.5;
    const zoom = state.edit.cropZoom || 1;
    const srcAspect = srcW / srcH;
    const dstAspect = outW / outH;
    let cropSpanU = 1 / zoom;
    let cropSpanV = 1 / zoom;
    if (srcAspect > dstAspect) cropSpanU = cropSpanV * (dstAspect / srcAspect);
    else cropSpanV = cropSpanU * (srcAspect / dstAspect);
    const nu = (uCrop - 0.5 - (state.edit.cropPanX || 0) * 0.5) / cropSpanU;
    const nv = (vCrop - 0.5 - (state.edit.cropPanY || 0) * 0.5) / cropSpanV;
    return [nu + 0.5, nv + 0.5];
  }

  function clientPointToLayerPoint(clientX, clientY) {
    const r = state.editTileScreenRect;
    if (!r || !state.layerStack || r.tileW <= 1 || r.tileH <= 1) return null;
    const frameRect = $("editViewportFrame").getBoundingClientRect();
    const cx = clientX - frameRect.left;
    const cy = clientY - frameRect.top;
    let u = (cx - r.startX) / r.tileW;
    let v = (cy - r.startY) / r.tileH;
    // If multi-tile grid is visible, fold into tile [0..1] when inside displayed grid
    if (u >= 0 && u <= r.repX && v >= 0 && v <= r.repY) {
      u = u - Math.floor(u);
      v = v - Math.floor(v);
    } else if (!state.brush.wrapEdges) {
      return null;
    } else {
      u = ((u % 1) + 1) % 1;
      v = ((v % 1) + 1) % 1;
    }
    const srcW = state.layerStack.width;
    const srcH = state.layerStack.height;
    const outW = r.tileSrcW || srcW;
    const outH = r.tileSrcH || srcH;
    const zoom = state.edit.cropZoom || 1;
    const srcAspect = srcW / srcH;
    const dstAspect = outW / outH;
    let cropSpanU = 1 / zoom;
    let cropSpanV = 1 / zoom;
    if (srcAspect > dstAspect) cropSpanU = cropSpanV * (dstAspect / srcAspect);
    else cropSpanV = cropSpanU * (srcAspect / dstAspect);

    const nu = u - 0.5;
    const nv = v - 0.5;
    const uCrop = 0.5 + (state.edit.cropPanX || 0) * 0.5 + nu * cropSpanU;
    const vCrop = 0.5 + (state.edit.cropPanY || 0) * 0.5 + nv * cropSpanV;
    const scale = state.edit.scale || 1;
    const rotRad = -(state.edit.rotationDegrees || 0) * (Math.PI / 180);
    const cosA = Math.cos(rotRad);
    const sinA = Math.sin(rotRad);
    const dx = (uCrop - 0.5 - (state.edit.offsetX || 0) * 0.5) / scale;
    const dy = (vCrop - 0.5 - (state.edit.offsetY || 0) * 0.5) / scale;
    const rx = dx * cosA - dy * sinA + 0.5;
    const ry = dx * sinA + dy * cosA + 0.5;
    let lx = rx * srcW - 0.5;
    let ly = ry * srcH - 0.5;
    if (state.brush.wrapEdges) {
      lx = ((lx % srcW) + srcW) % srcW;
      ly = ((ly % srcH) + srcH) % srcH;
    }
    return { x: lx, y: ly };
  }

  function renderEditViewport() {
    const frame = $("editViewportFrame");
    frame.dataset.bg = state.edit.backdrop;
    frame.style.setProperty("--checker-scale", String(state.edit.checkerScale));

    const canvas = $("editCanvas");
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const cw = Math.max(1, Math.floor(frame.clientWidth * dpr));
    const ch = Math.max(1, Math.floor(frame.clientHeight * dpr));
    if (canvas.width !== cw || canvas.height !== ch) {
      canvas.width = cw;
      canvas.height = ch;
    }
    const ctx = canvas.getContext("2d");
    ctx.clearRect(0, 0, cw, ch);

    const tile = state.editSubTab === "pins" && !state.pins.applied
      ? (state.originalBuffer ? bufferToCanvas(state.originalBuffer) : null)
      : state.workingTileCanvas;
    if (!tile) {
      $("pinOverlay").hidden = true;
      return;
    }

    const repX = state.editSubTab === "pins" ? 1 : (state.edit.repeatH ? Math.max(1, Math.min(5, state.edit.tileCountX)) : 1);
    const repY = state.editSubTab === "pins" ? 1 : (state.edit.repeatV ? Math.max(1, Math.min(5, state.edit.tileCountY)) : 1);

    const totalW = tile.width * repX;
    const totalH = tile.height * repY;
    const baseFitScale = Math.min((cw * 0.88) / totalW, (ch * 0.88) / totalH);
    const pxScale = state.edit.viewZoom > 0 ? state.edit.viewZoom * dpr : baseFitScale;

    const tileDrawW = tile.width * pxScale;
    const tileDrawH = tile.height * pxScale;
    const gridW = tileDrawW * repX;
    const gridH = tileDrawH * repY;
    const startX = (cw - gridW) * 0.5 + state.edit.viewPanX * dpr;
    const startY = (ch - gridH) * 0.5 + state.edit.viewPanY * dpr;

    ctx.imageSmoothingEnabled = pxScale < 2;
    for (let gy = 0; gy < repY; gy += 1) {
      for (let gx = 0; gx < repX; gx += 1) {
        const x = startX + gx * tileDrawW;
        const y = startY + gy * tileDrawH;
        ctx.drawImage(tile, x, y, tileDrawW, tileDrawH);
      }
    }

    // Highlight centre tile so H/V repeat axis is unmistakable
    const centerIx = Math.floor(repX / 2);
    const centerIy = Math.floor(repY / 2);
    const accentColor = getComputedStyle(document.body).getPropertyValue("--accent").trim() || "#38bdf8";
    ctx.strokeStyle = accentColor;
    ctx.lineWidth = Math.max(1.5, 2 * dpr);
    ctx.strokeRect(
      startX + centerIx * tileDrawW,
      startY + centerIy * tileDrawH,
      tileDrawW,
      tileDrawH
    );

    state.editTileScreenRect = {
      startX: startX / dpr,
      startY: startY / dpr,
      tileW: tileDrawW / dpr,
      tileH: tileDrawH / dpr,
      repX: repX,
      repY: repY,
      tileSrcW: tile.width,
      tileSrcH: tile.height
    };

    // Draw brush reticle & clone source marker when paint tool is active
    if (state.editSubTab !== "pins" && state.layerStack && (state.brush.tool === "eraser" || state.brush.tool === "clone")) {
      const centerOffsetX = startX + centerIx * tileDrawW;
      const centerOffsetY = startY + centerIy * tileDrawH;
      const markerSrc = state.brush.liveSourcePoint || state.brush.cloneSource;
      if (state.brush.tool === "clone" && markerSrc) {
        const [su, sv] = layerPointToTileUv(markerSrc.x, markerSrc.y);
        const cx = centerOffsetX + su * tileDrawW;
        const cy = centerOffsetY + sv * tileDrawH;
        ctx.save();
        ctx.strokeStyle = "#f59e0b";
        ctx.lineWidth = Math.max(1.5, 2 * dpr);
        const arm = 8 * dpr;
        ctx.beginPath();
        ctx.moveTo(cx - arm, cy); ctx.lineTo(cx + arm, cy);
        ctx.moveTo(cx, cy - arm); ctx.lineTo(cx, cy + arm);
        ctx.arc(cx, cy, Math.max(4 * dpr, (state.brush.size * 0.5) * pxScale), 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
      }
      if (state.brush.hoverPoint) {
        const [hu, hv] = layerPointToTileUv(state.brush.hoverPoint.x, state.brush.hoverPoint.y);
        const hx = centerOffsetX + hu * tileDrawW;
        const hy = centerOffsetY + hv * tileDrawH;
        ctx.save();
        ctx.strokeStyle = state.brush.tool === "eraser" ? "#ef4444" : accentColor;
        ctx.lineWidth = Math.max(1.5, 1.8 * dpr);
        ctx.setLineDash([4 * dpr, 3 * dpr]);
        ctx.beginPath();
        ctx.arc(hx, hy, Math.max(4 * dpr, (state.brush.size * 0.5) * pxScale), 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
      }
    }

    const axisLabel = !state.edit.repeatH && !state.edit.repeatV
      ? "1×1 SINGLE"
      : state.edit.repeatH && state.edit.repeatV
        ? repX + "×" + repY + " 2D GRID (PREVIEW ONLY)"
        : state.edit.repeatH
          ? repX + "×1 H-STRIP (PREVIEW ONLY)"
          : "1×" + repY + " V-STRIP (PREVIEW ONLY)";
    const toolTag = state.brush.tool === "eraser" ? " · ERASER" : state.brush.tool === "clone" ? " · CLONE STAMP" : "";
    $("editOverlayMode").textContent = state.editSubTab === "pins" ? "PERSPECTIVE PINS (TL / TR / BR / BL)" : "EDIT PREVIEW · " + axisLabel + toolTag;

    // Position Perspective Pin handles relative to displayed tile rect
    if (state.editSubTab === "pins") {
      $("pinOverlay").hidden = false;
      state.pinTileRect = { x: startX / dpr, y: startY / dpr, w: tileDrawW / dpr, h: tileDrawH / dpr, fw: frame.clientWidth, fh: frame.clientHeight };
      updatePinOverlayDom();
    } else {
      $("pinOverlay").hidden = true;
    }
  }

  function updatePinOverlayDom() {
    const r = state.pinTileRect;
    if (!r || !r.fw || !r.fh) return;
    const names = ["topLeft", "topRight", "bottomRight", "bottomLeft"];
    const svgPts = [];
    names.forEach(name => {
      const pt = state.pins[name];
      const px = r.x + pt.x * r.w;
      const py = r.y + pt.y * r.h;
      const handle = document.querySelector('.pin-handle[data-pin="' + name + '"]');
      if (handle) {
        handle.style.left = px + "px";
        handle.style.top = py + "px";
      }
      svgPts.push(((px / r.fw) * 1000).toFixed(1) + "," + ((py / r.fh) * 1000).toFixed(1));
    });
    $("pinQuadPoly").setAttribute("points", svgPts.join(" "));
    const check = Core.validateQuad(state.pins);
    $("pinValidationBanner").hidden = check.isValid;
    $("pinValidationBanner").textContent = check.reason || "Invalid quadrilateral.";
    $("pinApplyButton").disabled = !check.isValid || !state.originalBuffer;
  }

  function resetPinsToInset() {
    state.pins.topLeft = { x: 0.12, y: 0.12 };
    state.pins.topRight = { x: 0.88, y: 0.12 };
    state.pins.bottomRight = { x: 0.88, y: 0.88 };
    state.pins.bottomLeft = { x: 0.12, y: 0.88 };
  }

  function applyPerspectivePinsAction() {
    if (!state.originalBuffer) return;
    const check = Core.validateQuad(state.pins);
    if (!check.isValid) {
      setStatus(check.reason);
      return;
    }
    try {
      const rectified = Core.rectifyPerspectivePins(state.originalBuffer, state.pins, {
        outputWidth: state.pins.outWidth,
        outputHeight: state.pins.outHeight,
        fillTransparentOutside: state.pins.transparentOutside,
        highQualityBicubic: true
      });
      state.rectifiedBuffer = rectified;
      state.pins.applied = true;
      state.layerStack = Core.createLayerStack(Core.cloneBuffer(rectified), "Rectified Base");
      bumpSourceRevision();
      state.edit.outWidth = rectified.width;
      state.edit.outHeight = rectified.height;
      state.editSubTab = "crop";
      syncEditTabs();
      syncEditInputsFromState();
      renderLayerPanel();
      reprocessWorkingTile();
      markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
      rebuildDirtyMaps();
      commitHistory("Apply Perspective Pins", true);
      setStatus("Perspective pins rectified (" + rectified.width + "×" + rectified.height + ") · run edge check before export");
    } catch (err) {
      setStatus(err.message || "Perspective rectification failed.");
    }
  }

  // Channel Tabs & Dynamic Android-Parity Controls
  function renderTabs() {
    document.querySelectorAll(".channel-tab[data-channel]").forEach(btn => {
      const sel = btn.dataset.channel === state.activeChannel;
      btn.classList.toggle("active", sel);
      btn.setAttribute("aria-selected", sel ? "true" : "false");
    });
    const meta = CHANNELS[state.activeChannel];
    $("activeChannelTitle").textContent = meta.title;
    $("mapChannelName").textContent = meta.title;
    $("mapColorSpace").textContent = state.activeChannel === "normal"
      ? "Linear · " + (state.settings.normal.convention === "directx" ? "-Y DirectX" : "+Y OpenGL")
      : meta.colorSpace;
    updateChannelStatusChip();
  }

  function renderControls() {
    const list = $("controlList");
    list.replaceChildren();
    if (!state.workingTileBuffer) {
      list.innerHTML = '<p class="empty-controls">Open a source image to activate all 5 Android-parity PBR channels.</p>';
      return;
    }
    const ch = state.activeChannel;
    const cfg = CHANNELS[ch];
    const currentSettings = state.settings[ch];

    cfg.controls.forEach(def => {
      const row = document.createElement("div");
      row.className = "control-row";
      const val = currentSettings[def.key] !== undefined ? currentSettings[def.key] : def.def;

      if (def.type === "checkbox") {
        const label = document.createElement("label");
        label.className = "check-row";
        const cb = document.createElement("input");
        cb.type = "checkbox";
        cb.checked = Boolean(val);
        cb.addEventListener("change", () => {
          currentSettings[def.key] = cb.checked;
          markDirty([ch]);
          rebuildDirtyMaps();
          commitHistory(cfg.title + " " + def.label);
        });
        label.append(cb, " " + def.label);
        row.append(label);
      } else if (def.type === "select") {
        const label = document.createElement("label");
        label.textContent = def.label;
        label.htmlFor = "pbr-" + ch + "-" + def.key;
        const sel = document.createElement("select");
        sel.id = "pbr-" + ch + "-" + def.key;
        def.options.forEach(([optVal, optText]) => {
          const o = document.createElement("option");
          o.value = optVal;
          o.textContent = optText;
          if (val === optVal) o.selected = true;
          sel.append(o);
        });
        sel.addEventListener("change", () => {
          currentSettings[def.key] = sel.value;
          renderTabs();
          markDirty([ch]);
          rebuildDirtyMaps();
          commitHistory(cfg.title + " " + def.label);
        });
        row.append(label, sel);
      } else {
        const label = document.createElement("label");
        label.textContent = def.label;
        label.htmlFor = "pbr-" + ch + "-" + def.key;
        const out = document.createElement("output");
        out.textContent = Number(val).toFixed(def.step >= 1 ? 0 : 2) + (def.unit || "");
        const inp = document.createElement("input");
        inp.id = "pbr-" + ch + "-" + def.key;
        inp.type = "range";
        inp.min = def.min;
        inp.max = def.max;
        inp.step = def.step;
        inp.value = String(val);
        inp.addEventListener("input", () => {
          const num = Number(inp.value);
          currentSettings[def.key] = num;
          out.textContent = num.toFixed(def.step >= 1 ? 0 : 2) + (def.unit || "");
          markDirty([ch]);
          if (state.debounceTimer) clearTimeout(state.debounceTimer);
          state.debounceTimer = setTimeout(() => rebuildDirtyMaps(), 35);
        });
        inp.addEventListener("change", () => {
          commitHistory(cfg.title + " " + def.label);
        });
        row.append(label, out, inp);
      }
      list.append(row);
    });

    const desc = document.createElement("p");
    desc.className = "empty-controls";
    desc.textContent = cfg.description;
    list.append(desc);
  }

  function canvasToPngBytes(canvas) {
    return new Promise((resolve, reject) => {
      canvas.toBlob(async blob => {
        if (!blob) { reject(new Error("PNG encoding failed.")); return; }
        resolve(new Uint8Array(await blob.arrayBuffer()));
      }, "image/png");
    });
  }

  function triggerBlobDownload(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  function downloadActiveMap() {
    const canvas = state.mapCanvases[state.activeChannel];
    if (!canvas) { setStatus("Generate maps before exporting."); return; }
    const base = (state.sourceName.replace(/\.[^.]+$/, "") || "material");
    canvas.toBlob(blob => {
      if (!blob) { setStatus("PNG export failed."); return; }
      triggerBlobDownload(blob, base + "_" + state.activeChannel + ".png");
      setStatus("Exported " + CHANNELS[state.activeChannel].title + " PNG");
    }, "image/png");
  }

  function exportAllMaps() {
    const keys = ["baseColor", "normal", "height", "roughness", "metallic"];
    const base = (state.sourceName.replace(/\.[^.]+$/, "") || "material");
    let count = 0;
    keys.forEach((k, idx) => {
      const c = state.mapCanvases[k];
      if (!c) return;
      count += 1;
      setTimeout(() => {
        c.toBlob(blob => {
          if (blob) triggerBlobDownload(blob, base + "_" + k + ".png");
        }, "image/png");
      }, idx * 140);
    });
    if (!count) setStatus("Generate maps before exporting.");
    else setStatus("Exported " + count + " channel PNGs (" + base + "_*)");
  }

  // Shared .ssmat ZIP archive Export & Import (matching root docs/SHARED_MATERIAL_FORMAT.md)
  async function saveSsmatArchive() {
    if (!state.workingTileCanvas || !state.mapCanvases.baseColor) {
      setStatus("Generate maps before saving a .ssmat archive.");
      return;
    }
    try {
      setStatus("Packaging .ssmat archive…");
      const base = (state.sourceName.replace(/\.[^.]+$/, "") || "material");
      const mapFiles = {
        baseColor: "textures/basecolor.png",
        normal: "textures/normal.png",
        height: "textures/height.png",
        roughness: "textures/roughness.png",
        metallic: "textures/metallic.png"
      };

      const entries = [];
      const mapsMeta = {};
      for (const ch of Object.keys(mapFiles)) {
        const canvas = state.mapCanvases[ch];
        if (!canvas) continue;
        const bytes = await canvasToPngBytes(canvas);
        const hash = await Core.sha256Hex(bytes);
        entries.push({ name: mapFiles[ch], data: bytes });
        mapsMeta[ch] = {
          channel: ch,
          path: mapFiles[ch],
          width: canvas.width,
          height: canvas.height,
          bitDepth: 8,
          pixelFormat: "RGBA8",
          colorSpace: ch === "baseColor" ? "sRGB" : "linear",
          normalConvention: ch === "normal" ? state.settings.normal.convention : undefined,
          wrapMode: "repeat",
          settings: state.settings[ch],
          sha256: hash
        };
      }

      const sourceBytes = await canvasToPngBytes(bufferToCanvas(state.originalBuffer || state.workingTileBuffer));
      const sourceHash = await Core.sha256Hex(sourceBytes);
      entries.push({ name: "source/source-tile.png", data: sourceBytes });

      const manifest = Object.assign({}, state.extraManifestMetadata || {}, {
        format: "seamless-studio-material",
        formatVersion: { major: 1, minor: 0 },
        application: { name: "Seamless Studio PBR Web", version: "2.0.0", algorithmVersion: Core.ALGORITHM_VERSION },
        material: {
          name: base,
          updatedAt: new Date().toISOString()
        },
        source: {
          filename: state.sourceName,
          path: "source/source-tile.png",
          width: (state.originalBuffer || state.workingTileBuffer).width,
          height: (state.originalBuffer || state.workingTileBuffer).height,
          sha256: sourceHash,
          edit: cloneSnapshot().edit,
          perspectivePins: state.pins
        },
        seamless: {
          algorithmVersion: Core.ALGORITHM_VERSION,
          blendLevel: state.edit.seamLevel,
          seed: state.settings.seed,
          blendWidth: state.edit.blendWidth,
          blendSoftness: state.edit.blendSoftness
        },
        maps: mapsMeta,
        preview: Object.assign({}, state.preview, { relief: state.relief }),
        environment: {
          mode: state.preview.mode,
          exposure: state.preview.envExposure,
          rotation: state.preview.envRotation,
          intensity: state.preview.envIntensity,
          prefilterStatus: "unprefiltered-preview-only"
        },
        portability: { relativePathsOnly: true }
      });

      const manifestBytes = new TextEncoder().encode(JSON.stringify(manifest, null, 2));
      entries.unshift({ name: "manifest.json", data: manifestBytes });
      const zipBytes = Core.buildStoredZip(entries);
      triggerBlobDownload(new Blob([zipBytes], { type: "application/zip" }), base + ".ssmat");
      setStatus("Saved " + base + ".ssmat archive (" + (zipBytes.length / 1024).toFixed(0) + " KiB)");
    } catch (err) {
      setStatus("Archive export failed: " + String(err.message || err));
    }
  }

  async function loadProjectFile(file) {
    if (!file) return;
    if (file.size <= 0 || file.size > 96 * 1024 * 1024) {
      setStatus("Project archive exceeds 96 MiB limit.");
      return;
    }
    try {
      const buf = new Uint8Array(await file.arrayBuffer());
      // Check JSON recovery vs ZIP .ssmat
      if (buf[0] === 0x7b) {
        const payload = JSON.parse(new TextDecoder().decode(buf));
        await restoreFromJsonPayload(payload);
        return;
      }
      const entries = await Core.readZipEntries(buf);
      if (!entries["manifest.json"]) throw new Error("Archive missing manifest.json.");
      const manifest = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(entries["manifest.json"]));
      if (manifest.format !== "seamless-studio-material") throw new Error("Unsupported manifest format.");
      if (!manifest.formatVersion || Number(manifest.formatVersion.major) > 1) {
        throw new Error("Unsupported .ssmat major version.");
      }

      // Verify SHA-256 hashes of referenced maps before using
      for (const ch of Object.keys(manifest.maps || {})) {
        const m = manifest.maps[ch];
        const asset = entries[m.path];
        if (!asset) throw new Error("Missing referenced texture in archive: " + m.path);
        if (m.sha256) {
          const actual = await Core.sha256Hex(asset);
          if (actual !== m.sha256) throw new Error("Checksum mismatch for " + m.path);
        }
      }

      state.extraManifestMetadata = manifest;
      if (manifest.settings || manifest.maps) {
        Object.keys(CHANNELS).forEach(ch => {
          if (manifest.maps && manifest.maps[ch] && manifest.maps[ch].settings) {
            state.settings[ch] = Object.assign(state.settings[ch], manifest.maps[ch].settings);
          }
        });
      }
      if (manifest.seamless && Number.isFinite(manifest.seamless.seed)) {
        state.settings.seed = manifest.seamless.seed;
      }
      if (manifest.source && manifest.source.edit) {
        Object.assign(state.edit, manifest.source.edit);
      }
      if (manifest.source && manifest.source.perspectivePins) {
        Object.assign(state.pins, manifest.source.perspectivePins);
      }

      const sourceEntryPath = (manifest.source && manifest.source.path && entries[manifest.source.path])
        ? manifest.source.path
        : (manifest.maps && manifest.maps.baseColor ? manifest.maps.baseColor.path : null);
      if (!sourceEntryPath || !entries[sourceEntryPath]) {
        throw new Error("Archive missing source or basecolor texture.");
      }
      if (manifest.source && manifest.source.sha256 && entries[manifest.source.path]) {
        const srcHash = await Core.sha256Hex(entries[manifest.source.path]);
        if (srcHash !== manifest.source.sha256) throw new Error("Source image checksum mismatch.");
      }
      const img = await decodeBlobToImage(new Blob([entries[sourceEntryPath]], { type: "image/png" }));
      const decoded = imageToBuffer(img, 2048);
      loadDecodedSource(decoded, (manifest.source && manifest.source.filename) || file.name);
      setStatus("Imported .ssmat archive: " + file.name);
    } catch (err) {
      setStatus("Archive error: " + String(err.message || err));
    }
  }

  function bufferToPngDataUrl(buf) {
    return bufferToCanvas(buf).toDataURL("image/png");
  }

  function decodeDataUrlToBuffer(dataUrl) {
    const m = /^data:(image\/[a-z0-9.+-]+);base64,([A-Za-z0-9+/=]+)$/i.exec(dataUrl || "");
    if (!m) throw new Error("Project image data URL is malformed or unsafe.");
    const bin = atob(m[2]);
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i += 1) bytes[i] = bin.charCodeAt(i);
    return decodeBlobToImage(new Blob([bytes], { type: m[1] })).then(img => {
      try { return imageToBuffer(img, 2048); }
      finally { if (img && typeof img.close === "function") img.close(); }
    });
  }

  async function serializeEditableProject() {
    if (!state.originalBuffer || !state.layerStack) return null;
    const layers = [];
    for (const l of state.layerStack.layers) {
      const buf = Core.createBuffer(l.width, l.height, l.data);
      layers.push({
        id: l.id,
        name: l.name,
        width: l.width,
        height: l.height,
        visible: Boolean(l.visible),
        locked: Boolean(l.locked),
        dataUrl: bufferToPngDataUrl(buf)
      });
    }
    return {
      format: "seamless-studio-web-project",
      version: 2,
      timestamp: Date.now(),
      sourceRevision: state.sourceRevision,
      source: {
        name: state.sourceName,
        dataUrl: bufferToPngDataUrl(state.originalBuffer)
      },
      rectifiedDataUrl: state.rectifiedBuffer ? bufferToPngDataUrl(state.rectifiedBuffer) : null,
      activeLayerId: state.layerStack.activeLayerId,
      nextId: state.layerStack.nextId,
      layers: layers,
      settings: state.settings,
      edit: cloneMetaSnapshot().edit,
      pins: state.pins
    };
  }

  function openWipDatabase() {
    return new Promise((resolve, reject) => {
      if (typeof indexedDB === "undefined") { reject(new Error("IndexedDB unavailable")); return; }
      const req = indexedDB.open(WIP_DB_NAME, 1);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(WIP_STORE_NAME)) db.createObjectStore(WIP_STORE_NAME);
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error || new Error("IndexedDB open failed"));
    });
  }

  async function saveWipToIndexedDb() {
    const project = await serializeEditableProject();
    if (!project) return;
    const db = await openWipDatabase();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(WIP_STORE_NAME, "readwrite");
      tx.objectStore(WIP_STORE_NAME).put(project, WIP_RECORD_KEY);
      tx.oncomplete = () => { db.close(); resolve(); };
      tx.onerror = () => { db.close(); reject(tx.error); };
    });
  }

  async function loadWipFromIndexedDb() {
    const db = await openWipDatabase();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(WIP_STORE_NAME, "readonly");
      const req = tx.objectStore(WIP_STORE_NAME).get(WIP_RECORD_KEY);
      req.onsuccess = () => { db.close(); resolve(req.result || null); };
      req.onerror = () => { db.close(); reject(req.error); };
    });
  }

  async function restoreFromJsonPayload(payload) {
    if (!payload || !payload.source || typeof payload.source.dataUrl !== "string") {
      throw new Error("Recovery JSON does not include source data.");
    }
    const origBuf = await decodeDataUrlToBuffer(payload.source.dataUrl);
    let rectifiedBuf = null;
    if (typeof payload.rectifiedDataUrl === "string") {
      rectifiedBuf = await decodeDataUrlToBuffer(payload.rectifiedDataUrl);
    }
    let layerStack = null;
    if (Array.isArray(payload.layers) && payload.layers.length) {
      const decodedLayers = [];
      for (const l of payload.layers) {
        const lBuf = await decodeDataUrlToBuffer(l.dataUrl);
        decodedLayers.push(Core.createLayer(l.id, l.name, lBuf.width, lBuf.height, lBuf.data, {
          visible: l.visible !== false,
          locked: Boolean(l.locked)
        }));
      }
      layerStack = {
        width: decodedLayers[0].width,
        height: decodedLayers[0].height,
        nextId: Number(payload.nextId) || (decodedLayers.length + 1),
        activeLayerId: payload.activeLayerId || decodedLayers[0].id,
        layers: decodedLayers
      };
    }
    if (payload.settings) state.settings = Object.assign(Core.defaultPbrSettings(), payload.settings);
    if (payload.edit) Object.assign(state.edit, payload.edit);
    if (payload.pins) Object.assign(state.pins, payload.pins);
    loadDecodedSource(origBuf, (payload.source && payload.source.name) || "recovered.png", {
      layerStack: layerStack,
      rectifiedBuffer: rectifiedBuf,
      sourceRevision: payload.sourceRevision || 1,
      pinsApplied: Boolean(payload.pins && payload.pins.applied)
    });
    setStatus("Restored project" + (layerStack ? (" with " + layerStack.layers.length + " layer(s)") : ""));
  }

  function saveAutosaveDraft() {
    try {
      const payload = {
        timestamp: Date.now(),
        sourceName: state.sourceName,
        snapshot: cloneMetaSnapshot()
      };
      localStorage.setItem(AUTOSAVE_KEY, JSON.stringify(payload));
    } catch (_) {
      // Storage may be restricted on some file:// browser policies; ignore safely
    }
    if (state.originalBuffer && state.layerStack) {
      if (state.wipSaveTimer) clearTimeout(state.wipSaveTimer);
      state.wipSaveTimer = setTimeout(() => { void saveWipToIndexedDb().catch(() => {}); }, 350);
    }
  }

  async function checkPreviousAutosave() {
    try {
      const wip = await loadWipFromIndexedDb().catch(() => null);
      if (wip && wip.source && wip.source.name) {
        state.pendingRecovery = { isFullWip: true, wip: wip, sourceName: wip.source.name };
        $("recoveryMessage").textContent = "Recoverable full WIP project (“" + wip.source.name + "”, " + (wip.layers ? wip.layers.length : 1) + " layer(s)) found locally.";
        $("recoveryBar").hidden = false;
        return;
      }
      const raw = localStorage.getItem(AUTOSAVE_KEY);
      if (!raw) return;
      const parsed = JSON.parse(raw);
      if (parsed && parsed.snapshot && parsed.sourceName) {
        state.pendingRecovery = parsed;
        $("recoveryMessage").textContent = "Saved settings draft for “" + parsed.sourceName + "” found locally.";
        $("recoveryBar").hidden = false;
      }
    } catch (_) {}
  }

  // Contrast-aware custom accent fix (overrides body[data-theme] token scope cleanly)
  function computeContrastForeground(hex) {
    const m = /^#?([0-9a-f]{6})$/i.exec(hex || "");
    if (!m) return "#08131b";
    const num = parseInt(m[1], 16);
    const r = ((num >> 16) & 255) / 255;
    const g = ((num >> 8) & 255) / 255;
    const b = (num & 255) / 255;
    const lin = c => (c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
    const lum = 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
    return lum > 0.42 ? "#0b1118" : "#ffffff";
  }

  function applyAppearance() {
    const theme = $("themeSelect").value;
    const preset = $("workspacePreset").value;
    const customEnabled = $("customAccentToggle").checked;
    const accent = $("accentPicker").value;

    document.body.dataset.theme = theme;
    document.body.dataset.preset = preset;
    document.body.dataset.artwork = $("artworkToggle").checked ? "on" : "off";
    document.body.style.setProperty("--artwork-opacity", (Number($("artworkOpacity").value) / 100).toString());

    const themeDefaults = {
      graphite: "#38bdf8",
      midnight: "#62c7ff",
      emerald: "#65d6a4",
      bronze: "#e0ac70",
      porcelain: "#2368c8"
    };
    const effectiveAccent = customEnabled ? accent : (themeDefaults[theme] || "#38bdf8");
    document.body.style.setProperty("--accent", effectiveAccent);
    document.body.style.setProperty("--accent-fg", computeContrastForeground(effectiveAccent));
    $("appearanceDialog").close();
    renderEditViewport();
  }

  function syncEditInputsFromState() {
    $("editOutWidth").value = String(state.edit.outWidth);
    $("editOutHeight").value = String(state.edit.outHeight);
    $("editOutWidthOut").textContent = state.edit.outWidth + "×" + state.edit.outHeight;
    $("editCropZoom").value = String(state.edit.cropZoom);
    $("editCropZoomVal").textContent = state.edit.cropZoom.toFixed(2) + "×";
    $("editCropPanX").value = String(state.edit.cropPanX);
    $("editCropPanXVal").textContent = state.edit.cropPanX.toFixed(2);
    $("editCropPanY").value = String(state.edit.cropPanY);
    $("editCropPanYVal").textContent = state.edit.cropPanY.toFixed(2);
    $("editSeamLevel").value = String(state.edit.seamLevel);
    $("editSeamLevelVal").textContent = state.edit.seamLevel === 0 ? "0 (Off)" : String(state.edit.seamLevel);
    $("editSeamWidth").value = String(state.edit.blendWidth);
    $("editSeamWidthVal").textContent = state.edit.blendWidth.toFixed(2);
    $("editSeamSoftness").value = String(state.edit.blendSoftness);
    $("editSeamSoftnessVal").textContent = state.edit.blendSoftness.toFixed(2);
    $("editSeamAlgorithm").value = state.edit.seamAlgorithm;
    $("editSeamMultiscaleControls").hidden = state.edit.seamAlgorithm !== "multiscale";
    $("editMirrorControls").hidden = state.edit.seamAlgorithm !== "mirror";
    $("editMirrorSourceOffset").value = String(state.edit.mirrorSourceOffsetPx);
    $("editMirrorSourceOffsetVal").textContent = state.edit.mirrorSourceOffsetPx + " px";
    $("editMirrorBlendDistance").value = String(state.edit.mirrorBlendDistancePx);
    $("editMirrorBlendDistanceVal").textContent = state.edit.mirrorBlendDistancePx + " px";
    $("editMirrorOpacity").value = String(state.edit.mirrorOpacity);
    $("editMirrorOpacityVal").textContent = Math.round(state.edit.mirrorOpacity * 100) + "%";

    const prep = state.settings.baseColor;
    const prepFields = [
      ["Hue","hueShift",v => Math.round(v) + "°"],
      ["Saturation","saturation",v => v.toFixed(2)],
      ["Lightness","lightness",v => v.toFixed(2)],
      ["InputBlack","inputBlack",v => v.toFixed(2)],
      ["InputWhite","inputWhite",v => v.toFixed(2)],
      ["Gamma","gamma",v => v.toFixed(2)],
      ["OutputBlack","outputBlack",v => v.toFixed(2)],
      ["OutputWhite","outputWhite",v => v.toFixed(2)]
    ];
    prepFields.forEach(([name,key,format]) => {
      const input = $("editPrep" + name);
      const output = $("editPrep" + name + "Val");
      if (input) input.value = String(prep[key]);
      if (output) output.textContent = format(prep[key]);
    });

    $("editScale").value = String(state.edit.scale);
    $("editScaleVal").textContent = state.edit.scale.toFixed(2) + "×";
    $("editRotation").value = String(state.edit.rotationDegrees);
    $("editRotationVal").textContent = state.edit.rotationDegrees + "°";
    $("editOffsetX").value = String(state.edit.offsetX);
    $("editOffsetXVal").textContent = state.edit.offsetX.toFixed(2);
    $("editOffsetY").value = String(state.edit.offsetY);
    $("editOffsetYVal").textContent = state.edit.offsetY.toFixed(2);
    $("editFillPolicy").value = state.edit.fillPolicy;

    $("pinTransparentOutside").checked = state.pins.transparentOutside;
    $("pinLockAspect").checked = state.pins.lockAspect;
    $("pinOutWidth").value = String(state.pins.outWidth);
    $("pinOutHeight").value = String(state.pins.outHeight);
  }

  function syncEditTabs() {
    document.querySelectorAll("[data-edit-tab]").forEach(btn => {
      const active = btn.dataset.editTab === state.editSubTab;
      btn.classList.toggle("active", active);
      btn.setAttribute("aria-selected", active ? "true" : "false");
    });
    $("editSubCrop").hidden = state.editSubTab !== "crop";
    if ($("editSubLayers")) $("editSubLayers").hidden = state.editSubTab !== "layers";
    $("editSubTransform").hidden = state.editSubTab !== "transform";
    $("editSubPins").hidden = state.editSubTab !== "pins";
    renderEditViewport();
  }

  function switchWorkspace(ws) {
    state.workspace = ws === "edit" ? "edit" : "pbr";
    document.body.dataset.workspace = state.workspace;
    $("workspaceEdit").hidden = state.workspace !== "edit";
    $("workspacePbr").hidden = state.workspace !== "pbr";
    document.querySelectorAll("[data-workspace-tab]").forEach(btn => {
      const sel = btn.dataset.workspaceTab === state.workspace;
      btn.classList.toggle("active", sel);
      btn.setAttribute("aria-selected", sel ? "true" : "false");
    });
    if (state.workspace === "edit") renderEditViewport();
    else {
      state.previewRenderer?.resize();
      renderMapPreview();
    }
  }

  function bindEditWorkspaceEvents() {
    document.querySelectorAll("[data-edit-tab]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.editSubTab = btn.dataset.editTab;
        syncEditTabs();
      });
    });

    const wireRange = (id, key, fmt, targetObj, onAfter) => {
      const el = $(id);
      el.addEventListener("input", () => {
        targetObj[key] = Number(el.value);
        const out = $(id + "Val");
        if (out) out.textContent = fmt(targetObj[key]);
        onAfter();
      });
      el.addEventListener("change", () => commitHistory("Edit " + key));
    };

    wireRange("editCropZoom", "cropZoom", v => v.toFixed(2) + "×", state.edit, reprocessWorkingTile);
    wireRange("editCropPanX", "cropPanX", v => v.toFixed(2), state.edit, reprocessWorkingTile);
    wireRange("editCropPanY", "cropPanY", v => v.toFixed(2), state.edit, reprocessWorkingTile);
    wireRange("editSeamLevel", "seamLevel", v => v === 0 ? "0 (Off)" : String(v), state.edit, reprocessWorkingTile);
    wireRange("editSeamWidth", "blendWidth", v => v.toFixed(2), state.edit, reprocessWorkingTile);
    wireRange("editSeamSoftness", "blendSoftness", v => v.toFixed(2), state.edit, reprocessWorkingTile);
    wireRange("editMirrorSourceOffset", "mirrorSourceOffsetPx", v => Math.round(v) + " px", state.edit, reprocessWorkingTile);
    wireRange("editMirrorBlendDistance", "mirrorBlendDistancePx", v => Math.round(v) + " px", state.edit, reprocessWorkingTile);
    wireRange("editMirrorOpacity", "mirrorOpacity", v => Math.round(v * 100) + "%", state.edit, reprocessWorkingTile);
    $("editSeamAlgorithm").addEventListener("change", e => {
      state.edit.seamAlgorithm = e.target.value === "mirror" ? "mirror" : "multiscale";
      syncEditInputsFromState();
      reprocessWorkingTile();
      commitHistory("Seam algorithm");
    });

    const prepKeys = [
      ["Hue","hueShift",v => Math.round(v) + "°"],
      ["Saturation","saturation",v => v.toFixed(2)],
      ["Lightness","lightness",v => v.toFixed(2)],
      ["InputBlack","inputBlack",v => v.toFixed(2)],
      ["InputWhite","inputWhite",v => v.toFixed(2)],
      ["Gamma","gamma",v => v.toFixed(2)],
      ["OutputBlack","outputBlack",v => v.toFixed(2)],
      ["OutputWhite","outputWhite",v => v.toFixed(2)]
    ];
    prepKeys.forEach(([name,key,format]) => {
      const input = $("editPrep" + name);
      const output = $("editPrep" + name + "Val");
      const settings = state.settings.baseColor;
      input.value = String(settings[key]);
      output.textContent = format(settings[key]);
      input.addEventListener("input", () => {
        settings[key] = Number(input.value);
        output.textContent = format(settings[key]);
        markDirty(["baseColor"]);
        if (state.debounceTimer) clearTimeout(state.debounceTimer);
        state.debounceTimer = setTimeout(() => rebuildDirtyMaps(), 35);
      });
      input.addEventListener("change", () => commitHistory("Pre-PBR Base Color " + key));
    });
    wireRange("editScale", "scale", v => v.toFixed(2) + "×", state.edit, reprocessWorkingTile);
    wireRange("editRotation", "rotationDegrees", v => Math.round(v) + "°", state.edit, reprocessWorkingTile);
    wireRange("editOffsetX", "offsetX", v => v.toFixed(2), state.edit, reprocessWorkingTile);
    wireRange("editOffsetY", "offsetY", v => v.toFixed(2), state.edit, reprocessWorkingTile);

    $("editOutWidth").addEventListener("change", () => {
      state.edit.outWidth = Core.clamp(Math.round(Number($("editOutWidth").value) || 1024), 64, 4096);
      syncEditInputsFromState();
      reprocessWorkingTile();
      commitHistory("Output width");
    });
    $("editOutHeight").addEventListener("change", () => {
      state.edit.outHeight = Core.clamp(Math.round(Number($("editOutHeight").value) || 1024), 64, 4096);
      syncEditInputsFromState();
      reprocessWorkingTile();
      commitHistory("Output height");
    });
    $("editFillPolicy").addEventListener("change", e => {
      state.edit.fillPolicy = e.target.value;
      reprocessWorkingTile();
      commitHistory("Fill policy");
    });
    $("editRotMinus90").addEventListener("click", () => {
      state.edit.rotationDegrees = ((state.edit.rotationDegrees - 90 + 540) % 360) - 180;
      syncEditInputsFromState();
      reprocessWorkingTile();
      commitHistory("Rotate -90°");
    });
    $("editRotPlus90").addEventListener("click", () => {
      state.edit.rotationDegrees = ((state.edit.rotationDegrees + 90 + 540) % 360) - 180;
      syncEditInputsFromState();
      reprocessWorkingTile();
      commitHistory("Rotate +90°");
    });
    $("editResetTransform").addEventListener("click", () => {
      state.edit.scale = 1;
      state.edit.rotationDegrees = 0;
      state.edit.offsetX = 0;
      state.edit.offsetY = 0;
      syncEditInputsFromState();
      reprocessWorkingTile();
      commitHistory("Reset transform");
    });

    // Independent H / V preview repeat switches (strictly preview-only)
    $("editRepeatH").addEventListener("change", e => { state.edit.repeatH = e.target.checked; renderEditViewport(); });
    $("editRepeatV").addEventListener("change", e => { state.edit.repeatV = e.target.checked; renderEditViewport(); });
    $("editTileCountX").addEventListener("change", e => {
      state.edit.tileCountX = Core.clamp(Math.round(Number(e.target.value) || 3), 1, 5);
      e.target.value = String(state.edit.tileCountX);
      renderEditViewport();
    });
    $("editTileCountY").addEventListener("change", e => {
      state.edit.tileCountY = Core.clamp(Math.round(Number(e.target.value) || 3), 1, 5);
      e.target.value = String(state.edit.tileCountY);
      renderEditViewport();
    });
    $("editBackdrop").addEventListener("change", e => { state.edit.backdrop = e.target.value; renderEditViewport(); });
    $("editCheckerScale").addEventListener("input", e => {
      state.edit.checkerScale = Number(e.target.value);
      $("editCheckerScaleVal").textContent = state.edit.checkerScale.toFixed(2) + "×";
      renderEditViewport();
    });

    $("editFitBtn").addEventListener("click", () => {
      state.edit.viewZoom = 0;
      state.edit.viewPanX = 0;
      state.edit.viewPanY = 0;
      renderEditViewport();
    });
    $("editOneToOneBtn").addEventListener("click", () => {
      state.edit.viewZoom = 1;
      state.edit.viewPanX = 0;
      state.edit.viewPanY = 0;
      renderEditViewport();
    });
    $("editBeforeAfterBtn").addEventListener("click", () => {
      state.edit.beforeAfterOriginal = !state.edit.beforeAfterOriginal;
      $("editBeforeAfterBtn").setAttribute("aria-pressed", state.edit.beforeAfterOriginal ? "true" : "false");
      $("editBeforeAfterBtn").classList.toggle("active", state.edit.beforeAfterOriginal);
      reprocessWorkingTile();
    });

    // Brush tools, Layer Stack, Edit pan/zoom + Perspective pin dragging
    const setBrushTool = tool => {
      state.brush.tool = tool;
      if (tool !== "clone") state.brush.pickingSource = false;
      document.querySelectorAll("[data-brush-tool]").forEach(b => {
        const active = b.dataset.brushTool === tool;
        b.classList.toggle("active", active);
        b.setAttribute("aria-pressed", active ? "true" : "false");
      });
      $("editCanvas").style.cursor = (tool === "eraser" || tool === "clone") ? "crosshair" : "grab";
      updateBrushHeaderStatus();
      renderEditViewport();
    };

    document.querySelectorAll("[data-brush-tool]").forEach(btn => {
      btn.addEventListener("click", () => setBrushTool(btn.dataset.brushTool));
    });
    if ($("pickCloneSourceBtn")) {
      $("pickCloneSourceBtn").addEventListener("click", () => {
        state.brush.pickingSource = !state.brush.pickingSource;
        updateBrushHeaderStatus();
        setStatus(state.brush.pickingSource ? "Tap/click on image to pick Clone Stamp source point" : "Clone source selection cancelled");
      });
    }
    if ($("brushSize")) {
      $("brushSize").addEventListener("input", e => {
        state.brush.size = Number(e.target.value);
        $("brushSizeVal").textContent = state.brush.size + " px";
        renderEditViewport();
      });
    }
    if ($("brushHardness")) {
      $("brushHardness").addEventListener("input", e => {
        state.brush.hardness = Number(e.target.value);
        $("brushHardnessVal").textContent = state.brush.hardness.toFixed(2);
      });
    }
    if ($("brushOpacity")) {
      $("brushOpacity").addEventListener("input", e => {
        state.brush.opacity = Number(e.target.value);
        $("brushOpacityVal").textContent = Math.round(state.brush.opacity * 100) + "%";
      });
    }
    if ($("brushWrapEdges")) {
      $("brushWrapEdges").addEventListener("change", e => { state.brush.wrapEdges = e.target.checked; });
    }
    if ($("cloneSampleMode")) {
      $("cloneSampleMode").addEventListener("change", e => { state.brush.sampleMode = e.target.value; });
    }
    if ($("addLayerButton")) {
      $("addLayerButton").addEventListener("click", () => {
        if (!state.layerStack) return;
        const res = Core.addEmptyLayer(state.layerStack);
        if (res.ok) {
          bumpSourceRevision();
          renderLayerPanel();
          commitHistory("Add layer", true);
          setStatus("Added " + res.layer.name);
        }
      });
    }
    if ($("resetSourceLayersBtn")) {
      $("resetSourceLayersBtn").addEventListener("click", () => {
        if (!state.originalBuffer) return;
        state.rectifiedBuffer = null;
        state.pins.applied = false;
        state.layerStack = Core.createLayerStack(Core.cloneBuffer(state.originalBuffer), "Base Texture");
        bumpSourceRevision();
        renderLayerPanel();
        reprocessWorkingTile();
        markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
        rebuildDirtyMaps();
        commitHistory("Reset to original source", true);
        setStatus("Restored immutable original source to base layer");
      });
    }

    const editCanvas = $("editCanvas");
    let editDrag = null;
    let activeStroke = null;
    editCanvas.addEventListener("pointerdown", e => {
      const canPaint = state.editSubTab !== "pins" && state.layerStack && !e.shiftKey && e.button !== 1 && e.button !== 2 &&
        (state.brush.tool === "eraser" || state.brush.tool === "clone");
      if (canPaint) {
        const pt = clientPointToLayerPoint(e.clientX, e.clientY);
        if (!pt) return;
        if (state.brush.tool === "clone" && (state.brush.pickingSource || e.altKey)) {
          state.brush.cloneSource = { x: pt.x, y: pt.y };
          state.brush.pickingSource = false;
          state.brush.hoverPoint = pt;
          updateBrushHeaderStatus();
          renderEditViewport();
          setStatus("Clone source set at (" + Math.round(pt.x) + ", " + Math.round(pt.y) + ")");
          return;
        }
        const activeLayer = Core.getActiveLayer(state.layerStack);
        if (!activeLayer || activeLayer.locked) {
          setStatus("Selected layer is locked. Unlock it before using " + state.brush.tool + ".");
          updateBrushHeaderStatus();
          return;
        }
        if (state.brush.tool === "clone" && !state.brush.cloneSource) {
          setStatus("Pick a Clone Stamp source point first (Alt+Click or Pick Source).");
          return;
        }
        editCanvas.setPointerCapture(e.pointerId);
        activeStroke = {
          tool: state.brush.tool,
          layerId: activeLayer.id,
          preStack: Core.cloneLayerStack(state.layerStack),
          sourcePoint: state.brush.cloneSource ? Object.assign({}, state.brush.cloneSource) : null,
          points: [pt],
          modifiedPixels: 0
        };
        const res = activeStroke.tool === "eraser"
          ? Core.applyEraserStroke(state.layerStack, activeStroke.layerId, activeStroke.points, state.brush)
          : Core.applyCloneStampStroke(state.layerStack, activeStroke.layerId, activeStroke.points, activeStroke.sourcePoint, state.brush);
        if (res.ok) activeStroke.modifiedPixels = res.modifiedPixels || 0;
        reprocessWorkingTile();
        return;
      }

      editCanvas.setPointerCapture(e.pointerId);
      editDrag = { x: e.clientX, y: e.clientY, px: state.edit.viewPanX, py: state.edit.viewPanY };
    });
    editCanvas.addEventListener("pointermove", e => {
      if (activeStroke) {
        const pt = clientPointToLayerPoint(e.clientX, e.clientY);
        if (!pt) return;
        activeStroke.points.push(pt);
        state.brush.hoverPoint = pt;
        if (activeStroke.tool === "clone" && activeStroke.sourcePoint) {
          const first = activeStroke.points[0];
          state.brush.liveSourcePoint = {
            x: activeStroke.sourcePoint.x + (pt.x - first.x),
            y: activeStroke.sourcePoint.y + (pt.y - first.y)
          };
        }
        state.layerStack = Core.cloneLayerStack(activeStroke.preStack);
        const res = activeStroke.tool === "eraser"
          ? Core.applyEraserStroke(state.layerStack, activeStroke.layerId, activeStroke.points, state.brush)
          : Core.applyCloneStampStroke(state.layerStack, activeStroke.layerId, activeStroke.points, activeStroke.sourcePoint, state.brush);
        if (res.ok) activeStroke.modifiedPixels = res.modifiedPixels || 0;
        reprocessWorkingTile();
        return;
      }
      if (editDrag) {
        state.edit.viewPanX = editDrag.px + (e.clientX - editDrag.x);
        state.edit.viewPanY = editDrag.py + (e.clientY - editDrag.y);
        renderEditViewport();
        return;
      }
      if (state.editSubTab !== "pins" && (state.brush.tool === "eraser" || state.brush.tool === "clone") && state.layerStack) {
        state.brush.hoverPoint = clientPointToLayerPoint(e.clientX, e.clientY);
        renderEditViewport();
      }
    });
    const finishActiveStroke = cancelled => {
      if (activeStroke) {
        const finished = activeStroke;
        activeStroke = null;
        state.brush.liveSourcePoint = null;
        if (cancelled) {
          state.layerStack = finished.preStack;
          reprocessWorkingTile();
          setStatus("Stroke cancelled");
          return;
        }
        if (finished.modifiedPixels > 0) {
          bumpSourceRevision();
          markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
          commitHistory(finished.tool === "eraser" ? "Eraser stroke" : "Clone Stamp stroke", true);
          renderEditViewport();
          setStatus((finished.tool === "eraser" ? "Eraser" : "Clone Stamp") + " updated " + finished.layerId + " (Rev " + state.sourceRevision + ")");
        }
      }
      editDrag = null;
    };
    editCanvas.addEventListener("pointerup", () => finishActiveStroke(false));
    editCanvas.addEventListener("pointercancel", () => finishActiveStroke(true));
    editCanvas.addEventListener("pointerleave", () => {
      if (!activeStroke && state.brush.hoverPoint) {
        state.brush.hoverPoint = null;
        renderEditViewport();
      }
    });
    editCanvas.addEventListener("wheel", e => {
      e.preventDefault();
      const base = state.edit.viewZoom > 0 ? state.edit.viewZoom : 0.75;
      state.edit.viewZoom = Core.clamp(base * (e.deltaY < 0 ? 1.12 : 0.89), 0.15, 6);
      renderEditViewport();
    }, { passive: false });

    document.querySelectorAll(".pin-handle").forEach(btn => {
      let pinDrag = null;
      btn.addEventListener("pointerdown", e => {
        e.stopPropagation();
        btn.setPointerCapture(e.pointerId);
        pinDrag = btn.dataset.pin;
      });
      btn.addEventListener("pointermove", e => {
        if (!pinDrag || !state.pinTileRect || state.pinTileRect.w <= 1 || state.pinTileRect.h <= 1) return;
        const rect = $("editViewportFrame").getBoundingClientRect();
        const lx = e.clientX - rect.left;
        const ly = e.clientY - rect.top;
        const nx = Core.clamp((lx - state.pinTileRect.x) / state.pinTileRect.w, -0.05, 1.05);
        const ny = Core.clamp((ly - state.pinTileRect.y) / state.pinTileRect.h, -0.05, 1.05);
        state.pins[pinDrag] = { x: nx, y: ny };
        updatePinOverlayDom();
      });
      btn.addEventListener("pointerup", () => { pinDrag = null; });
    });

    $("pinTransparentOutside").addEventListener("change", e => { state.pins.transparentOutside = e.target.checked; });
    $("pinLockAspect").addEventListener("change", e => { state.pins.lockAspect = e.target.checked; });
    $("pinOutWidth").addEventListener("change", () => {
      const prevW = Math.max(64, state.pins.outWidth);
      const nextW = Core.clamp(Math.round(Number($("pinOutWidth").value) || 1024), 64, 4096);
      if (state.pins.lockAspect) {
        state.pins.outHeight = Core.clamp(Math.round(state.pins.outHeight * (nextW / prevW)), 64, 4096);
      }
      state.pins.outWidth = nextW;
      syncEditInputsFromState();
    });
    $("pinOutHeight").addEventListener("change", () => {
      const prevH = Math.max(64, state.pins.outHeight);
      const nextH = Core.clamp(Math.round(Number($("pinOutHeight").value) || 1024), 64, 4096);
      if (state.pins.lockAspect) {
        state.pins.outWidth = Core.clamp(Math.round(state.pins.outWidth * (nextH / prevH)), 64, 4096);
      }
      state.pins.outHeight = nextH;
      syncEditInputsFromState();
    });
    $("pinFitButton").addEventListener("click", () => { resetPinsToInset(); updatePinOverlayDom(); });
    $("pinResetButton").addEventListener("click", () => {
      state.pins.topLeft = { x: 0, y: 0 };
      state.pins.topRight = { x: 1, y: 0 };
      state.pins.bottomRight = { x: 1, y: 1 };
      state.pins.bottomLeft = { x: 0, y: 1 };
      updatePinOverlayDom();
    });
    $("pinCancelButton").addEventListener("click", () => {
      state.rectifiedBuffer = null;
      state.pins.applied = false;
      state.layerStack = state.originalBuffer ? Core.createLayerStack(Core.cloneBuffer(state.originalBuffer), "Base Texture") : null;
      state.editSubTab = "crop";
      syncEditTabs();
      renderLayerPanel();
      reprocessWorkingTile();
    });
    $("pinApplyButton").addEventListener("click", applyPerspectivePinsAction);

    if ($("editSaveProjectJson")) {
      $("editSaveProjectJson").addEventListener("click", async () => {
        const proj = await serializeEditableProject();
        if (!proj) return;
        const base = state.sourceName.replace(/\.[^.]+$/, "") || "material";
        const blob = new Blob([JSON.stringify(proj)], { type: "application/json" });
        triggerBlobDownload(blob, base + "_layers_project.json");
        setStatus("Saved editable project JSON with " + proj.layers.length + " layer(s)");
      });
    }
    $("editDownloadPng").addEventListener("click", () => {
      if (!state.workingTileCanvas) return;
      const base = state.sourceName.replace(/\.[^.]+$/, "") || "tile";
      state.workingTileCanvas.toBlob(b => { if (b) triggerBlobDownload(b, base + "_edited.png"); }, "image/png");
    });
    $("editSendToPbr").addEventListener("click", () => {
      bumpSourceRevision();
      reprocessWorkingTile();
      markDirty(["baseColor", "normal", "height", "roughness", "metallic"]);
      switchWorkspace("pbr");
      rebuildDirtyMaps(true);
    });
  }

  function initialiseUi() {
    document.querySelectorAll("[data-workspace-tab]").forEach(btn => {
      btn.addEventListener("click", () => switchWorkspace(btn.dataset.workspaceTab));
    });

    bindImageImportEvents();
    $("projectFile").addEventListener("change", e => {
      const file = e.target.files && e.target.files[0];
      e.target.value = "";
      if (file) void loadProjectFile(file);
    });
    $("undoButton").addEventListener("click", undo);
    $("redoButton").addEventListener("click", redo);
    $("saveSsmatButton").addEventListener("click", saveSsmatArchive);
    $("exportAllButton").addEventListener("click", exportAllMaps);
    $("downloadMap").addEventListener("click", downloadActiveMap);
    $("generateMaps").addEventListener("click", () => rebuildDirtyMaps(true));
    $("cancelGenBtn").addEventListener("click", () => {
      if (state.pendingTask) { state.pendingTask.cancel(); state.pendingTask = null; }
      $("progressBanner").hidden = true;
      setStatus("Generation cancelled");
    });

    $("resetChannelBtn").addEventListener("click", () => {
      const def = Core.defaultPbrSettings()[state.activeChannel];
      state.settings[state.activeChannel] = Object.assign({}, def);
      renderControls();
      renderTabs();
      markDirty([state.activeChannel]);
      rebuildDirtyMaps();
      commitHistory("Reset " + CHANNELS[state.activeChannel].title);
    });

    document.querySelectorAll(".channel-tab[data-channel]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.activeChannel = btn.dataset.channel;
        renderTabs();
        renderMapPreview();
        renderControls();
      });
    });

    // Real 2D Map Zoom & Pan
    $("fitMap").addEventListener("click", () => { state.mapView.mode = "fit"; renderMapPreview(); });
    $("oneToOne").addEventListener("click", () => { state.mapView.mode = "one"; state.mapView.panX = 0; state.mapView.panY = 0; renderMapPreview(); });
    const mapFrame = $("mapPreviewFrame");
    mapFrame.addEventListener("pointerdown", e => {
      mapFrame.setPointerCapture(e.pointerId);
      state.mapView.drag = { x: e.clientX, y: e.clientY, px: state.mapView.panX, py: state.mapView.panY };
    });
    mapFrame.addEventListener("pointermove", e => {
      if (!state.mapView.drag) return;
      state.mapView.mode = "custom";
      state.mapView.panX = state.mapView.drag.px + (e.clientX - state.mapView.drag.x);
      state.mapView.panY = state.mapView.drag.py + (e.clientY - state.mapView.drag.y);
      renderMapPreview();
    });
    mapFrame.addEventListener("pointerup", () => { state.mapView.drag = null; });
    mapFrame.addEventListener("wheel", e => {
      e.preventDefault();
      state.mapView.mode = "custom";
      state.mapView.scale = Core.clamp(state.mapView.scale * (e.deltaY < 0 ? 1.15 : 0.86), 0.1, 8);
      renderMapPreview();
    }, { passive: false });

    // 3D Geometry / Projection / Mode / POM / HDRI controls
    const updateModelOverlay = () => {
      $("modelDimensions").textContent =
        state.preview.geometry.charAt(0).toUpperCase() + state.preview.geometry.slice(1) + " · " +
        (state.preview.projection === "orthographic" ? "Orthographic" : "Perspective") + " · " +
        state.preview.uvTiling + "×" + state.preview.uvTiling;
    };

    document.querySelectorAll("[data-geo]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.preview.geometry = btn.dataset.geo;
        document.querySelectorAll("[data-geo]").forEach(b => {
          const on = b === btn;
          b.classList.toggle("active", on);
          b.setAttribute("aria-pressed", on ? "true" : "false");
        });
        state.previewRenderer?.setGeometry(state.preview.geometry);
        updateModelOverlay();
      });
    });

    document.querySelectorAll("[data-proj]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.preview.projection = btn.dataset.proj;
        document.querySelectorAll("[data-proj]").forEach(b => {
          const on = b === btn;
          b.classList.toggle("active", on);
          b.setAttribute("aria-pressed", on ? "true" : "false");
        });
        state.previewRenderer?.setProjection(state.preview.projection);
        updateModelOverlay();
      });
    });

    $("previewMode").addEventListener("change", e => {
      state.preview.mode = e.target.value;
      $("envControlsStrip").hidden = state.preview.mode !== "hdri";
      state.previewRenderer?.setPreviewMode(state.preview.mode);
    });
    $("fovSlider").addEventListener("input", e => {
      state.preview.fov = Number(e.target.value);
      $("fovValue").textContent = state.preview.fov + "°";
      state.previewRenderer?.setFov(state.preview.fov);
    });
    $("pbrUvTiling").addEventListener("change", e => {
      state.preview.uvTiling = Number(e.target.value) || 1;
      state.previewRenderer?.setTiling(state.preview.uvTiling, state.preview.uvTiling);
      updateModelOverlay();
    });
    $("resetCamera").addEventListener("click", () => state.previewRenderer?.resetCamera());

    // POM Relief (preview-only; never regenerates Height map pixels)
    const syncPom = () => {
      state.relief.enabled = $("pomEnabled").checked;
      state.relief.depthAmount = Number($("pomDepth").value);
      state.relief.midpoint = Number($("pomMidpoint").value);
      state.relief.quality = $("pomQuality").value;
      $("pomDepthVal").textContent = state.relief.depthAmount.toFixed(2);
      $("pomMidVal").textContent = state.relief.midpoint.toFixed(2);
      state.previewRenderer?.setRelief(state.relief);
    };
    $("pomEnabled").addEventListener("change", syncPom);
    $("pomDepth").addEventListener("input", syncPom);
    $("pomMidpoint").addEventListener("input", syncPom);
    $("pomQuality").addEventListener("change", syncPom);
    $("pomResetBtn").addEventListener("click", () => {
      $("pomEnabled").checked = true;
      $("pomDepth").value = "0.65";
      $("pomMidpoint").value = "0.50";
      $("pomQuality").value = "medium";
      syncPom();
    });

    // HDRI preview-only controls
    const syncEnv = () => {
      state.preview.envExposure = Number($("envExposure").value);
      state.preview.envRotation = Number($("envRotation").value);
      state.preview.envIntensity = Number($("envIntensity").value);
      $("envExposureVal").textContent = state.preview.envExposure.toFixed(1);
      $("envRotationVal").textContent = state.preview.envRotation + "°";
      $("envIntensityVal").textContent = state.preview.envIntensity.toFixed(1);
      state.previewRenderer?.setEnvironmentSettings({
        exposure: state.preview.envExposure,
        rotation: state.preview.envRotation,
        intensity: state.preview.envIntensity
      });
    };
    $("envExposure").addEventListener("input", syncEnv);
    $("envRotation").addEventListener("input", syncEnv);
    $("envIntensity").addEventListener("input", syncEnv);

    const openPreviewAssetPicker = id => {
      const input = $(id);
      if (!input) { setStatus("Preview asset input is unavailable."); return; }
      input.value = "";
      try {
        if (typeof input.showPicker === "function") input.showPicker();
        else input.click();
      } catch (_) {
        try { input.click(); }
        catch (err) { setStatus("Could not open the local file picker: " + String(err.message || err)); }
      }
    };
    const loadPreviewAsset = async (file, kind) => {
      if (!file) return;
      if (!state.previewRenderer) { setStatus("3D preview is not available in this browser."); return; }
      if (file.size <= 0 || file.size > 128 * 1024 * 1024) { setStatus("Preview image must be between 1 byte and 128 MiB."); return; }
      if (!/^image\/(png|jpeg|webp|avif)$/i.test(file.type || "")) {
        setStatus("Choose a PNG, JPEG, WebP or AVIF image. HDR panoramas should be equirectangular (2:1)."); return;
      }
      let img = null;
      try {
        img = await decodeBlobToImage(file);
        const width = Number(img.width || img.naturalWidth || 0), height = Number(img.height || img.naturalHeight || 0);
        if (!width || !height || width > 16384 || height > 16384) throw new Error("Preview image dimensions are invalid or exceed 16384 px.");
        if (kind === "hdri" && Math.abs(width / height - 2) > 0.12) setStatus("Loaded panorama is not close to 2:1; HDRI projection may look distorted.");
        if (kind === "matcap") { state.previewRenderer.setMatcap(img); $("previewMode").value = "matcap"; }
        else { state.previewRenderer.setEnvironment(img); $("previewMode").value = "hdri"; }
        $("previewMode").dispatchEvent(new Event("change"));
        setStatus(kind === "matcap" ? "MatCap loaded · view-space reflection active" : "HDRI panorama loaded · unprefiltered environment preview active");
      } catch (err) { setStatus(err.message || "Preview asset could not be loaded."); }
      finally { if (img && typeof img.close === "function") img.close(); }
    };
    $("openMatcapButton").addEventListener("click", () => openPreviewAssetPicker("matcapFile"));
    $("openHdriButton").addEventListener("click", () => openPreviewAssetPicker("hdriFile"));
    $("matcapFile").addEventListener("change", e => {
      const input = e.currentTarget, file = input.files && input.files[0]; input.value = "";
      if (file) void loadPreviewAsset(file, "matcap");
    });
    $("hdriFile").addEventListener("change", e => {
      const input = e.currentTarget, file = input.files && input.files[0]; input.value = "";
      if (file) void loadPreviewAsset(file, "hdri");
    });

    // Appearance & Collapse
    $("appearanceButton").addEventListener("click", () => $("appearanceDialog").showModal());
    $("applyAppearance").addEventListener("click", e => { e.preventDefault(); applyAppearance(); });
    $("artworkOpacity").addEventListener("input", e => { $("artworkOpacityValue").textContent = e.target.value + "%"; });
    $("panelToggle").addEventListener("click", () => {
      const collapsed = $("nPanel").classList.toggle("collapsed");
      $("panelToggle").setAttribute("aria-expanded", collapsed ? "false" : "true");
    });

    // Keyboard shortcuts for Undo / Redo
    window.addEventListener("keydown", e => {
      if ((e.ctrlKey || e.metaKey) && !e.shiftKey && e.key.toLowerCase() === "z") {
        e.preventDefault();
        undo();
      } else if ((e.ctrlKey || e.metaKey) && (e.key.toLowerCase() === "y" || (e.shiftKey && e.key.toLowerCase() === "z"))) {
        e.preventDefault();
        redo();
      }
    });

    // Recovery banner actions
    $("restoreDraftButton").addEventListener("click", async () => {
      if (state.pendingRecovery && state.pendingRecovery.isFullWip && state.pendingRecovery.wip) {
        try {
          await restoreFromJsonPayload(state.pendingRecovery.wip);
        } catch (err) {
          setStatus("WIP restore failed: " + String(err && err.message ? err.message : err));
        }
      } else if (state.pendingRecovery && state.pendingRecovery.snapshot) {
        const snap = state.pendingRecovery.snapshot;
        state.settings = Object.assign(Core.defaultPbrSettings(), snap.settings || {});
        Object.assign(state.edit, snap.edit || {});
        state.pins = Object.assign({}, state.pins, snap.pins || {});
        syncEditInputsFromState();
        renderControls();
        setStatus("Restored settings draft for " + state.pendingRecovery.sourceName + " (re-open image to apply)");
      }
      $("recoveryBar").hidden = true;
    });
    $("discardDraftButton").addEventListener("click", () => {
      $("recoveryBar").hidden = true;
      try { localStorage.removeItem(AUTOSAVE_KEY); } catch (_) {}
      void openWipDatabase().then(db => {
        const tx = db.transaction(WIP_STORE_NAME, "readwrite");
        tx.objectStore(WIP_STORE_NAME).delete(WIP_RECORD_KEY);
        tx.oncomplete = () => db.close();
      }).catch(() => {});
    });

    window.addEventListener("resize", () => {
      renderMapPreview();
      if (state.workspace === "edit") renderEditViewport();
    });
    window.addEventListener("beforeunload", () => state.previewRenderer?.dispose());

    bindEditWorkspaceEvents();
    state.previewRenderer = window.createPreviewRenderer($("modelCanvas"), $("rendererStatus"), fallback => {
      $("webglFallback").hidden = !fallback;
      $("rendererDot").classList.toggle("offline", fallback);
    });

    renderTabs();
    renderControls();
    renderLayerPanel();
    void checkPreviousAutosave();
  }

  document.addEventListener("DOMContentLoaded", initialiseUi);
})();
