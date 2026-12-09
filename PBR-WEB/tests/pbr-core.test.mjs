import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
require("../src/pbr-core.js");
const Core = globalThis.PBRCore;

let passed = 0;
async function test(name, fn) {
  await fn();
  passed += 1;
  console.log("PASS", name);
}

function makePatternBuffer(w, h, fn) {
  const data = new Uint8ClampedArray(w * h * 4);
  for (let y = 0; y < h; y += 1) {
    for (let x = 0; x < w; x += 1) {
      const p = (y * w + x) * 4;
      const [r, g, b, a] = fn(x, y, w, h);
      data[p] = r;
      data[p + 1] = g;
      data[p + 2] = b;
      data[p + 3] = a;
    }
  }
  return Core.createBuffer(w, h, data);
}

await test("1x1, 2x3, and 5x3 non-square buffers run cleanly across all 5 PBR generators", () => {
  for (const [w, h] of [[1, 1], [2, 3], [5, 3], [16, 12]]) {
    const src = makePatternBuffer(w, h, (x, y) => [
      (x * 53 + 20) & 255,
      (y * 71 + 40) & 255,
      ((x + y) * 37 + 80) & 255,
      200
    ]);
    const maps = Core.generateAll(src, Core.defaultPbrSettings());
    for (const key of ["baseColor", "normal", "height", "roughness", "metallic"]) {
      assert.equal(maps[key].width, w);
      assert.equal(maps[key].height, h);
      assert.equal(maps[key].data.length, w * h * 4);
    }
    // Base color preserves alpha byte
    assert.equal(maps.baseColor.data[3], 200);
  }
});

await test("Zero-valued settings are honored strictly (saturation=0 -> grayscale, metallic=0 -> zero)", () => {
  const src = makePatternBuffer(8, 8, (x, y) => [240, 40, 90, x === 0 ? 0 : 180]);
  const base = Core.makeBaseColor(src, { saturation: 0, lightness: 0, hueShift: 0, inputBlack: 0, inputWhite: 1, gamma: 1, outputBlack: 0, outputWhite: 1 });
  for (let i = 0; i < base.data.length; i += 4) {
    assert.equal(base.data[i], base.data[i + 1]);
    assert.equal(base.data[i + 1], base.data[i + 2]);
  }
  assert.equal(base.data[3], 0);
  assert.equal(base.data[7], 180);

  const metal = Core.makeMetallic(src, { metallicAmount: 0, maskStrength: 0.6, threshold: 0.5, contrast: 1.2, variation: 0.2 }, 42);
  for (let i = 0; i < metal.data.length; i += 4) {
    assert.equal(metal.data[i], 0);
    assert.equal(metal.data[i + 3], 255);
  }
});

await test("Normal map OpenGL (+Y) vs DirectX (-Y), Scharr vs Sobel, and periodic edge equality", () => {
  const src = makePatternBuffer(16, 16, (x, y) => {
    const v = Math.round(127 + 90 * Math.sin((x / 16) * Math.PI * 2) * Math.cos((y / 16) * Math.PI * 2));
    return [v, v, v, 255];
  });
  const ogl = Core.makeNormal(src, { strength: 3, fineDetail: 0, smoothing: 0, contrast: 1, convention: "opengl", operator: "scharr", invertGreen: false });
  const dx = Core.makeNormal(src, { strength: 3, fineDetail: 0, smoothing: 0, contrast: 1, convention: "directx", operator: "scharr", invertGreen: false });
  const sobel = Core.makeNormal(src, { strength: 3, fineDetail: 0, smoothing: 0, contrast: 1, convention: "opengl", operator: "sobel", invertGreen: false });

  // DirectX flips green relative to OpenGL (+Y) around 128
  let diffY = 0;
  for (let i = 0; i < ogl.data.length; i += 4) {
    diffY = Math.max(diffY, Math.abs((ogl.data[i + 1] + dx.data[i + 1]) - 255));
  }
  assert.ok(diffY <= 2, "Expected DirectX G to mirror OpenGL G, got max error " + diffY);

  // Scharr & Sobel must differ on angled gradient but remain close
  let diffOp = 0;
  for (let i = 0; i < ogl.data.length; i += 4) diffOp += Math.abs(ogl.data[i] - sobel.data[i]);
  assert.ok(diffOp > 0);

  // Periodic boundary equality on Normal map
  for (let y = 0; y < 16; y += 1) {
    const l = y * 16 * 4;
    const r = (y * 16 + 15) * 4;
    assert.equal(ogl.data[l], ogl.data[r]);
    assert.equal(ogl.data[l + 1], ogl.data[r + 1]);
  }
  for (let x = 0; x < 16; x += 1) {
    const t = x * 4;
    const b = (15 * 16 + x) * 4;
    assert.equal(ogl.data[t], ogl.data[b]);
    assert.equal(ogl.data[t + 1], ogl.data[b + 1]);
  }
});

