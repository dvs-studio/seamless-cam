(function (root) {
  "use strict";

  function clamp(value, min, max) {
    return Math.min(max, Math.max(min, value));
  }

  function wrappedLuma(data, width, height, x, y) {
    const xx = (x + width) % width;
    const yy = (y + height) % height;
    const i = (yy * width + xx) * 4;
    return (0.2126 * data[i] + 0.7152 * data[i + 1] + 0.0722 * data[i + 2]) / 255;
  }

  function makeCanvasImageData(width, height, pixels) {
    return new ImageData(new Uint8ClampedArray(pixels), width, height);
  }

  function makeBaseColor(source, settings) {
    const input = source.data;
    const output = new Uint8ClampedArray(input.length);
    const brightness = Number(settings.brightness || 0);
    const contrast = Number(settings.contrast || 1);
    const saturation = Number(settings.saturation || 1);
    for (let i = 0; i < input.length; i += 4) {
      const r = input[i], g = input[i + 1], b = input[i + 2];
      const gray = 0.2126 * r + 0.7152 * g + 0.0722 * b;
      for (let c = 0; c < 3; c += 1) {
        const original = input[i + c];
        const saturated = gray + (original - gray) * saturation;
        output[i + c] = clamp(((saturated / 255 - 0.5) * contrast + 0.5 + brightness) * 255, 0, 255);
      }
      output[i + 3] = input[i + 3];
    }
    return makeCanvasImageData(source.width, source.height, output);
  }

  function makeHeight(source, settings) {
    const output = new Uint8ClampedArray(source.data.length);
    const contrast = Number(settings.contrast || 1);
    const midpoint = Number(settings.midpoint ?? 0.5);
    const scale = Number(settings.scale || 1);
    for (let i = 0; i < source.data.length; i += 4) {
      const luma = (0.2126 * source.data[i] + 0.7152 * source.data[i + 1] + 0.0722 * source.data[i + 2]) / 255;
      const value = clamp(((luma - midpoint) * contrast * scale) + midpoint, 0, 1) * 255;
      output[i] = output[i + 1] = output[i + 2] = value;
      output[i + 3] = source.data[i + 3];
    }
    return makeCanvasImageData(source.width, source.height, output);
  }

  function makeNormal(heightMap, settings) {
    const width = heightMap.width, height = heightMap.height;
    const src = heightMap.data;
    const output = new Uint8ClampedArray(src.length);
    const strength = Number(settings.strength || 3);
    const detail = Number(settings.detail || 1);
    const invertY = Boolean(settings.invertY);
    for (let y = 0; y < height; y += 1) {
      for (let x = 0; x < width; x += 1) {
        const left = wrappedLuma(src, width, height, x - 1, y);
        const right = wrappedLuma(src, width, height, x + 1, y);
        const up = wrappedLuma(src, width, height, x, y - 1);
        const down = wrappedLuma(src, width, height, x, y + 1);
        const nx = -(right - left) * strength * detail;
        const ny = (invertY ? -1 : 1) * (down - up) * strength * detail;
        const nz = 1;
        const inv = 1 / Math.sqrt(nx * nx + ny * ny + nz * nz);
        const i = (y * width + x) * 4;
        output[i] = (nx * inv * 0.5 + 0.5) * 255;
        output[i + 1] = (ny * inv * 0.5 + 0.5) * 255;
        output[i + 2] = (nz * inv * 0.5 + 0.5) * 255;
        output[i + 3] = src[i + 3];
      }
    }
    return makeCanvasImageData(width, height, output);
  }

  function makeRoughness(source, settings) {
    const width = source.width, height = source.height;
    const src = source.data;
    const output = new Uint8ClampedArray(src.length);
    const base = Number(settings.base ?? 0.55);
    const variation = Number(settings.variation ?? 0.35);
    const invert = Boolean(settings.invert);
    for (let y = 0; y < height; y += 1) {
      for (let x = 0; x < width; x += 1) {
        const here = wrappedLuma(src, width, height, x, y);
        const average = (
          wrappedLuma(src, width, height, x - 1, y) +
          wrappedLuma(src, width, height, x + 1, y) +
          wrappedLuma(src, width, height, x, y - 1) +
          wrappedLuma(src, width, height, x, y + 1)
        ) * 0.25;
        let value = clamp(base + Math.abs(here - average) * variation * 3, 0, 1);
        if (invert) value = 1 - value;
        const i = (y * width + x) * 4;
        const v = value * 255;
        output[i] = output[i + 1] = output[i + 2] = v;
        output[i + 3] = src[i + 3];
      }
    }
    return makeCanvasImageData(width, height, output);
  }

  function makeMetallic(source, settings) {
    const output = new Uint8ClampedArray(source.data.length);
    const amount = Number(settings.amount ?? 0.65);
    const threshold = Number(settings.threshold ?? 0.48);
    const softness = Math.max(0.001, Number(settings.softness ?? 0.12));
    for (let i = 0; i < source.data.length; i += 4) {
      const luma = (0.2126 * source.data[i] + 0.7152 * source.data[i + 1] + 0.0722 * source.data[i + 2]) / 255;
      const t = clamp((luma - (threshold - softness)) / (softness * 2), 0, 1);
      const smooth = t * t * (3 - 2 * t);
      const value = clamp(smooth * amount, 0, 1) * 255;
      output[i] = output[i + 1] = output[i + 2] = value;
      output[i + 3] = source.data[i + 3];
    }
    return makeCanvasImageData(source.width, source.height, output);
  }

  function generateAll(source, settings) {
    const baseColor = makeBaseColor(source, settings.baseColor);
    const height = makeHeight(source, settings.height);
    return {
      baseColor: baseColor,
      height: height,
      normal: makeNormal(height, settings.normal),
      roughness: makeRoughness(source, settings.roughness),
      metallic: makeMetallic(source, settings.metallic)
    };
  }

  root.PBRCore = {
    clamp: clamp,
    wrappedLuma: wrappedLuma,
    makeBaseColor: makeBaseColor,
    makeHeight: makeHeight,
    makeNormal: makeNormal,
    makeRoughness: makeRoughness,
    makeMetallic: makeMetallic,
    generateAll: generateAll
  };
})(window);
