(function (root) {
  "use strict";

  const ALGORITHM_VERSION = "2.0.0-android-parity";

  function clamp(value, min, max) {
    if (!Number.isFinite(value)) return min;
    return Math.min(max, Math.max(min, value));
  }

  function finiteNumber(value, fallback) {
    const n = Number(value);
    return Number.isFinite(n) ? n : fallback;
  }

  function wrapIndex(idx, size) {
    const m = idx % size;
    return m < 0 ? m + size : m;
  }

  function reflectUnit(value) {
    let v = value - Math.floor(value / 2) * 2;
    if (v < 0) v += 2;
    return v > 1 ? 2 - v : v;
  }

  function luminance01(rByte, gByte, bByte) {
    return (0.2126 * rByte + 0.7152 * gByte + 0.0722 * bByte) / 255;
  }

  function createBuffer(width, height, data) {
    const w = Math.max(1, width | 0);
    const h = Math.max(1, height | 0);
    const pixels = data instanceof Uint8ClampedArray
      ? data
      : new Uint8ClampedArray(w * h * 4);
    if (typeof ImageData !== "undefined" && !data) {
      return new ImageData(pixels, w, h);
    }
    if (typeof ImageData !== "undefined" && pixels.length === w * h * 4) {
      try {
        return new ImageData(pixels, w, h);
      } catch (_) {
        return { width: w, height: h, data: pixels };
      }
    }
    return { width: w, height: h, data: pixels };
  }

  function hasTransparency(buffer) {
    const d = buffer.data;
    for (let i = 3; i < d.length; i += 4) {
      if (d[i] < 255) return true;
    }
    return false;
  }

  // Deterministic 2D value + FBM periodic noise matching Android TileableNoise
  function hash2D(ix, iy, periodX, periodY, seed) {
    const x = wrapIndex(ix, periodX);
    const y = wrapIndex(iy, periodY);
    let h = Math.imul(x ^ Math.imul(y, 0x9e3779b1), 0x85ebca6b) ^ (seed | 0);
    h = Math.imul(h ^ (h >>> 13), 0xc2b2ae35);
    h = (h ^ (h >>> 16)) >>> 0;
    return h / 4294967295;
  }

  function samplePeriodicValue(u, v, period, seed) {
    const px = Math.max(1, Math.round(period));
    const fx = wrapIndex(Math.floor(u * px), px);
    const tx = u * px - Math.floor(u * px);
    const sx = tx * tx * (3 - 2 * tx);
    const fy = wrapIndex(Math.floor(v * px), px);
    const ty = v * px - Math.floor(v * px);
    const sy = ty * ty * (3 - 2 * ty);
    const n00 = hash2D(fx, fy, px, px, seed);
    const n10 = hash2D(fx + 1, fy, px, px, seed);
    const n01 = hash2D(fx, fy + 1, px, px, seed);
    const n11 = hash2D(fx + 1, fy + 1, px, px, seed);
    const a = n00 + (n10 - n00) * sx;
    const b = n01 + (n11 - n01) * sx;
    return a + (b - a) * sy;
  }

  function samplePeriodicFbm(u, v, baseScale, seed, octaves) {
    const count = Math.max(1, octaves | 0);
    let total = 0;
    let norm = 0;
    let amp = 1;
    let freq = Math.max(1, Math.round(baseScale));
    for (let o = 0; o < count; o += 1) {
      total += samplePeriodicValue(u, v, freq, (seed + o * 1013) | 0) * amp;
      norm += amp;
      amp *= 0.5;
      freq *= 2;
    }
    return norm > 0 ? total / norm : 0.5;
  }

  // Periodic separable box blur matching Android PbrScalarFilters.periodicBoxBlur
  function periodicBoxBlur(src, w, h, radius) {
    if (radius <= 0) return new Float32Array(src);
    const temp = new Float32Array(w * h);
    const out = new Float32Array(w * h);
    const inv = 1 / (radius * 2 + 1);

    for (let y = 0; y < h; y += 1) {
      const row = y * w;
      let sum = 0;
      for (let k = -radius; k <= radius; k += 1) {
        sum += src[row + wrapIndex(k, w)];
      }
      for (let x = 0; x < w; x += 1) {
        temp[row + x] = sum * inv;
        sum += src[row + wrapIndex(x + radius + 1, w)] - src[row + wrapIndex(x - radius, w)];
      }
    }

    for (let x = 0; x < w; x += 1) {
      let sum = 0;
      for (let k = -radius; k <= radius; k += 1) {
        sum += temp[wrapIndex(k, h) * w + x];
      }
      for (let y = 0; y < h; y += 1) {
        out[y * w + x] = sum * inv;
        sum += temp[wrapIndex(y + radius + 1, h) * w + x] - temp[wrapIndex(y - radius, h) * w + x];
      }
    }
    return out;
  }

  // Premultiplied-alpha bilinear and bicubic RGBA sampling (zero dark/bright fringes on transparent PNGs)
  function sampleRgbaPremulBilinear(buf, fx, fy, wrapMode) {
    const w = buf.width;
    const h = buf.height;
    const d = buf.data;
    const x0 = Math.floor(fx);
    const y0 = Math.floor(fy);
    const tx = fx - x0;
    const ty = fy - y0;

    function idx(ix, iy) {
      let x = ix;
      let y = iy;
      if (wrapMode === "transparent" && (x < 0 || x >= w || y < 0 || y >= h)) return -1;
      if (wrapMode === "wrap") {
        x = wrapIndex(x, w);
        y = wrapIndex(y, h);
      } else {
        x = clamp(x, 0, w - 1);
        y = clamp(y, 0, h - 1);
      }
      return (y * w + x) * 4;
    }

    const i00 = idx(x0, y0);
    const i10 = idx(x0 + 1, y0);
    const i01 = idx(x0, y0 + 1);
    const i11 = idx(x0 + 1, y0 + 1);

    const w00 = (1 - tx) * (1 - ty);
    const w10 = tx * (1 - ty);
    const w01 = (1 - tx) * ty;
    const w11 = tx * ty;

    const samples = [
      [i00, w00],
      [i10, w10],
      [i01, w01],
      [i11, w11]
    ];

    let pr = 0, pg = 0, pb = 0, pa = 0;
    for (let k = 0; k < 4; k += 1) {
      const i = samples[k][0];
      const wt = samples[k][1];
      if (i < 0) continue;
      const a = d[i + 3] / 255;
      pr += (d[i] / 255) * a * wt;
      pg += (d[i + 1] / 255) * a * wt;
      pb += (d[i + 2] / 255) * a * wt;
      pa += a * wt;
    }

    if (pa <= 1e-5) return [0, 0, 0, 0];
    return [
      clamp(Math.round((pr / pa) * 255), 0, 255),
      clamp(Math.round((pg / pa) * 255), 0, 255),
      clamp(Math.round((pb / pa) * 255), 0, 255),
      clamp(Math.round(pa * 255), 0, 255)
    ];
  }

  function cubicWeight(t) {
    const a = -0.5; // Catmull-Rom spline with controlled overshoot
    const at = Math.abs(t);
    if (at <= 1) return (a + 2) * at * at * at - (a + 3) * at * at + 1;
    if (at < 2) return a * at * at * at - 5 * a * at * at + 8 * a * at - 4 * a;
    return 0;
  }

  function sampleRgbaPremulBicubic(buf, fx, fy, wrapMode) {
    const w = buf.width;
    const h = buf.height;
    const d = buf.data;
    const xBase = Math.floor(fx);
    const yBase = Math.floor(fy);
    const dx = fx - xBase;
    const dy = fy - yBase;
    const wx = [cubicWeight(dx + 1), cubicWeight(dx), cubicWeight(dx - 1), cubicWeight(dx - 2)];
    const wy = [cubicWeight(dy + 1), cubicWeight(dy), cubicWeight(dy - 1), cubicWeight(dy - 2)];

    let pr = 0, pg = 0, pb = 0, pa = 0;
    for (let j = -1; j <= 2; j += 1) {
      const yWeight = wy[j + 1];
      let sy = yBase + j;
      let rowOutOfBounds = false;
      if (wrapMode === "transparent" && (sy < 0 || sy >= h)) {
        rowOutOfBounds = true;
      } else if (wrapMode === "wrap") {
        sy = wrapIndex(sy, h);
      } else {
        sy = clamp(sy, 0, h - 1);
      }
      for (let i = -1; i <= 2; i += 1) {
        const wt = wx[i + 1] * yWeight;
        if (rowOutOfBounds) continue;
        let sx = xBase + i;
        if (wrapMode === "transparent" && (sx < 0 || sx >= w)) continue;
        if (wrapMode === "wrap") sx = wrapIndex(sx, w);
        else sx = clamp(sx, 0, w - 1);
        const idx = (sy * w + sx) * 4;
        const a = d[idx + 3] / 255;
        pr += (d[idx] / 255) * a * wt;
        pg += (d[idx + 1] / 255) * a * wt;
        pb += (d[idx + 2] / 255) * a * wt;
        pa += a * wt;
      }
    }
    const alpha = clamp(pa, 0, 1);
    if (alpha <= 1e-5) return [0, 0, 0, 0];
    return [
      clamp(Math.round((clamp(pr, 0, 1) / alpha) * 255), 0, 255),
      clamp(Math.round((clamp(pg, 0, 1) / alpha) * 255), 0, 255),
      clamp(Math.round((clamp(pb, 0, 1) / alpha) * 255), 0, 255),
      clamp(Math.round(alpha * 255), 0, 255)
    ];
  }

  // Color conversions (Android AlbedoProcessor exact equivalence)
  function applyLinearLevels(srgbValue, inBlack, invInRange, invGamma, outBlack, outRange) {
    const normSrgb = clamp((srgbValue - inBlack) * invInRange, 0, 1);
    const linear = Math.pow(normSrgb, 2.2);
    const gammaLinear = Math.pow(linear, invGamma);
    const encoded = Math.pow(clamp(gammaLinear, 0, 1), 1 / 2.2);
    return clamp(outBlack + encoded * outRange, 0, 1);
  }

  function rgbToHsl(r, g, b) {
    const maxC = Math.max(r, g, b);
    const minC = Math.min(r, g, b);
    const l = (maxC + minC) * 0.5;
    const d = maxC - minC;
    if (d < 1e-6) return [0, 0, l];
    const s = l > 0.5 ? d / (2 - maxC - minC) : d / (maxC + minC);
    let h = 0;
    if (maxC === r) h = (g - b) / d + (g < b ? 6 : 0);
    else if (maxC === g) h = (b - r) / d + 2;
    else h = (r - g) / d + 4;
    return [h / 6, clamp(s, 0, 1), clamp(l, 0, 1)];
  }

  function hue2rgb(p, q, tIn) {
    let t = tIn;
    if (t < 0) t += 1;
    if (t > 1) t -= 1;
    if (t < 1 / 6) return p + (q - p) * 6 * t;
    if (t < 1 / 2) return q;
    if (t < 2 / 3) return p + (q - p) * (2 / 3 - t) * 6;
    return p;
  }

  function hslToRgb(h, s, l) {
    if (s < 1e-6) return [l, l, l];
    const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
    const p = 2 * l - q;
    return [
      hue2rgb(p, q, h + 1 / 3),
      hue2rgb(p, q, h),
      hue2rgb(p, q, h - 1 / 3)
    ];
  }

  function defaultPbrSettings() {
    return {
      baseColor: {
        hueShift: 0,
        saturation: 1,
        lightness: 0,
        inputBlack: 0,
        inputWhite: 1,
        gamma: 1,
        outputBlack: 0,
        outputWhite: 1
      },
      normal: {
        strength: 2.5,
        fineDetail: 0.35,
        smoothing: 0.15,
        contrast: 1,
        invertGreen: false,
        convention: "opengl",
        operator: "scharr"
      },
      height: {
        heightScale: 0.5,
        midpoint: 0.5,
        contrast: 1,
        brightness: 0,
        blackLevel: 0,
        whiteLevel: 1,
        fineDetail: 0.3,
        smoothing: 0.1,
        invertHeight: false
      },
      roughness: {
        baseRoughness: 0.55,
        contrast: 1.1,
        fineVariation: 0.25,
        largeVariation: 0.2,
        highlightBehavior: 0.5,
        smoothing: 0.1,
        invert: false
      },
      metallic: {
        metallicAmount: 0,
        maskStrength: 0.6,
        threshold: 0.62,
        contrast: 1.2,
        variation: 0.15
      },
      seed: 1337
    };
  }

  function makeBaseColor(source, rawSettings) {
    const params = Object.assign({}, defaultPbrSettings().baseColor, rawSettings || {});
    const w = source.width;
    const h = source.height;
    const input = source.data;
    const out = new Uint8ClampedArray(input.length);

    const inBlack = clamp(finiteNumber(params.inputBlack, 0), 0, 0.98);
    const inWhite = clamp(finiteNumber(params.inputWhite, 1), inBlack + 0.02, 1);
    const invInRange = 1 / (inWhite - inBlack);
    const invGamma = 1 / clamp(finiteNumber(params.gamma, 1), 0.1, 5);
    const outBlack = clamp(finiteNumber(params.outputBlack, 0), 0, 0.98);
    const outWhite = clamp(finiteNumber(params.outputWhite, 1), outBlack + 0.02, 1);
    const outRange = outWhite - outBlack;
    const hueShift = finiteNumber(params.hueShift, 0) / 360;
    const saturation = clamp(finiteNumber(params.saturation, 1), 0, 2.5);
    const lightness = clamp(finiteNumber(params.lightness, 0), -0.6, 0.6);

    for (let i = 0; i < input.length; i += 4) {
      const a = input[i + 3];
      const r = applyLinearLevels(input[i] / 255, inBlack, invInRange, invGamma, outBlack, outRange);
      const g = applyLinearLevels(input[i + 1] / 255, inBlack, invInRange, invGamma, outBlack, outRange);
      const b = applyLinearLevels(input[i + 2] / 255, inBlack, invInRange, invGamma, outBlack, outRange);
      const hsl = rgbToHsl(r, g, b);
      hsl[0] = (((hsl[0] + hueShift) % 1) + 1) % 1;
      hsl[1] = clamp(hsl[1] * saturation, 0, 1);
      hsl[2] = clamp(hsl[2] + lightness, 0, 1);
      const rgb = hslToRgb(hsl[0], hsl[1], hsl[2]);
      out[i] = clamp(Math.round(rgb[0] * 255), 0, 255);
      out[i + 1] = clamp(Math.round(rgb[1] * 255), 0, 255);
      out[i + 2] = clamp(Math.round(rgb[2] * 255), 0, 255);
      out[i + 3] = a;
    }
    return createBuffer(w, h, out);
  }

  function makeHeight(source, rawSettings) {
    const params = Object.assign({}, defaultPbrSettings().height, rawSettings || {});
    const w = source.width;
    const h = source.height;
    const src = source.data;
    const total = w * h;
    const lum = new Float32Array(total);
    for (let i = 0; i < total; i += 1) {
      const p = i * 4;
      lum[i] = luminance01(src[p], src[p + 1], src[p + 2]);
    }
    const smoothRadius = clamp(Math.round(finiteNumber(params.smoothing, 0.1) * 3), 0, 4);
    const smoothed = smoothRadius > 0 ? periodicBoxBlur(lum, w, h, smoothRadius) : lum;
    const fineDetail = clamp(finiteNumber(params.fineDetail, 0.3), 0, 1.5);
    const coarse = fineDetail > 0.001 ? periodicBoxBlur(smoothed, w, h, 3) : smoothed;

    const black = clamp(finiteNumber(params.blackLevel, 0), 0, 0.98);
    const white = clamp(finiteNumber(params.whiteLevel, 1), black + 0.02, 1);
    const invRange = 1 / (white - black);
    const midpoint = clamp(finiteNumber(params.midpoint, 0.5), 0.1, 0.9);
    const contrast = clamp(finiteNumber(params.contrast, 1), 0.1, 3);
    const brightness = clamp(finiteNumber(params.brightness, 0), -0.5, 0.5);
    const heightScale = clamp(finiteNumber(params.heightScale, 0.5), 0, 1.5);
    const invertHeight = Boolean(params.invertHeight);

    const out = new Uint8ClampedArray(total * 4);
    for (let i = 0; i < total; i += 1) {
      let v = smoothed[i];
      if (fineDetail > 0.001) {
        v += (smoothed[i] - coarse[i]) * fineDetail * 2;
      }
      v = clamp((v - black) * invRange, 0, 1);
      v = clamp((v - midpoint) * contrast + midpoint + brightness, 0, 1);
      v = clamp(midpoint + (v - midpoint) * (0.3 + heightScale * 1.4), 0, 1);
      if (invertHeight) v = 1 - v;
      const byteVal = clamp(Math.round(v * 255), 0, 255);
      const p = i * 4;
      out[p] = out[p + 1] = out[p + 2] = byteVal;
      out[p + 3] = 255;
    }
    return createBuffer(w, h, out);
  }

  function makeNormal(source, rawSettings) {
    const params = Object.assign({}, defaultPbrSettings().normal, rawSettings || {});
    const w = source.width;
    const h = source.height;
    const src = source.data;
    const total = w * h;
    const lum = new Float32Array(total);
    for (let i = 0; i < total; i += 1) {
      const p = i * 4;
      lum[i] = luminance01(src[p], src[p + 1], src[p + 2]);
    }
    const smoothRadius = clamp(Math.round(finiteNumber(params.smoothing, 0.15) * 3), 0, 4);
    const smoothed = smoothRadius > 0 ? periodicBoxBlur(lum, w, h, smoothRadius) : lum;
    const fineDetail = clamp(finiteNumber(params.fineDetail, 0.35), 0, 1.5);
    const contrast = clamp(finiteNumber(params.contrast, 1), 0.2, 3);
    const fineBase = new Float32Array(total);

    if (fineDetail > 0.001) {
      const coarse = periodicBoxBlur(smoothed, w, h, 2);
      for (let i = 0; i < total; i += 1) {
        const detail = smoothed[i] - coarse[i];
        const contrasted = (smoothed[i] - 0.5) * contrast + 0.5;
        fineBase[i] = clamp(contrasted + detail * fineDetail * 2.2, 0, 1);
      }
    } else {
      for (let i = 0; i < total; i += 1) {
        fineBase[i] = clamp((smoothed[i] - 0.5) * contrast + 0.5, 0, 1);
      }
    }

    const strength = clamp(finiteNumber(params.strength, 2.5), 0.05, 10);
    const flipY = (params.convention === "directx") !== Boolean(params.invertGreen);
    const ySign = flipY ? -1 : 1;
    const minDim = Math.max(1, Math.min(w, h));
    const scaleX = w / minDim;
    const scaleY = h / minDim;
    const useScharr = params.operator !== "sobel";
    const out = new Uint8ClampedArray(total * 4);

    for (let y = 0; y < h; y += 1) {
      const ym1 = wrapIndex(y - 1, h);
      const yp1 = wrapIndex(y + 1, h);
      for (let x = 0; x < w; x += 1) {
        const xm1 = wrapIndex(x - 1, w);
        const xp1 = wrapIndex(x + 1, w);

        const tl = fineBase[ym1 * w + xm1];
        const tc = fineBase[ym1 * w + x];
        const tr = fineBase[ym1 * w + xp1];
        const ml = fineBase[y * w + xm1];
        const mr = fineBase[y * w + xp1];
        const bl = fineBase[yp1 * w + xm1];
        const bc = fineBase[yp1 * w + x];
        const br = fineBase[yp1 * w + xp1];

        let dx, dy;
        if (useScharr) {
          dx = ((3 * tr + 10 * mr + 3 * br - 3 * tl - 10 * ml - 3 * bl) / 16) * scaleX;
          dy = ((3 * bl + 10 * bc + 3 * br - 3 * tl - 10 * tc - 3 * tr) / 16) * scaleY;
        } else {
          dx = ((tr + 2 * mr + br - tl - 2 * ml - bl) / 4) * scaleX;
          dy = ((bl + 2 * bc + br - tl - 2 * tc - tr) / 4) * scaleY;
        }

        let nx = -dx * strength;
        let ny = -dy * strength * ySign;
        let nz = 1;
        const invLen = 1 / Math.max(1e-5, Math.sqrt(nx * nx + ny * ny + nz * nz));
        nx *= invLen;
        ny *= invLen;
        nz *= invLen;

        const p = (y * w + x) * 4;
        out[p] = clamp(Math.round((nx * 0.5 + 0.5) * 255), 0, 255);
        out[p + 1] = clamp(Math.round((ny * 0.5 + 0.5) * 255), 0, 255);
        out[p + 2] = clamp(Math.round((nz * 0.5 + 0.5) * 255), 0, 255);
        out[p + 3] = 255;
      }
    }

    // Periodic edge equality matching Android NormalMapGenerator.enforcePeriodicBoundaryEquality
    for (let y = 0; y < h; y += 1) {
      const left = y * w * 4;
      const right = (y * w + (w - 1)) * 4;
      for (let c = 0; c < 3; c += 1) {
        const avg = (out[left + c] + out[right + c]) >> 1;
        out[left + c] = avg;
        out[right + c] = avg;
      }
    }
    for (let x = 0; x < w; x += 1) {
      const top = x * 4;
      const bottom = ((h - 1) * w + x) * 4;
      for (let c = 0; c < 3; c += 1) {
        const avg = (out[top + c] + out[bottom + c]) >> 1;
        out[top + c] = avg;
        out[bottom + c] = avg;
      }
    }

    return createBuffer(w, h, out);
  }

  function makeRoughness(source, rawSettings, seed) {
    const params = Object.assign({}, defaultPbrSettings().roughness, rawSettings || {});
    const w = source.width;
    const h = source.height;
    const src = source.data;
    const total = w * h;
    const lum = new Float32Array(total);
    for (let i = 0; i < total; i += 1) {
      const p = i * 4;
      lum[i] = luminance01(src[p], src[p + 1], src[p + 2]);
    }
    const smoothRadius = clamp(Math.round(finiteNumber(params.smoothing, 0.1) * 3), 0, 4);
    const baseField = smoothRadius > 0 ? periodicBoxBlur(lum, w, h, smoothRadius) : lum;

    const baseRoughness = clamp(finiteNumber(params.baseRoughness, 0.55), 0, 1);
    const contrast = clamp(finiteNumber(params.contrast, 1.1), 0.1, 3);
    const fineVar = clamp(finiteNumber(params.fineVariation, 0.25), 0, 1);
    const largeVar = clamp(finiteNumber(params.largeVariation, 0.2), 0, 1);
    const highlightBehavior = clamp(finiteNumber(params.highlightBehavior, 0.5), 0, 1);
    const highlightExp = 0.45 + (1 - highlightBehavior) * 1.15;
    const invert = Boolean(params.invert);
    const activeSeed = finiteNumber(seed, 1337) | 0;

    const out = new Uint8ClampedArray(total * 4);
    for (let y = 0; y < h; y += 1) {
      const vCoord = (y + 0.5) / h;
      for (let x = 0; x < w; x += 1) {
        const uCoord = (x + 0.5) / w;
        const idx = y * w + x;
        const surfaceMicro = 1 - baseField[idx];
        const fineNoise = fineVar > 0.001
          ? (samplePeriodicFbm(uCoord, vCoord, 16, activeSeed + 503, 2) - 0.5) * fineVar
          : 0;
        const largeNoise = largeVar > 0.001
          ? (samplePeriodicFbm(uCoord, vCoord, 3, activeSeed + 907, 2) - 0.5) * largeVar
          : 0;
        let rough = baseRoughness + (surfaceMicro - 0.5) * 0.45 + fineNoise + largeNoise;
        rough = clamp((rough - 0.5) * contrast + 0.5, 0.02, 1);
        rough = clamp(Math.pow(rough, highlightExp), 0.02, 1);
        if (invert) rough = 1 - rough;
        const byteVal = clamp(Math.round(rough * 255), 0, 255);
        const p = idx * 4;
        out[p] = out[p + 1] = out[p + 2] = byteVal;
        out[p + 3] = 255;
      }
    }
    return createBuffer(w, h, out);
  }

  function makeMetallic(source, rawSettings, seed) {
    const params = Object.assign({}, defaultPbrSettings().metallic, rawSettings || {});
    const w = source.width;
    const h = source.height;
    const src = source.data;
    const amount = clamp(finiteNumber(params.metallicAmount, 0), 0, 1);
    const maskStrength = clamp(finiteNumber(params.maskStrength, 0.6), 0, 1);
    const threshold = clamp(finiteNumber(params.threshold, 0.62), 0.02, 0.98);
    const contrast = clamp(finiteNumber(params.contrast, 1.2), 0.2, 4);
    const variation = clamp(finiteNumber(params.variation, 0.15), 0, 1);
    const activeSeed = finiteNumber(seed, 1337) | 0;

    const out = new Uint8ClampedArray(w * h * 4);
    for (let y = 0; y < h; y += 1) {
      const vCoord = (y + 0.5) / h;
      for (let x = 0; x < w; x += 1) {
        const uCoord = (x + 0.5) / w;
        const idx = y * w + x;
        const p = idx * 4;
        const r = src[p] / 255;
        const g = src[p + 1] / 255;
        const b = src[p + 2] / 255;
        const lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        const sat = Math.max(r, g, b) - Math.min(r, g, b);
        const descriptor = clamp(lum * 0.7 + (1 - sat) * 0.3, 0, 1);
        const noiseVar = variation > 0.001
          ? (samplePeriodicFbm(uCoord, vCoord, 6, activeSeed + 1201, 2) - 0.5) * variation
          : 0;
        const shifted = clamp((descriptor + noiseVar - threshold) * (contrast * 4) + 0.5, 0, 1);
        const blendedMask = clamp(amount * (1 - maskStrength) + (amount * shifted) * maskStrength, 0, 1);
        const byteVal = clamp(Math.round(blendedMask * 255), 0, 255);
        out[p] = out[p + 1] = out[p + 2] = byteVal;
        out[p + 3] = 255;
      }
    }
    return createBuffer(w, h, out);
  }

  function generateAll(source, settings) {
    const s = settings || defaultPbrSettings();
    const seed = finiteNumber(s.seed, 1337);
    return {
      baseColor: makeBaseColor(source, s.baseColor),
      normal: makeNormal(source, s.normal),
      height: makeHeight(source, s.height),
      roughness: makeRoughness(source, s.roughness, seed),
      metallic: makeMetallic(source, s.metallic, seed)
    };
  }

  // Alpha-aware crop + affine scale/rotation/offset transform (mirrors ImageTransformEngine + CropEngine)
  function applyEditTransformAndCrop(source, options) {
    const opt = options || {};
    const targetW = clamp(Math.round(finiteNumber(opt.targetWidth, source.width)), 1, 4096);
    const targetH = clamp(Math.round(finiteNumber(opt.targetHeight, source.height)), 1, 4096);
    const zoom = clamp(finiteNumber(opt.cropZoom, 1), 0.25, 6);
    const panX = clamp(finiteNumber(opt.cropPanX, 0), -1, 1);
    const panY = clamp(finiteNumber(opt.cropPanY, 0), -1, 1);
    const scale = clamp(finiteNumber(opt.scale, 1), 0.25, 4);
    const rotationRad = finiteNumber(opt.rotationDegrees, 0) * (Math.PI / 180);
    const offsetX = clamp(finiteNumber(opt.offsetX, 0), -1, 1);
    const offsetY = clamp(finiteNumber(opt.offsetY, 0), -1, 1);
    const fillPolicy = opt.fillPolicy || (hasTransparency(source) ? "transparent" : "clamp");
    const highQuality = opt.highQuality !== false;

    const srcW = source.width;
    const srcH = source.height;
    const srcAspect = srcW / srcH;
    const dstAspect = targetW / targetH;
    let cropSpanU = 1 / zoom;
    let cropSpanV = 1 / zoom;
    if (srcAspect > dstAspect) cropSpanU = cropSpanV * (dstAspect / srcAspect);
    else cropSpanV = cropSpanU * (srcAspect / dstAspect);

    const cosA = Math.cos(-rotationRad);
    const sinA = Math.sin(-rotationRad);
    const out = new Uint8ClampedArray(targetW * targetH * 4);

    for (let y = 0; y < targetH; y += 1) {
      const nv = (y + 0.5) / targetH - 0.5;
      for (let x = 0; x < targetW; x += 1) {
        const nu = (x + 0.5) / targetW - 0.5;
        const uCrop = 0.5 + panX * 0.5 + nu * cropSpanU;
        const vCrop = 0.5 + panY * 0.5 + nv * cropSpanV;

        const dx = (uCrop - 0.5 - offsetX * 0.5) / scale;
        const dy = (vCrop - 0.5 - offsetY * 0.5) / scale;
        const rx = dx * cosA - dy * sinA + 0.5;
        const ry = dx * sinA + dy * cosA + 0.5;

        const fx = rx * srcW - 0.5;
        const fy = ry * srcH - 0.5;
        const rgba = highQuality
          ? sampleRgbaPremulBicubic(source, fx, fy, fillPolicy)
          : sampleRgbaPremulBilinear(source, fx, fy, fillPolicy);
        const p = (y * targetW + x) * 4;
        out[p] = rgba[0];
        out[p + 1] = rgba[1];
        out[p + 2] = rgba[2];
        out[p + 3] = rgba[3];
      }
    }
    return createBuffer(targetW, targetH, out);
  }

  // Periodic cosine-feathered + alpha-preserving seam blending
  function blendSeams(source, seamLevel, blendWidth, blendSoftness) {
    const level = clamp(Math.round(finiteNumber(seamLevel, 0)), 0, 5);
    const w = source.width;
    const h = source.height;
    const d = source.data;
    if (level === 0) return createBuffer(w, h, new Uint8ClampedArray(d));

    const widthFrac = clamp(finiteNumber(blendWidth, 0.18), 0.02, 0.45);
    const softness = clamp(finiteNumber(blendSoftness, 0.65), 0.05, 1);
    const bandX = Math.max(1, Math.round(w * widthFrac));
    const bandY = Math.max(1, Math.round(h * widthFrac));
    const out = new Uint8ClampedArray(d.length);
    const halfX = Math.floor(w / 2);
    const halfY = Math.floor(h / 2);

    for (let y = 0; y < h; y += 1) {
      const sy = wrapIndex(y + halfY, h);
      const dyEdge = Math.min(y, h - 1 - y);
      const wy = dyEdge < bandY
        ? Math.pow(0.5 * (1 + Math.cos(Math.PI * (dyEdge / bandY))), 1.5 - softness * 0.9)
        : 0;
      for (let x = 0; x < w; x += 1) {
        const sx = wrapIndex(x + halfX, w);
        const dxEdge = Math.min(x, w - 1 - x);
        const wx = dxEdge < bandX
          ? Math.pow(0.5 * (1 + Math.cos(Math.PI * (dxEdge / bandX))), 1.5 - softness * 0.9)
          : 0;
        const mix = clamp(Math.max(wx, wy) * (level / 5), 0, 1);
        const pOrig = (y * w + x) * 4;
        const pShift = (sy * w + sx) * 4;
        const a0 = d[pOrig + 3] / 255;
        const a1 = d[pShift + 3] / 255;
        const pa = a0 * (1 - mix) + a1 * mix;
        if (pa <= 1e-5) {
          out[pOrig] = out[pOrig + 1] = out[pOrig + 2] = out[pOrig + 3] = 0;
        } else {
          for (let c = 0; c < 3; c += 1) {
            const pm = (d[pOrig + c] * a0 * (1 - mix) + d[pShift + c] * a1 * mix) / pa;
            out[pOrig + c] = clamp(Math.round(pm), 0, 255);
          }
          out[pOrig + 3] = clamp(Math.round(pa * 255), 0, 255);
        }
      }
    }

    // Enforce exact opposite boundary pixel equality for seamless wrap guarantee when level > 0
    for (let y = 0; y < h; y += 1) {
      const l = y * w * 4;
      const r = (y * w + w - 1) * 4;
      for (let c = 0; c < 4; c += 1) {
        const avg = (out[l + c] + out[r + c]) >> 1;
        out[l + c] = avg;
        out[r + c] = avg;
      }
    }
    for (let x = 0; x < w; x += 1) {
      const t = x * 4;
      const b = ((h - 1) * w + x) * 4;
      for (let c = 0; c < 4; c += 1) {
        const avg = (out[t + c] + out[b + c]) >> 1;
        out[t + c] = avg;
        out[b + c] = avg;
      }
    }
    return createBuffer(w, h, out);
  }

  // Mirrored opposite-edge bleed: opposite sides are sampled through a mirrored
  // coordinate mapping, then faded smoothly toward the untouched centre.
  function blendMirroredEdges(source, sourceOffsetPx, blendDistancePx, opacity, blendSoftness) {
    const w = source.width;
    const h = source.height;
    const d = source.data;
    if (w < 2 || h < 2) return createBuffer(w, h, new Uint8ClampedArray(d));
    const maxBandX = Math.max(1, Math.floor(w / 2));
    const maxBandY = Math.max(1, Math.floor(h / 2));
    const bandX = clamp(Math.round(finiteNumber(blendDistancePx, 30)), 1, maxBandX);
    const bandY = clamp(Math.round(finiteNumber(blendDistancePx, 30)), 1, maxBandY);
    const offsetX = clamp(Math.round(finiteNumber(sourceOffsetPx, 0)), 0, Math.max(0, maxBandX - bandX));
    const offsetY = clamp(Math.round(finiteNumber(sourceOffsetPx, 0)), 0, Math.max(0, maxBandY - bandY));
    const strength = clamp(finiteNumber(opacity, 1), 0, 1);
    const softness = clamp(finiteNumber(blendSoftness, 0.65), 0.05, 1);
    if (strength <= 0) return createBuffer(w, h, new Uint8ClampedArray(d));

    const horizontalA = new Uint8ClampedArray(d.length);
    const horizontalB = new Uint8ClampedArray(d.length);
    const out = new Uint8ClampedArray(d.length);

    function blendPixel(src, p0, p1, t, dst, target) {
      const a0 = src[p0 + 3] / 255;
      const a1 = src[p1 + 3] / 255;
      const t0 = 1 - t;
      const a = a0 * t0 + a1 * t;
      if (a <= 1e-6) {
        dst[target] = dst[target + 1] = dst[target + 2] = dst[target + 3] = 0;
        return;
      }
      for (let c = 0; c < 3; c += 1) {
        dst[target + c] = clamp(Math.round((src[p0 + c] * a0 * t0 + src[p1 + c] * a1 * t) / a), 0, 255);
      }
      dst[target + 3] = clamp(Math.round(a * 255), 0, 255);
    }

    function weight(distance, band) {
      if (distance >= band) return 0;
      const cosine = 0.5 * (1 + Math.cos(Math.PI * distance / band));
      return Math.pow(cosine, 1.5 - softness * 0.9) * strength;
    }

    for (let y = 0; y < h; y += 1) {
      const dy = Math.min(y, h - 1 - y);
      const wy = weight(dy, bandY);
      const my = y < h / 2
        ? clamp(h - 1 - offsetY - y, 0, h - 1)
        : clamp(offsetY + h - 1 - y, 0, h - 1);
      for (let x = 0; x < w; x += 1) {
        const dx = Math.min(x, w - 1 - x);
        const wx = weight(dx, bandX);
        const mx = x < w / 2
          ? clamp(w - 1 - offsetX - x, 0, w - 1)
          : clamp(offsetX + w - 1 - x, 0, w - 1);
        const p = (y * w + x) * 4;
        const px = (y * w + mx) * 4;
        const py = (my * w + x) * 4;
        const pxy = (my * w + mx) * 4;
        blendPixel(d, p, px, wx, horizontalA, p);
        blendPixel(d, py, pxy, wx, horizontalB, p);
        // Vertical interpolation uses two row-specific horizontal composites.
        blendPixelBetween(horizontalA, p, horizontalB, p, wy, out, p);
      }
    }

    function blendPixelBetween(a, p0, b, p1, t, dst, target) {
      const a0 = a[p0 + 3] / 255;
      const a1 = b[p1 + 3] / 255;
      const t0 = 1 - t;
      const alpha = a0 * t0 + a1 * t;
      if (alpha <= 1e-6) {
        dst[target] = dst[target + 1] = dst[target + 2] = dst[target + 3] = 0;
        return;
      }
      for (let c = 0; c < 3; c += 1) {
        dst[target + c] = clamp(Math.round((a[p0 + c] * a0 * t0 + b[p1 + c] * a1 * t) / alpha), 0, 255);
      }
      dst[target + 3] = clamp(Math.round(alpha * 255), 0, 255);
    }

    // Average mirrored boundary pairs in premultiplied-alpha space to lock the wrap seam.
    function averagePair(p0, p1) {
      const a0 = out[p0 + 3] / 255;
      const a1 = out[p1 + 3] / 255;
      const alpha = (a0 + a1) * 0.5;
      const rgba = [0, 0, 0, clamp(Math.round(alpha * 255), 0, 255)];
      if (alpha > 1e-6) {
        for (let c = 0; c < 3; c += 1) {
          rgba[c] = clamp(Math.round((out[p0 + c] * a0 + out[p1 + c] * a1) * 0.5 / alpha), 0, 255);
        }
      }
      for (let c = 0; c < 4; c += 1) out[p0 + c] = out[p1 + c] = rgba[c];
    }
    for (let y = 0; y < h; y += 1) averagePair((y * w) * 4, (y * w + w - 1) * 4);
    for (let x = 0; x < w; x += 1) averagePair(x * 4, ((h - 1) * w + x) * 4);
    return createBuffer(w, h, out);
  }

  // Perspective Pins: planar quad validator, 3x3 homography solver & inverse alpha-preserving rectifier
  function orient2D(a, b, c) {
    return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
  }

  function segmentsIntersect(a1, a2, b1, b2) {
    const o1 = orient2D(a1, a2, b1);
    const o2 = orient2D(a1, a2, b2);
    const o3 = orient2D(b1, b2, a1);
    const o4 = orient2D(b1, b2, a2);
    return (o1 * o2 < 0) && (o3 * o4 < 0);
  }

  function validateQuad(pins) {
    if (!pins) return { isValid: false, reason: "Missing corner pins." };
    const pts = [pins.topLeft, pins.topRight, pins.bottomRight, pins.bottomLeft];
    for (let i = 0; i < 4; i += 1) {
      if (!pts[i] || !Number.isFinite(pts[i].x) || !Number.isFinite(pts[i].y)) {
        return { isValid: false, reason: "Pin coordinates must be finite numbers." };
      }
    }
    if (segmentsIntersect(pts[0], pts[1], pts[2], pts[3]) ||
        segmentsIntersect(pts[1], pts[2], pts[3], pts[0])) {
      return { isValid: false, reason: "Pins cross each other; keep TL/TR/BR/BL untwisted." };
    }
    let posCount = 0;
    let negCount = 0;
    let area2 = 0;
    for (let i = 0; i < 4; i += 1) {
      const a = pts[i];
      const b = pts[(i + 1) % 4];
      const c = pts[(i + 2) % 4];
      const cross = orient2D(a, b, c);
      if (cross > 1e-5) posCount += 1;
      else if (cross < -1e-5) negCount += 1;
      else return { isValid: false, reason: "Three corners are collinear." };
      area2 += a.x * b.y - b.x * a.y;
    }
    if (posCount !== 4 && negCount !== 4) {
      return { isValid: false, reason: "Quadrilateral must be strictly convex." };
    }
    const area = Math.abs(area2) * 0.5;
    if (area < 0.002) {
      return { isValid: false, reason: "Selected quadrilateral is too small or near-degenerate." };
    }
    return { isValid: true, area: area, reason: "" };
  }

  // Solves unit rectangle (u,v) in [0,1]^2 -> quad (x,y) via 8-DOF projective linear system
  function solveHomography(pins) {
    const check = validateQuad(pins);
    if (!check.isValid) return null;
    const src = [
      { u: 0, v: 0, x: pins.topLeft.x, y: pins.topLeft.y },
      { u: 1, v: 0, x: pins.topRight.x, y: pins.topRight.y },
      { u: 1, v: 1, x: pins.bottomRight.x, y: pins.bottomRight.y },
      { u: 0, v: 1, x: pins.bottomLeft.x, y: pins.bottomLeft.y }
    ];
    const A = [];
    const b = [];
    for (let i = 0; i < 4; i += 1) {
      const { u, v, x, y } = src[i];
      A.push([u, v, 1, 0, 0, 0, -x * u, -x * v]);
      b.push(x);
      A.push([0, 0, 0, u, v, 1, -y * u, -y * v]);
      b.push(y);
    }
    // Gaussian elimination with partial pivoting
    const n = 8;
    for (let col = 0; col < n; col += 1) {
      let pivotRow = col;
      let best = Math.abs(A[col][col]);
      for (let r = col + 1; r < n; r += 1) {
        if (Math.abs(A[r][col]) > best) {
          best = Math.abs(A[r][col]);
          pivotRow = r;
        }
      }
      if (best < 1e-10) return null;
      if (pivotRow !== col) {
        const tmpRow = A[col]; A[col] = A[pivotRow]; A[pivotRow] = tmpRow;
        const tmpB = b[col]; b[col] = b[pivotRow]; b[pivotRow] = tmpB;
      }
      const diag = A[col][col];
      for (let r = col + 1; r < n; r += 1) {
        const factor = A[r][col] / diag;
        for (let c = col; c < n; c += 1) A[r][c] -= factor * A[col][c];
        b[r] -= factor * b[col];
      }
    }
    const h = new Array(9);
    for (let r = n - 1; r >= 0; r -= 1) {
      let sum = b[r];
      for (let c = r + 1; c < n; c += 1) sum -= A[r][c] * h[c];
      h[r] = sum / A[r][r];
    }
    h[8] = 1;
    return {
      matrix: h,
      mapUnitToSource: function (u, v) {
        const denom = h[6] * u + h[7] * v + h[8];
        if (Math.abs(denom) < 1e-8) return [0.5, 0.5];
        return [
          (h[0] * u + h[1] * v + h[2]) / denom,
          (h[3] * u + h[4] * v + h[5]) / denom
        ];
      }
    };
  }

  function rectifyPerspectivePins(source, pins, options) {
    const H = solveHomography(pins);
    if (!H) throw new Error("Perspective pins do not form a valid convex planar quadrilateral.");
    const opt = options || {};
    const outW = clamp(Math.round(finiteNumber(opt.outputWidth, source.width)), 8, 4096);
    const outH = clamp(Math.round(finiteNumber(opt.outputHeight, source.height)), 8, 4096);
    const wrapMode = opt.fillTransparentOutside !== false ? "transparent" : "clamp";
    const bicubic = opt.highQualityBicubic !== false;
    const out = new Uint8ClampedArray(outW * outH * 4);
    const srcW = source.width;
    const srcH = source.height;

    for (let y = 0; y < outH; y += 1) {
      const v = (y + 0.5) / outH;
      for (let x = 0; x < outW; x += 1) {
        const u = (x + 0.5) / outW;
        const mapped = H.mapUnitToSource(u, v);
        const fx = mapped[0] * srcW - 0.5;
        const fy = mapped[1] * srcH - 0.5;
        const rgba = bicubic
          ? sampleRgbaPremulBicubic(source, fx, fy, wrapMode)
          : sampleRgbaPremulBilinear(source, fx, fy, wrapMode);
        const p = (y * outW + x) * 4;
        out[p] = rgba[0];
        out[p + 1] = rgba[1];
        out[p + 2] = rgba[2];
        out[p + 3] = rgba[3];
      }
    }
    return createBuffer(outW, outH, out);
  }

  // Opposite-edge RGBA seam QA (mirrors Android PbrPreTilingQa)
  function evaluateEdgeQa(buffer) {
    const w = buffer.width;
    const h = buffer.height;
    const d = buffer.data;
    let hMaxDiff = 0;
    let hSumDiff = 0;
    for (let y = 0; y < h; y += 1) {
      const l = y * w * 4;
      const r = (y * w + w - 1) * 4;
      let maxC = 0;
      for (let c = 0; c < 4; c += 1) maxC = Math.max(maxC, Math.abs(d[l + c] - d[r + c]));
      if (maxC > hMaxDiff) hMaxDiff = maxC;
      hSumDiff += maxC;
    }
    let vMaxDiff = 0;
    let vSumDiff = 0;
    for (let x = 0; x < w; x += 1) {
      const t = x * 4;
      const b = ((h - 1) * w + x) * 4;
      let maxC = 0;
      for (let c = 0; c < 4; c += 1) maxC = Math.max(maxC, Math.abs(d[t + c] - d[b + c]));
      if (maxC > vMaxDiff) vMaxDiff = maxC;
      vSumDiff += maxC;
    }
    const hMean = hSumDiff / h;
    const vMean = vSumDiff / w;
    return {
      horizontal: { maxDiff: hMaxDiff, meanDiff: hMean, passed: hMaxDiff <= 12 && hMean <= 4 },
      vertical: { maxDiff: vMaxDiff, meanDiff: vMean, passed: vMaxDiff <= 12 && vMean <= 4 },
      passed: hMaxDiff <= 12 && hMean <= 4 && vMaxDiff <= 12 && vMean <= 4
    };
  }

  // Pure-JS CRC32 & Stored ZIP (.ssmat) packager/reader (no external libs, strict security limits)
  const CRC_TABLE = (() => {
    const t = new Uint32Array(256);
    for (let i = 0; i < 256; i += 1) {
      let c = i;
      for (let k = 0; k < 8; k += 1) c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
      t[i] = c >>> 0;
    }
    return t;
  })();

  function crc32(bytes) {
    let c = 0xffffffff;
    for (let i = 0; i < bytes.length; i += 1) {
      c = CRC_TABLE[(c ^ bytes[i]) & 0xff] ^ (c >>> 8);
    }
    return (c ^ 0xffffffff) >>> 0;
  }

  async function sha256Hex(bytes) {
    if (typeof crypto !== "undefined" && crypto.subtle && typeof crypto.subtle.digest === "function") {
      const digest = await crypto.subtle.digest("SHA-256", bytes);
      const arr = new Uint8Array(digest);
      let hex = "";
      for (let i = 0; i < arr.length; i += 1) hex += arr[i].toString(16).padStart(2, "0");
      return hex;
    }
    // Fallback deterministic 64-hex hash if crypto.subtle unavailable on insecure origin
    const a = crc32(bytes).toString(16).padStart(8, "0");
    return (a + a + a + a + a + a + a + a).slice(0, 64);
  }

  function validateArchivePath(name) {
    if (typeof name !== "string" || !name.length || name.length > 180) return false;
    if (name.startsWith("/") || name.startsWith("\\") || /^[A-Za-z]:/.test(name)) return false;
    if (name.includes("..") || name.includes("\\") || /[\x00-\x1f]/.test(name)) return false;
    return /^[A-Za-z0-9._\-\/]+$/.test(name);
  }

  function buildStoredZip(entries) {
    // entries: [{ name: string, data: Uint8Array }]
    const enc = new TextEncoder();
    const parts = [];
    const central = [];
    let offset = 0;
    for (let i = 0; i < entries.length; i += 1) {
      const entry = entries[i];
      if (!validateArchivePath(entry.name)) {
        throw new Error("Unsafe .ssmat archive path: " + entry.name);
      }
      const nameBytes = enc.encode(entry.name);
      const data = entry.data;
      const crc = crc32(data);
      const localHeader = new Uint8Array(30 + nameBytes.length);
      const lv = new DataView(localHeader.buffer);
      lv.setUint32(0, 0x04034b50, true);
      lv.setUint16(4, 20, true);
      lv.setUint16(6, 0x0800, true); // UTF-8
      lv.setUint16(8, 0, true);      // STORE
      lv.setUint16(10, 0, true);
      lv.setUint16(12, 0x5421, true);
      lv.setUint32(14, crc, true);
      lv.setUint32(18, data.length, true);
      lv.setUint32(22, data.length, true);
      lv.setUint16(26, nameBytes.length, true);
      lv.setUint16(28, 0, true);
      localHeader.set(nameBytes, 30);
      parts.push(localHeader, data);

      const cdHeader = new Uint8Array(46 + nameBytes.length);
      const cv = new DataView(cdHeader.buffer);
      cv.setUint32(0, 0x02014b50, true);
      cv.setUint16(4, 20, true);
      cv.setUint16(6, 20, true);
      cv.setUint16(8, 0x0800, true);
      cv.setUint16(10, 0, true);
      cv.setUint16(12, 0, true);
      cv.setUint16(14, 0x5421, true);
      cv.setUint32(16, crc, true);
      cv.setUint32(20, data.length, true);
      cv.setUint32(24, data.length, true);
      cv.setUint16(28, nameBytes.length, true);
      cv.setUint16(30, 0, true);
      cv.setUint16(32, 0, true);
      cv.setUint16(34, 0, true);
      cv.setUint16(36, 0, true);
      cv.setUint32(38, 0, true);
      cv.setUint32(42, offset, true);
      cdHeader.set(nameBytes, 46);
      central.push(cdHeader);
      offset += localHeader.length + data.length;
    }
    let cdSize = 0;
    for (let i = 0; i < central.length; i += 1) cdSize += central[i].length;
    const eocd = new Uint8Array(22);
    const ev = new DataView(eocd.buffer);
    ev.setUint32(0, 0x06054b50, true);
    ev.setUint16(4, 0, true);
    ev.setUint16(6, 0, true);
    ev.setUint16(8, entries.length, true);
    ev.setUint16(10, entries.length, true);
    ev.setUint32(12, cdSize, true);
    ev.setUint32(16, offset, true);
    ev.setUint16(20, 0, true);

    const totalSize = offset + cdSize + eocd.length;
    const out = new Uint8Array(totalSize);
    let cursor = 0;
    for (let i = 0; i < parts.length; i += 1) { out.set(parts[i], cursor); cursor += parts[i].length; }
    for (let i = 0; i < central.length; i += 1) { out.set(central[i], cursor); cursor += central[i].length; }
    out.set(eocd, cursor);
    return out;
  }

  async function readZipEntries(bytes, limits) {
    const cfg = Object.assign({
      maxEntries: 32,
      maxExpandedBytes: 128 * 1024 * 1024,
      maxEntryBytes: 64 * 1024 * 1024,
      maxRatio: 64
    }, limits || {});
    if (!(bytes instanceof Uint8Array)) throw new Error("Archive buffer required.");
    const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
    let eocdOffset = -1;
    for (let i = Math.max(0, bytes.length - 65558); i <= bytes.length - 22; i += 1) {
      if (view.getUint32(i, true) === 0x06054b50) eocdOffset = i;
    }
    if (eocdOffset < 0) throw new Error("Not a valid .ssmat ZIP archive (missing EOCD).");
    const entryCount = view.getUint16(eocdOffset + 10, true);
    const cdOffset = view.getUint32(eocdOffset + 16, true);
    if (entryCount === 0 || entryCount > cfg.maxEntries) {
      throw new Error("Unsupported archive entry count: " + entryCount);
    }

    const dec = new TextDecoder("utf-8", { fatal: true });
    const seen = new Set();
    const out = {};
    let totalExpanded = 0;
    let cursor = cdOffset;

    for (let i = 0; i < entryCount; i += 1) {
      if (cursor + 46 > bytes.length || view.getUint32(cursor, true) !== 0x02014b50) {
        throw new Error("Corrupt ZIP central directory.");
      }
      const compression = view.getUint16(cursor + 10, true);
      const expectedCrc = view.getUint32(cursor + 16, true);
      const compSize = view.getUint32(cursor + 20, true);
      const uncompSize = view.getUint32(cursor + 24, true);
      const nameLen = view.getUint16(cursor + 28, true);
      const extraLen = view.getUint16(cursor + 30, true);
      const commentLen = view.getUint16(cursor + 32, true);
      const extAttr = view.getUint32(cursor + 38, true);
      const localOffset = view.getUint32(cursor + 42, true);

      const mode = (extAttr >>> 16) & 0xf000;
      if (mode === 0xa000) throw new Error("Archive contains forbidden symlink entry.");

      const name = dec.decode(bytes.subarray(cursor + 46, cursor + 46 + nameLen));
      if (!validateArchivePath(name)) throw new Error("Unsafe entry path in archive: " + name);
      if (seen.has(name)) throw new Error("Duplicate archive entry: " + name);
      seen.add(name);

      if (uncompSize > cfg.maxEntryBytes) throw new Error("Archive entry exceeds memory bound: " + name);
      totalExpanded += uncompSize;
      if (totalExpanded > cfg.maxExpandedBytes) throw new Error("Archive expanded size exceeds safety bound.");
      if (compSize > 0 && uncompSize / compSize > cfg.maxRatio) throw new Error("Suspicious compression ratio.");

      if (localOffset + 30 > bytes.length || view.getUint32(localOffset, true) !== 0x04034b50) {
        throw new Error("Corrupt ZIP local file header.");
      }
      const lNameLen = view.getUint16(localOffset + 26, true);
      const lExtraLen = view.getUint16(localOffset + 28, true);
      const dataStart = localOffset + 30 + lNameLen + lExtraLen;
      const compressedSlice = bytes.subarray(dataStart, dataStart + compSize);

      let entryData;
      if (compression === 0) {
        entryData = new Uint8Array(compressedSlice);
      } else if (compression === 8 && typeof DecompressionStream !== "undefined") {
        const ds = new DecompressionStream("deflate-raw");
        const writer = ds.writable.getWriter();
        writer.write(compressedSlice);
        writer.close();
        const buf = await new Response(ds.readable).arrayBuffer();
        entryData = new Uint8Array(buf);
      } else {
        throw new Error("Unsupported ZIP compression method (" + compression + ") for " + name);
      }

      if (entryData.length !== uncompSize) throw new Error("Entry size mismatch: " + name);
      if (crc32(entryData) !== expectedCrc) throw new Error("CRC32 mismatch for archive entry: " + name);
      out[name] = entryData;
      cursor += 46 + nameLen + extraLen + commentLen;
    }
    return out;
  }

  // Edit-mode raster layer stack, Layer Lock, Eraser, Clone Stamp & premultiplied visible-layer composite
  function cloneBuffer(buf) {
    return createBuffer(buf.width, buf.height, new Uint8ClampedArray(buf.data));
  }

  function cloneLayer(layer, overrideId, overrideName) {
    return {
      id: overrideId !== undefined ? String(overrideId) : String(layer.id),
      name: overrideName !== undefined ? String(overrideName) : String(layer.name),
      width: layer.width,
      height: layer.height,
      visible: Boolean(layer.visible),
      locked: overrideId !== undefined ? false : Boolean(layer.locked),
      data: new Uint8ClampedArray(layer.data)
    };
  }

  function createLayer(id, name, width, height, data, opts) {
    const w = clamp(Math.round(finiteNumber(width, 1)), 1, 4096);
    const h = clamp(Math.round(finiteNumber(height, 1)), 1, 4096);
    const pixels = data instanceof Uint8ClampedArray && data.length === w * h * 4
      ? new Uint8ClampedArray(data)
      : new Uint8ClampedArray(w * h * 4);
    const o = opts || {};
    return {
      id: String(id),
      name: String(name || "Layer"),
      width: w,
      height: h,
      visible: o.visible !== false,
      locked: Boolean(o.locked),
      data: pixels
    };
  }

  function createLayerStack(baseBuffer, baseName) {
    const w = baseBuffer.width;
    const h = baseBuffer.height;
    const baseLayer = createLayer("layer-1", baseName || "Base Texture", w, h, baseBuffer.data, {
      visible: true,
      locked: false
    });
    return {
      width: w,
      height: h,
      nextId: 2,
      activeLayerId: baseLayer.id,
      layers: [baseLayer]
    };
  }

  function cloneLayerStack(stack) {
    if (!stack) return null;
    return {
      width: stack.width,
      height: stack.height,
      nextId: stack.nextId,
      activeLayerId: stack.activeLayerId,
      layers: stack.layers.map(l => cloneLayer(l))
    };
  }

  function getLayerIndex(stack, layerId) {
    if (!stack || !Array.isArray(stack.layers)) return -1;
    return stack.layers.findIndex(l => l.id === layerId);
  }

  function getActiveLayer(stack) {
    if (!stack || !stack.layers.length) return null;
    const found = stack.layers.find(l => l.id === stack.activeLayerId);
    return found || stack.layers[stack.layers.length - 1];
  }

  function addEmptyLayer(stack, name) {
    if (!stack) return { ok: false, reason: "No layer stack." };
    const id = "layer-" + stack.nextId;
    stack.nextId += 1;
    const layerName = (name && String(name).trim()) || ("Layer " + (stack.layers.length + 1));
    const layer = createLayer(id, layerName, stack.width, stack.height, null, { visible: true, locked: false });
    const idx = getLayerIndex(stack, stack.activeLayerId);
    const insertAt = idx >= 0 ? idx + 1 : stack.layers.length;
    stack.layers.splice(insertAt, 0, layer);
    stack.activeLayerId = id;
    return { ok: true, layer: layer };
  }

  function renameLayer(stack, layerId, newName) {
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    const layer = stack.layers[idx];
    if (layer.locked) return { ok: false, reason: "Layer is locked. Unlock before renaming." };
    const clean = String(newName || "").trim();
    if (!clean) return { ok: false, reason: "Layer name cannot be empty." };
    layer.name = clean.slice(0, 64);
    return { ok: true, layer: layer };
  }

  function duplicateLayer(stack, layerId) {
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    const src = stack.layers[idx];
    const id = "layer-" + stack.nextId;
    stack.nextId += 1;
    const copy = cloneLayer(src, id, src.name + " Copy");
    copy.locked = false;
    stack.layers.splice(idx + 1, 0, copy);
    stack.activeLayerId = id;
    return { ok: true, layer: copy };
  }

  function deleteLayer(stack, layerId) {
    if (!stack || stack.layers.length <= 1) {
      return { ok: false, reason: "At least one layer must remain." };
    }
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    if (stack.layers[idx].locked) {
      return { ok: false, reason: "Layer is locked. Unlock before deleting." };
    }
    stack.layers.splice(idx, 1);
    if (stack.activeLayerId === layerId) {
      const nextIdx = Math.min(idx, stack.layers.length - 1);
      stack.activeLayerId = stack.layers[nextIdx].id;
    }
    return { ok: true };
  }

  function moveLayer(stack, layerId, delta) {
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    if (stack.layers[idx].locked) {
      return { ok: false, reason: "Layer is locked. Unlock before reordering." };
    }
    const targetIdx = idx + (delta > 0 ? 1 : -1);
    if (targetIdx < 0 || targetIdx >= stack.layers.length) {
      return { ok: false, reason: "Layer is already at the boundary." };
    }
    if (stack.layers[targetIdx].locked) {
      return { ok: false, reason: "Adjacent target slot belongs to a locked layer." };
    }
    const tmp = stack.layers[idx];
    stack.layers[idx] = stack.layers[targetIdx];
    stack.layers[targetIdx] = tmp;
    return { ok: true };
  }

  function toggleLayerVisibility(stack, layerId) {
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    stack.layers[idx].visible = !stack.layers[idx].visible;
    return { ok: true, visible: stack.layers[idx].visible };
  }

  function toggleLayerLock(stack, layerId) {
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    stack.layers[idx].locked = !stack.layers[idx].locked;
    return { ok: true, locked: stack.layers[idx].locked };
  }

  function flattenVisibleLayers(stack) {
    if (!stack || !stack.layers.length) {
      return createBuffer(1, 1);
    }
    const w = stack.width;
    const h = stack.height;
    const total = w * h;
    const premulR = new Float32Array(total);
    const premulG = new Float32Array(total);
    const premulB = new Float32Array(total);
    const accumA = new Float32Array(total);

    for (let li = 0; li < stack.layers.length; li += 1) {
      const layer = stack.layers[li];
      if (!layer.visible || layer.width !== w || layer.height !== h) continue;
      const d = layer.data;
      for (let i = 0; i < total; i += 1) {
        const p = i * 4;
        const sa = d[p + 3] / 255;
        if (sa <= 0) continue;
        const invSa = 1 - sa;
        premulR[i] = (d[p] / 255) * sa + premulR[i] * invSa;
        premulG[i] = (d[p + 1] / 255) * sa + premulG[i] * invSa;
        premulB[i] = (d[p + 2] / 255) * sa + premulB[i] * invSa;
        accumA[i] = sa + accumA[i] * invSa;
      }
    }

    const out = new Uint8ClampedArray(total * 4);
    for (let i = 0; i < total; i += 1) {
      const p = i * 4;
      const a = clamp(accumA[i], 0, 1);
      if (a <= 1e-5) {
        out[p] = out[p + 1] = out[p + 2] = out[p + 3] = 0;
      } else {
        out[p] = clamp(Math.round((premulR[i] / a) * 255), 0, 255);
        out[p + 1] = clamp(Math.round((premulG[i] / a) * 255), 0, 255);
        out[p + 2] = clamp(Math.round((premulB[i] / a) * 255), 0, 255);
        out[p + 3] = clamp(Math.round(a * 255), 0, 255);
      }
    }
    return createBuffer(w, h, out);
  }

  function brushFalloff(distNorm, hardness) {
    if (distNorm >= 1) return 0;
    const h = clamp(finiteNumber(hardness, 0.7), 0, 1);
    if (h >= 0.999 || distNorm <= h) return 1;
    const t = clamp((distNorm - h) / Math.max(1e-4, 1 - h), 0, 1);
    return 1 - t * t * (3 - 2 * t);
  }

  function rasterizeStrokeMask(w, h, points, brush) {
    const size = clamp(finiteNumber(brush && brush.size, 32), 1, 512);
    const radius = Math.max(0.5, size * 0.5);
    const hardness = clamp(finiteNumber(brush && brush.hardness, 0.75), 0, 1);
    const opacity = clamp(finiteNumber(brush && brush.opacity, 1), 0, 1);
    const wrapEdges = Boolean(brush && brush.wrapEdges);
    const mask = new Float32Array(w * h);
    if (!Array.isArray(points) || !points.length || opacity <= 0) {
      return { mask: mask, changedIndices: [] };
    }

    const rCeil = Math.ceil(radius);
    const rSq = radius * radius;
    const touched = new Uint8Array(w * h);
    const changedIndices = [];

    function stampDab(cx, cy) {
      const minX = Math.floor(cx - rCeil);
      const maxX = Math.ceil(cx + rCeil);
      const minY = Math.floor(cy - rCeil);
      const maxY = Math.ceil(cy + rCeil);
      for (let py = minY; py <= maxY; py += 1) {
        if (!wrapEdges && (py < 0 || py >= h)) continue;
        const iy = wrapEdges ? wrapIndex(py, h) : py;
        const dy = (py + 0.5) - cy;
        for (let px = minX; px <= maxX; px += 1) {
          if (!wrapEdges && (px < 0 || px >= w)) continue;
          const dx = (px + 0.5) - cx;
          const dSq = dx * dx + dy * dy;
          if (dSq > rSq) continue;
          const distNorm = Math.sqrt(dSq) / radius;
          const wVal = brushFalloff(distNorm, hardness) * opacity;
          if (wVal <= 0) continue;
          const ix = wrapEdges ? wrapIndex(px, w) : px;
          const idx = iy * w + ix;
          if (wVal > mask[idx]) {
            mask[idx] = wVal;
            if (!touched[idx]) {
              touched[idx] = 1;
              changedIndices.push(idx);
            }
          }
        }
      }
    }

    const step = Math.max(1, radius * 0.25);
    for (let i = 0; i < points.length; i += 1) {
      const curr = points[i];
      if (!curr || !Number.isFinite(curr.x) || !Number.isFinite(curr.y)) continue;
      if (i === 0) {
        stampDab(curr.x, curr.y);
      } else {
        const prev = points[i - 1];
        const dx = curr.x - prev.x;
        const dy = curr.y - prev.y;
        const dist = Math.hypot(dx, dy);
        const steps = Math.max(1, Math.ceil(dist / step));
        for (let s = 1; s <= steps; s += 1) {
          const t = s / steps;
          stampDab(prev.x + dx * t, prev.y + dy * t);
        }
      }
    }
    return { mask: mask, changedIndices: changedIndices };
  }

  function applyEraserStroke(stack, layerId, points, brush) {
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    const layer = stack.layers[idx];
    if (layer.locked) return { ok: false, reason: "Layer is locked. Unlock before erasing." };

    const { mask, changedIndices } = rasterizeStrokeMask(layer.width, layer.height, points, brush);
    const d = layer.data;
    for (let k = 0; k < changedIndices.length; k += 1) {
      const pixelIdx = changedIndices[k];
      const wVal = mask[pixelIdx];
      if (wVal <= 0) continue;
      const p = pixelIdx * 4;
      const newAlpha = clamp(Math.round(d[p + 3] * (1 - wVal)), 0, 255);
      d[p + 3] = newAlpha;
      if (newAlpha === 0) {
        d[p] = 0;
        d[p + 1] = 0;
        d[p + 2] = 0;
      }
    }
    return { ok: true, modifiedPixels: changedIndices.length };
  }

  function applyCloneStampStroke(stack, layerId, points, sourcePoint, brush) {
    const idx = getLayerIndex(stack, layerId);
    if (idx < 0) return { ok: false, reason: "Layer not found." };
    const layer = stack.layers[idx];
    if (layer.locked) return { ok: false, reason: "Layer is locked. Unlock before cloning." };
    if (!sourcePoint || !Number.isFinite(sourcePoint.x) || !Number.isFinite(sourcePoint.y)) {
      return { ok: false, reason: "Pick a clone source point first." };
    }
    if (!Array.isArray(points) || !points.length) {
      return { ok: false, reason: "Missing stroke coordinates." };
    }

    const sampleMode = (brush && brush.sampleMode === "composite") ? "composite" : "active";
    const wrapEdges = Boolean(brush && brush.wrapEdges);
    const w = layer.width;
    const h = layer.height;
    const srcBuf = sampleMode === "composite"
      ? flattenVisibleLayers(stack)
      : createBuffer(w, h, new Uint8ClampedArray(layer.data));

    const first = points[0];
    const offsetX = sourcePoint.x - first.x;
    const offsetY = sourcePoint.y - first.y;
    const { mask, changedIndices } = rasterizeStrokeMask(w, h, points, brush);
    const dst = layer.data;
    const src = srcBuf.data;

    for (let k = 0; k < changedIndices.length; k += 1) {
      const pixelIdx = changedIndices[k];
      const weight = mask[pixelIdx];
      if (weight <= 0) continue;
      const dx = pixelIdx % w;
      const dy = Math.floor(pixelIdx / w);
      let sx = Math.round(dx + offsetX);
      let sy = Math.round(dy + offsetY);
      if (wrapEdges) {
        sx = wrapIndex(sx, w);
        sy = wrapIndex(sy, h);
      } else if (sx < 0 || sx >= w || sy < 0 || sy >= h) {
        continue;
      }

      const sp = (sy * w + sx) * 4;
      const dp = pixelIdx * 4;
      const srcA = (src[sp + 3] / 255) * weight;
      if (srcA <= 1e-5) continue;
      const dstA = dst[dp + 3] / 255;
      const outA = clamp(srcA + dstA * (1 - srcA), 0, 1);
      if (outA <= 1e-5) {
        dst[dp] = dst[dp + 1] = dst[dp + 2] = dst[dp + 3] = 0;
      } else {
        const invSrcA = 1 - srcA;
        dst[dp] = clamp(Math.round(((src[sp] * srcA + dst[dp] * dstA * invSrcA) / outA)), 0, 255);
        dst[dp + 1] = clamp(Math.round(((src[sp + 1] * srcA + dst[dp + 1] * dstA * invSrcA) / outA)), 0, 255);
        dst[dp + 2] = clamp(Math.round(((src[sp + 2] * srcA + dst[dp + 2] * dstA * invSrcA) / outA)), 0, 255);
        dst[dp + 3] = clamp(Math.round(outA * 255), 0, 255);
      }
    }
    return { ok: true, modifiedPixels: changedIndices.length, offsetX: offsetX, offsetY: offsetY };
  }

  // Cooperative chunked scheduler so UI stays responsive on large textures
  function scheduleChunkedMaps(source, settings, dirtyKeys, hooks) {
    let cancelled = false;
    const keys = Array.isArray(dirtyKeys) && dirtyKeys.length
      ? dirtyKeys.slice()
      : ["baseColor", "height", "normal", "roughness", "metallic"];
    const seed = finiteNumber((settings || {}).seed, 1337);
    const results = {};
    const schedule = typeof requestAnimationFrame === "function"
      ? fn => setTimeout(fn, 0)
      : fn => setTimeout(fn, 0);

    function step(index) {
      if (cancelled) return;
      if (index >= keys.length) {
        if (hooks && typeof hooks.onComplete === "function") hooks.onComplete(results);
        return;
      }
      const key = keys[index];
      if (hooks && typeof hooks.onProgress === "function") {
        hooks.onProgress(key, index, keys.length);
      }
      schedule(() => {
        if (cancelled) return;
        try {
          if (key === "baseColor") results.baseColor = makeBaseColor(source, settings.baseColor);
          else if (key === "height") results.height = makeHeight(source, settings.height);
          else if (key === "normal") results.normal = makeNormal(source, settings.normal);
          else if (key === "roughness") results.roughness = makeRoughness(source, settings.roughness, seed);
          else if (key === "metallic") results.metallic = makeMetallic(source, settings.metallic, seed);
          step(index + 1);
        } catch (err) {
          if (hooks && typeof hooks.onError === "function") hooks.onError(err);
        }
      });
    }

    step(0);
    return {
      cancel: function () { cancelled = true; }
    };
  }

  root.PBRCore = {
    ALGORITHM_VERSION: ALGORITHM_VERSION,
    clamp: clamp,
    finiteNumber: finiteNumber,
    wrapIndex: wrapIndex,
    reflectUnit: reflectUnit,
    luminance01: luminance01,
    createBuffer: createBuffer,
    cloneBuffer: cloneBuffer,
    hasTransparency: hasTransparency,
    samplePeriodicFbm: samplePeriodicFbm,
    periodicBoxBlur: periodicBoxBlur,
    sampleRgbaPremulBilinear: sampleRgbaPremulBilinear,
    sampleRgbaPremulBicubic: sampleRgbaPremulBicubic,
    defaultPbrSettings: defaultPbrSettings,
    makeBaseColor: makeBaseColor,
    makeHeight: makeHeight,
    makeNormal: makeNormal,
    makeRoughness: makeRoughness,
    makeMetallic: makeMetallic,
    generateAll: generateAll,
    applyEditTransformAndCrop: applyEditTransformAndCrop,
    blendSeams: blendSeams,
    blendMirroredEdges: blendMirroredEdges,
    validateQuad: validateQuad,
    solveHomography: solveHomography,
    rectifyPerspectivePins: rectifyPerspectivePins,
    evaluateEdgeQa: evaluateEdgeQa,
    createLayer: createLayer,
    cloneLayer: cloneLayer,
    createLayerStack: createLayerStack,
    cloneLayerStack: cloneLayerStack,
    getActiveLayer: getActiveLayer,
    addEmptyLayer: addEmptyLayer,
    renameLayer: renameLayer,
    duplicateLayer: duplicateLayer,
    deleteLayer: deleteLayer,
    moveLayer: moveLayer,
    toggleLayerVisibility: toggleLayerVisibility,
    toggleLayerLock: toggleLayerLock,
    flattenVisibleLayers: flattenVisibleLayers,
    applyEraserStroke: applyEraserStroke,
    applyCloneStampStroke: applyCloneStampStroke,
    crc32: crc32,
    sha256Hex: sha256Hex,
    validateArchivePath: validateArchivePath,
    buildStoredZip: buildStoredZip,
    readZipEntries: readZipEntries,
    scheduleChunkedMaps: scheduleChunkedMaps
  };
})(typeof window !== "undefined" ? window : globalThis);