await test("Height map inversion and Contrast / Levels behave deterministically", () => {
  const src = makePatternBuffer(8, 8, (x) => {
    const v = Math.round((x / 7) * 255);
    return [v, v, v, 255];
  });
  const norm = Core.makeHeight(src, { smoothing: 0, fineDetail: 0, blackLevel: 0, whiteLevel: 1, midpoint: 0.5, contrast: 1, brightness: 0, heightScale: 0.5, invertHeight: false });
  const inv = Core.makeHeight(src, { smoothing: 0, fineDetail: 0, blackLevel: 0, whiteLevel: 1, midpoint: 0.5, contrast: 1, brightness: 0, heightScale: 0.5, invertHeight: true });
  for (let i = 0; i < norm.data.length; i += 4) {
    assert.ok(Math.abs((norm.data[i] + inv.data[i]) - 255) <= 1);
  }
});

await test("Premultiplied-alpha crop/transform/seamBlend leaves zero dark halo around transparent sprite", () => {
  // Bright yellow opaque badge in center on pure black alpha=0 background
  const src = makePatternBuffer(16, 16, (x, y) => {
    if (x >= 5 && x <= 10 && y >= 5 && y <= 10) return [250, 220, 40, 255];
    return [0, 0, 0, 0];
  });
  const transformed = Core.applyEditTransformAndCrop(src, {
    targetWidth: 16,
    targetHeight: 16,
    rotationDegrees: 22,
    scale: 1,
    fillPolicy: "transparent",
    highQuality: false
  });
  // No partially-transparent edge pixel may darken toward 0,0,0
  for (let i = 0; i < transformed.data.length; i += 4) {
    const a = transformed.data[i + 3];
    if (a > 20) {
      assert.ok(transformed.data[i] >= 200, "Expected premultiplied R >= 200 near yellow edge, got " + transformed.data[i]);
      assert.ok(transformed.data[i + 1] >= 180, "Expected premultiplied G >= 180 near yellow edge, got " + transformed.data[i + 1]);
    }
  }
  const blended = Core.blendSeams(transformed, 5, 0.25, 0.7);
  const qa = Core.evaluateEdgeQa(blended);
  assert.equal(qa.passed, true);
});

await test("Edge QA detects RGBA alpha discontinuity on opposite boundaries", () => {
  const bad = makePatternBuffer(8, 8, (x) => [120, 120, 120, x === 0 ? 0 : 255]);
  const qa = Core.evaluateEdgeQa(bad);
  assert.equal(qa.horizontal.passed, false);
  assert.equal(qa.passed, false);
});

await test("Perspective Pins validates quads strictly and rectifies identity + perspective quads accurately", () => {
  // Valid rectangle
  assert.equal(Core.validateQuad({
    topLeft: { x: 0, y: 0 }, topRight: { x: 1, y: 0 }, bottomRight: { x: 1, y: 1 }, bottomLeft: { x: 0, y: 1 }
  }).isValid, true);

  // Self-crossing bowtie quad must be rejected
  assert.equal(Core.validateQuad({
    topLeft: { x: 0, y: 0 }, topRight: { x: 1, y: 1 }, bottomRight: { x: 1, y: 0 }, bottomLeft: { x: 0, y: 1 }
  }).isValid, false);

  // Collinear 3-corner quad must be rejected
  assert.equal(Core.validateQuad({
    topLeft: { x: 0, y: 0 }, topRight: { x: 0.5, y: 0 }, bottomRight: { x: 1, y: 0 }, bottomLeft: { x: 0, y: 1 }
  }).isValid, false);

  // Concave chevron quad must be rejected
  assert.equal(Core.validateQuad({
    topLeft: { x: 0.1, y: 0.1 }, topRight: { x: 0.9, y: 0.1 }, bottomRight: { x: 0.5, y: 0.35 }, bottomLeft: { x: 0.1, y: 0.9 }
  }).isValid, false);

  // Degenerate tiny quad must be rejected
  assert.equal(Core.validateQuad({
    topLeft: { x: 0.5, y: 0.5 }, topRight: { x: 0.51, y: 0.5 }, bottomRight: { x: 0.51, y: 0.51 }, bottomLeft: { x: 0.5, y: 0.51 }
  }).isValid, false);

  // Identity rectification preserves checkerboard pattern
  const checker = makePatternBuffer(16, 16, (x, y) => ((x + y) & 1) ? [220, 220, 220, 255] : [40, 40, 40, 255]);
  const rectId = Core.rectifyPerspectivePins(checker, {
    topLeft: { x: 0, y: 0 }, topRight: { x: 1, y: 0 }, bottomRight: { x: 1, y: 1 }, bottomLeft: { x: 0, y: 1 }
  }, { outputWidth: 16, outputHeight: 16, highQualityBicubic: false });
  assert.equal(rectId.data[0], checker.data[0]);
  assert.equal(rectId.data[rectId.data.length - 4], checker.data[checker.data.length - 4]);

  // Projective trapezoid rectification fills outside quad transparently when pin extends beyond 0..1
  const solid = makePatternBuffer(16, 16, () => [200, 120, 80, 255]);
  const rectTrap = Core.rectifyPerspectivePins(solid, {
    topLeft: { x: -0.2, y: 0.1 }, topRight: { x: 1.2, y: 0.1 }, bottomRight: { x: 0.9, y: 0.9 }, bottomLeft: { x: 0.1, y: 0.9 }
  }, { outputWidth: 16, outputHeight: 16, fillTransparentOutside: true, highQualityBicubic: false });
  assert.equal(rectTrap.data[3], 0); // top-left corner mapped outside [0,1] -> transparent
  assert.equal(rectTrap.data[(8 * 16 + 8) * 4 + 3], 255); // center -> opaque
});

await test(".ssmat stored ZIP round-trip + traversal/duplicate/symlink/corrupt-CRC rejection", async () => {
  const manifest = new TextEncoder().encode(JSON.stringify({ format: "seamless-studio-material", formatVersion: { major: 1, minor: 0 } }));
  const tex = new Uint8Array([137, 80, 78, 71, 1, 2, 3, 4]);
  const zip = Core.buildStoredZip([
    { name: "manifest.json", data: manifest },
    { name: "textures/basecolor.png", data: tex }
  ]);
  const entries = await Core.readZipEntries(zip);
  assert.deepEqual(entries["manifest.json"], manifest);
  assert.deepEqual(entries["textures/basecolor.png"], tex);

  // Reject path traversal on build
  assert.throws(() => Core.buildStoredZip([{ name: "../evil.txt", data: tex }]));
  assert.throws(() => Core.buildStoredZip([{ name: "/abs/evil.txt", data: tex }]));
  assert.throws(() => Core.buildStoredZip([{ name: "C:/evil.txt", data: tex }]));

  // Reject CRC corruption
  const badCrcZip = new Uint8Array(zip);
  badCrcZip[badCrcZip.length - 1] ^= 0; // flip byte in texture payload
  const texByteIdx = badCrcZip.indexOf(137);
  badCrcZip[texByteIdx] ^= 0xff;
  await assert.rejects(() => Core.readZipEntries(badCrcZip));

  // Reject duplicate entries
  const dupZip = Core.buildStoredZip([
    { name: "a.txt", data: tex },
    { name: "a.txt", data: tex }
  ]);
  await assert.rejects(() => Core.readZipEntries(dupZip), /Duplicate/);

  // Reject symlink external attributes in central directory
  const symZip = Core.buildStoredZip([{ name: "sym.txt", data: tex }]);
  const view = new DataView(symZip.buffer, symZip.byteOffset, symZip.byteLength);
  for (let i = 0; i < symZip.length - 46; i += 1) {
    if (view.getUint32(i, true) === 0x02014b50) {
      view.setUint32(i + 38, (0xa000 << 16) >>> 0, true);
      break;
    }
  }
  await assert.rejects(() => Core.readZipEntries(symZip), /symlink/);
});

await test("Cooperative chunked map scheduler completes and supports cancellation", async () => {
  const src = makePatternBuffer(12, 12, (x, y) => [x * 20, y * 20, 128, 255]);
  const completed = await new Promise((resolve, reject) => {
    Core.scheduleChunkedMaps(src, Core.defaultPbrSettings(), ["baseColor", "height"], {
      onComplete: resolve,
      onError: reject
    });
  });
  assert.ok(completed.baseColor && completed.height);
  assert.equal(completed.normal, undefined);

  let cancelCompleted = false;
  const task = Core.scheduleChunkedMaps(src, Core.defaultPbrSettings(), ["baseColor", "normal", "height"], {
    onComplete: () => { cancelCompleted = true; }
  });
  task.cancel();
  await new Promise(r => setTimeout(r, 40));
  assert.equal(cancelCompleted, false);
});

await test("Edit layer stack CRUD, lock guards, and premultiplied visible composite flattening", () => {
  const base = makePatternBuffer(8, 8, () => [200, 100, 50, 255]);
  const stack = Core.createLayerStack(base, "Base");
  assert.equal(stack.layers.length, 1);

  const added = Core.addEmptyLayer(stack, "Detail");
  assert.equal(added.ok, true);
  assert.equal(stack.layers.length, 2);

  // Paint solid semi-transparent green pixel on Detail layer
  const detail = stack.layers[1];
  const p = (2 * 8 + 3) * 4;
  detail.data[p] = 0; detail.data[p + 1] = 220; detail.data[p + 2] = 0; detail.data[p + 3] = 255;

  // Visible composite includes both Base and Detail
  const flatBoth = Core.flattenVisibleLayers(stack);
  assert.equal(flatBoth.data[p], 0);
  assert.equal(flatBoth.data[p + 1], 220);

  // Hiding Detail layer excludes it from visible composite while preserving its pixel bytes
  Core.toggleLayerVisibility(stack, detail.id);
  const flatHidden = Core.flattenVisibleLayers(stack);
  assert.equal(flatHidden.data[p], 200);
  assert.equal(flatHidden.data[p + 1], 100);
  Core.toggleLayerVisibility(stack, detail.id);

  // Lock Detail layer -> block rename, delete, move, erase, clone; visibility toggle remains allowed
  Core.toggleLayerLock(stack, detail.id);
  assert.equal(Core.renameLayer(stack, detail.id, "Blocked").ok, false);
  assert.equal(Core.deleteLayer(stack, detail.id).ok, false);
  assert.equal(Core.moveLayer(stack, detail.id, -1).ok, false);
  assert.equal(Core.applyEraserStroke(stack, detail.id, [{ x: 3, y: 2 }], { size: 4, hardness: 1, opacity: 1 }).ok, false);
  assert.equal(Core.applyCloneStampStroke(stack, detail.id, [{ x: 3, y: 2 }], { x: 1, y: 1 }, { size: 4, hardness: 1, opacity: 1 }).ok, false);

  // Locked layer remains visible when visibility is enabled
  const flatLockedVisible = Core.flattenVisibleLayers(stack);
  assert.equal(flatLockedVisible.data[p + 1], 220);

  // Unlock -> duplicate, move, rename, delete work cleanly
  Core.toggleLayerLock(stack, detail.id);
  assert.equal(Core.renameLayer(stack, detail.id, "Paint").ok, true);
  const dup = Core.duplicateLayer(stack, detail.id);
  assert.equal(dup.ok, true);
  assert.equal(stack.layers.length, 3);
  assert.equal(Core.moveLayer(stack, dup.layer.id, -1).ok, true);
  assert.equal(Core.deleteLayer(stack, dup.layer.id).ok, true);
  assert.equal(stack.layers.length, 2);
});

await test("Eraser creates real transparency and wraps across borders when wrapEdges is true", () => {
  const base = makePatternBuffer(16, 16, () => [180, 90, 40, 255]);
  const baseCopyBefore = new Uint8ClampedArray(base.data);
  const stack = Core.createLayerStack(base, "Base");
  const top = Core.addEmptyLayer(stack, "Paint").layer;
  for (let i = 0; i < top.data.length; i += 4) {
    top.data[i] = 240; top.data[i + 1] = 240; top.data[i + 2] = 60; top.data[i + 3] = 255;
  }

  // Erase near x=0, y=0 with wrapEdges=true -> should clear alpha at both (0,0) and wrapped (15,15)
  const res = Core.applyEraserStroke(stack, top.id, [{ x: 0.5, y: 0.5 }], {
    size: 6, hardness: 1, opacity: 1, wrapEdges: true
  });
  assert.equal(res.ok, true);
  assert.equal(top.data[3], 0);
  assert.equal(top.data[(15 * 16 + 15) * 4 + 3], 0);
  // Untouched original source buffer and Base layer remain completely immutable
  assert.deepEqual(base.data, baseCopyBefore);
  assert.equal(stack.layers[0].data[3], 255);
});

await test("Clone Stamp keeps stable stroke offset, supports Active vs Composite modes, and wraps seamlessly", () => {
  const base = makePatternBuffer(16, 16, (x, y) => (x < 6 ? [220, 40, 40, 255] : [40, 40, 220, 255]));
  const stack = Core.createLayerStack(base, "Base");
  const overlay = Core.addEmptyLayer(stack, "Overlay").layer;

  // Overlay initially empty (alpha=0); cloning in active mode leaves alpha=0, while composite mode clones Base red pixel!
  Core.applyCloneStampStroke(stack, overlay.id, [{ x: 10.5, y: 8.5 }], { x: 2.5, y: 8.5 }, {
    size: 3, hardness: 1, opacity: 1, wrapEdges: true, sampleMode: "active"
  });
  assert.equal(overlay.data[(8 * 16 + 10) * 4 + 3], 0);

  // Composite mode samples red from Base layer and stamps cleanly onto Overlay without dark fringe
  Core.applyCloneStampStroke(stack, overlay.id, [{ x: 10.5, y: 8.5 }, { x: 12.5, y: 8.5 }], { x: 2.5, y: 8.5 }, {
    size: 3, hardness: 1, opacity: 1, wrapEdges: true, sampleMode: "composite"
  });
  const p1 = (8 * 16 + 10) * 4;
  const p2 = (8 * 16 + 12) * 4;
  assert.equal(overlay.data[p1], 220);
  assert.equal(overlay.data[p1 + 3], 255);
  // Constant offset (-8, 0): destination (12.5, 8.5) samples source (4.5, 8.5) -> red (x=4 < 6)
  assert.equal(overlay.data[p2], 220);

  // Seamless wrap clone across x=15 -> x=0
  Core.applyCloneStampStroke(stack, overlay.id, [{ x: 15.5, y: 2.5 }], { x: 1.5, y: 2.5 }, {
    size: 5, hardness: 1, opacity: 1, wrapEdges: true, sampleMode: "composite"
  });
  assert.equal(overlay.data[(2 * 16 + 0) * 4], 220);
});

await test("Mirrored opposite-edge bleed matches all periodic RGBA borders and preserves the centre", () => {
  const src = makePatternBuffer(32, 24, (x, y) => [
    (x * 19 + y * 3) & 255,
    (y * 23 + x * 5) & 255,
    (x * 7 + y * 11) & 255,
    (x + y) % 4 === 0 ? 128 : 255
  ]);
  const before = new Uint8ClampedArray(src.data);
  const out = Core.blendMirroredEdges(src, 2, 5, 1, 0.65);
  assert.deepEqual(src.data, before, "Mirrored blending must not mutate the source buffer");
  assert.notDeepEqual(out.data, before, "Mirrored blending should alter the selected edge bands");
  for (let y = 0; y < out.height; y += 1) {
    const left = y * out.width * 4;
    const right = (y * out.width + out.width - 1) * 4;
    for (let c = 0; c < 4; c += 1) assert.equal(out.data[left + c], out.data[right + c]);
  }
  for (let x = 0; x < out.width; x += 1) {
    const top = x * 4;
    const bottom = ((out.height - 1) * out.width + x) * 4;
    for (let c = 0; c < 4; c += 1) assert.equal(out.data[top + c], out.data[bottom + c]);
  }
  const centre = (12 * out.width + 16) * 4;
  assert.deepEqual(Array.from(out.data.slice(centre, centre + 4)), Array.from(src.data.slice(centre, centre + 4)),
    "Pixels outside both bleed bands remain unchanged");
});

await test("Mirrored edge opacity zero is a true no-op and transparent alpha remains bounded", () => {
  const src = makePatternBuffer(16, 16, (x, y) => [245, 180, 90, (x + y) % 2 ? 80 : 210]);
  const noOp = Core.blendMirroredEdges(src, 1, 6, 0, 0.7);
  assert.deepEqual(noOp.data, src.data);
  const out = Core.blendMirroredEdges(src, 1, 6, 0.75, 0.5);
  for (let i = 3; i < out.data.length; i += 4) {
    assert.ok(out.data[i] >= 80 && out.data[i] <= 210, "Alpha should stay within source alpha range");
  }
});

console.log(`\nAll ${passed} PBR-WEB core tests passed.`);
