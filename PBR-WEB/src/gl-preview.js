(function (root) {
  "use strict";

  const vertexSource = `#version 300 es
  precision highp float;
  layout(location=0) in vec3 aPosition;
  layout(location=1) in vec3 aNormal;
  layout(location=2) in vec3 aTangent;
  layout(location=3) in vec2 aUv;

  uniform mat4 uMvp;
  uniform mat4 uModel;
  uniform mat4 uView;
  uniform mat3 uNormalMatrix;

  out vec3 vWorldPos;
  out vec3 vNormal;
  out vec3 vTangent;
  out vec3 vBitangent;
  out vec3 vViewNormal;
  out vec2 vUv;

  void main() {
    vec4 worldPos = uModel * vec4(aPosition, 1.0);
    vWorldPos = worldPos.xyz;
    vec3 N = normalize(uNormalMatrix * aNormal);
    vec3 T = normalize(uNormalMatrix * aTangent);
    T = normalize(T - dot(T, N) * N);
    vec3 B = cross(N, T);
    vNormal = N;
    vTangent = T;
    vBitangent = B;
    vViewNormal = normalize(mat3(uView) * N);
    vUv = aUv;
    gl_Position = uMvp * vec4(aPosition, 1.0);
  }`;

  const fragmentSource = `#version 300 es
  precision highp float;

  in vec3 vWorldPos;
  in vec3 vNormal;
  in vec3 vTangent;
  in vec3 vBitangent;
  in vec3 vViewNormal;
  in vec2 vUv;

  uniform sampler2D uBaseColor;
  uniform sampler2D uNormalMap;
  uniform sampler2D uHeightMap;
  uniform sampler2D uRoughness;
  uniform sampler2D uMetallic;
  uniform sampler2D uMatcap;
  uniform sampler2D uEnvironment;

  uniform int uMode;            // 0 = studio, 1 = matcap, 2 = hdri (unprefiltered preview)
  uniform int uHasEnvironment;
  uniform int uHasMatcap;
  uniform vec3 uCameraPos;
  uniform vec2 uUvTiling;
  uniform float uReliefDepth;   // Calibrated depth [0.0 .. 0.22], 0 disables POM
  uniform float uReliefMidpoint;
  uniform int uReliefSamplesMin;
  uniform int uReliefSamplesMax;
  uniform int uNormalConvention;// 0 = OpenGL (+Y), 1 = DirectX (-Y)
  uniform float uEnvExposure;
  uniform float uEnvRotation;
  uniform float uEnvIntensity;
  uniform float uLightKeyIntensity;
  uniform float uAlphaCutoff;

  out vec4 fragColor;

  const float PI = 3.14159265359;

  vec2 wrapUv(vec2 uv) {
    return fract(uv);
  }

  vec2 parallaxOcclusionMap(vec2 uv, vec3 viewDirTangent) {
    if (uReliefDepth <= 0.0005) {
      return uv;
    }
    float ndotv = clamp(abs(viewDirTangent.z), 0.08, 1.0);
    float numLayers = mix(float(uReliefSamplesMax), float(uReliefSamplesMin), ndotv);
    float layerDepth = 1.0 / max(numLayers, 1.0);
    float currentLayerDepth = 0.0;

    // Clamp extreme grazing-angle offsets to avoid unstable UV swimming
    float safeZ = max(viewDirTangent.z, 0.22);
    vec2 P = (viewDirTangent.xy / safeZ) * uReliefDepth;
    vec2 deltaTexCoords = P / numLayers;

    vec2 currentTexCoords = uv;
    float currentDepthValue = clamp(1.0 - texture(uHeightMap, wrapUv(currentTexCoords)).r, 0.0, 1.0);
    // Offset initial coordinate slightly around midpoint
    currentTexCoords += P * (uReliefMidpoint - 0.5) * 0.35;

    for (int i = 0; i < 40; i += 1) {
      if (float(i) >= numLayers || currentLayerDepth >= currentDepthValue) break;
      currentTexCoords -= deltaTexCoords;
      currentDepthValue = clamp(1.0 - texture(uHeightMap, wrapUv(currentTexCoords)).r, 0.0, 1.0);
      currentLayerDepth += layerDepth;
    }

    vec2 prevTexCoords = currentTexCoords + deltaTexCoords;
    float afterDepth = currentDepthValue - currentLayerDepth;
    float prevSample = clamp(1.0 - texture(uHeightMap, wrapUv(prevTexCoords)).r, 0.0, 1.0);
    float beforeDepth = prevSample - (currentLayerDepth - layerDepth);
    float denom = afterDepth - beforeDepth;
    float weight = abs(denom) > 1e-5 ? clamp(afterDepth / denom, 0.0, 1.0) : 0.5;
    return mix(currentTexCoords, prevTexCoords, weight);
  }

  float distributionGGX(vec3 N, vec3 H, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float NdotH = max(dot(N, H), 0.0);
    float NdotH2 = NdotH * NdotH;
    float denom = NdotH2 * (a2 - 1.0) + 1.0;
    return a2 / max(PI * denom * denom, 0.0001);
  }

  float geometrySchlickGGX(float NdotV, float roughness) {
    float r = roughness + 1.0;
    float k = (r * r) / 8.0;
    return NdotV / max(NdotV * (1.0 - k) + k, 0.0001);
  }

  float geometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
    return geometrySchlickGGX(max(dot(N, V), 0.0), roughness) *
           geometrySchlickGGX(max(dot(N, L), 0.0), roughness);
  }

  vec3 fresnelSchlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
  }

  vec2 equirectUv(vec3 direction) {
    vec3 d = normalize(direction);
    float c = cos(uEnvRotation);
    float s = sin(uEnvRotation);
    vec3 rot = vec3(d.x * c - d.z * s, d.y, d.x * s + d.z * c);
    return vec2(atan(rot.z, rot.x) / (2.0 * PI) + 0.5, asin(clamp(rot.y, -1.0, 1.0)) / PI + 0.5);
  }

  void main() {
    vec3 geomN = normalize(vNormal);
    vec3 T = normalize(vTangent);
    vec3 B = normalize(vBitangent);
    mat3 TBN = mat3(T, B, geomN);

    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 viewDirTangent = normalize(transpose(TBN) * V);

    vec2 baseUv = vUv * uUvTiling;
    vec2 displacedUv = wrapUv(parallaxOcclusionMap(baseUv, viewDirTangent));

    vec4 baseSample = texture(uBaseColor, displacedUv);
    if (baseSample.a < uAlphaCutoff) discard;
    vec3 baseLinear = pow(clamp(baseSample.rgb, 0.0, 1.0), vec3(2.2));
    float roughness = clamp(texture(uRoughness, displacedUv).r, 0.05, 1.0);
    float metallic = clamp(texture(uMetallic, displacedUv).r, 0.0, 1.0);

    vec3 mapN = texture(uNormalMap, displacedUv).xyz * 2.0 - 1.0;
    if (uNormalConvention == 1) {
      mapN.y = -mapN.y;
    }
    vec3 N = normalize(TBN * mapN);

    if (uMode == 1 && uHasMatcap == 1) {
      vec3 viewN = normalize(vViewNormal + (N - geomN) * 0.65);
      vec2 matUv = clamp(viewN.xy * 0.49 + 0.5, vec2(0.002), vec2(0.998));
      vec3 matcap = pow(texture(uMatcap, matUv).rgb, vec3(2.2));
      vec3 lit = matcap * mix(vec3(0.75), baseLinear + vec3(0.22), 0.35);
      lit = pow(max(lit / (lit + vec3(1.0)), vec3(0.0)), vec3(1.0 / 2.2));
      fragColor = vec4(lit, baseSample.a);
      return;
    }

    vec3 keyDir = normalize(vec3(-0.48, 0.78, 0.85));
    vec3 fillDir = normalize(vec3(0.72, -0.25, 0.52));
    vec3 rimDir = normalize(vec3(0.15, 0.65, -0.82));

    vec3 F0 = mix(vec3(0.04), baseLinear, metallic);
    float NdotV = max(dot(N, V), 0.001);

    vec3 lo = vec3(0.0);
    vec3 lights[3];
    vec3 lightColors[3];
    lights[0] = keyDir;  lightColors[0] = vec3(2.3, 2.24, 2.15) * uLightKeyIntensity;
    lights[1] = fillDir; lightColors[1] = vec3(0.55, 0.64, 0.78) * uLightKeyIntensity;
    lights[2] = rimDir;  lightColors[2] = vec3(0.85, 0.90, 1.0) * uLightKeyIntensity;

    for (int i = 0; i < 3; i += 1) {
      vec3 L = lights[i];
      vec3 H = normalize(V + L);
      float NdotL = max(dot(N, L), 0.0);
      vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
      float D = distributionGGX(N, H, roughness);
      float G = geometrySmith(N, V, L, roughness);
      vec3 spec = (D * G * F) / max(4.0 * NdotV * max(NdotL, 0.001), 0.001);
      vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
      lo += (kD * baseLinear / PI + spec) * lightColors[i] * NdotL;
    }

    vec3 ambient = baseLinear * 0.08 * (1.0 - metallic * 0.5);
    if (uMode == 2 && uHasEnvironment == 1) {
      vec3 R = reflect(-V, N);
      vec3 envSpec = pow(texture(uEnvironment, equirectUv(R)).rgb, vec3(2.2)) * exp2(uEnvExposure) * uEnvIntensity;
      vec3 envDiff = pow(texture(uEnvironment, equirectUv(N)).rgb, vec3(2.2)) * exp2(uEnvExposure) * uEnvIntensity;
      vec3 F = fresnelSchlick(NdotV, F0);
      vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
      // Approximate roughness blur fade toward diffuse environment (labeled unprefiltered preview)
      vec3 envReflect = mix(envSpec, envDiff, roughness * 0.85);
      ambient = (kD * baseLinear * envDiff * 0.45) + F * envReflect * (1.0 - roughness * 0.55);
    }

    vec3 color = ambient + lo;
    color = color / (color + vec3(1.0));
    color = pow(max(color, vec3(0.0)), vec3(1.0 / 2.2));
    fragColor = vec4(color, baseSample.a);
  }`;

  function mat4Identity() {
    return new Float32Array([1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1]);
  }

  function mat4Multiply(a, b) {
    const out = new Float32Array(16);
    for (let c = 0; c < 4; c += 1) {
      for (let r = 0; r < 4; r += 1) {
        out[c * 4 + r] =
          a[0 * 4 + r] * b[c * 4 + 0] +
          a[1 * 4 + r] * b[c * 4 + 1] +
          a[2 * 4 + r] * b[c * 4 + 2] +
          a[3 * 4 + r] * b[c * 4 + 3];
      }
    }
    return out;
  }

  function mat4Perspective(fovDeg, aspect, near, far) {
    const f = 1 / Math.tan((fovDeg * Math.PI) / 360);
    const nf = 1 / (near - far);
    const m = new Float32Array(16);
    m[0] = f / Math.max(0.05, aspect);
    m[5] = f;
    m[10] = (far + near) * nf;
    m[11] = -1;
    m[14] = 2 * far * near * nf;
    return m;
  }

  function mat4Ortho(halfHeight, aspect, near, far) {
    const top = halfHeight;
    const bottom = -halfHeight;
    const right = halfHeight * aspect;
    const left = -right;
    const m = new Float32Array(16);
    m[0] = 2 / (right - left);
    m[5] = 2 / (top - bottom);
    m[10] = -2 / (far - near);
    m[12] = -(right + left) / (right - left);
    m[13] = -(top + bottom) / (top - bottom);
    m[14] = -(far + near) / (far - near);
    m[15] = 1;
    return m;
  }

  function mat4LookAt(eye, target, up) {
    let zx = eye[0] - target[0], zy = eye[1] - target[1], zz = eye[2] - target[2];
    let zLen = Math.hypot(zx, zy, zz) || 1;
    zx /= zLen; zy /= zLen; zz /= zLen;

    let xx = up[1] * zz - up[2] * zy;
    let xy = up[2] * zx - up[0] * zz;
    let xz = up[0] * zy - up[1] * zx;
    let xLen = Math.hypot(xx, xy, xz) || 1;
    xx /= xLen; xy /= xLen; xz /= xLen;

    const yx = zy * xz - zz * xy;
    const yy = zz * xx - zx * xz;
    const yz = zx * xy - zy * xx;

    const m = mat4Identity();
    m[0] = xx; m[4] = xy; m[8] = xz;
    m[1] = yx; m[5] = yy; m[9] = yz;
    m[2] = zx; m[6] = zy; m[10] = zz;
    m[12] = -(xx * eye[0] + xy * eye[1] + xz * eye[2]);
    m[13] = -(yx * eye[0] + yy * eye[1] + yz * eye[2]);
    m[14] = -(zx * eye[0] + zy * eye[1] + zz * eye[2]);
    return m;
  }

  function buildSphere(segments, rings) {
    const pos = [], norm = [], tan = [], uv = [], idx = [];
    for (let y = 0; y <= rings; y += 1) {
      const v = y / rings;
      const phi = v * Math.PI;
      for (let x = 0; x <= segments; x += 1) {
        const u = x / segments;
        const theta = u * Math.PI * 2;
        const nx = Math.sin(phi) * Math.cos(theta);
        const ny = Math.cos(phi);
        const nz = Math.sin(phi) * Math.sin(theta);
        pos.push(nx, ny, nz);
        norm.push(nx, ny, nz);
        let tx = -Math.sin(theta), ty = 0, tz = Math.cos(theta);
        const tl = Math.hypot(tx, ty, tz) || 1;
        tan.push(tx / tl, ty / tl, tz / tl);
        uv.push(u, 1 - v);
      }
    }
    for (let y = 0; y < rings; y += 1) {
      for (let x = 0; x < segments; x += 1) {
        const a = y * (segments + 1) + x;
        const b = a + segments + 1;
        // Correct outward-facing winding for the sphere surface.
        idx.push(a, a + 1, b, b, a + 1, b + 1);
      }
    }
    return {
      positions: new Float32Array(pos),
      normals: new Float32Array(norm),
      tangents: new Float32Array(tan),
      uvs: new Float32Array(uv),
      indices: new Uint16Array(idx)
    };
  }

  function buildCube() {
    const faces = [
      { n: [0, 0, 1], t: [1, 0, 0], b: [0, 1, 0] },
      { n: [0, 0, -1], t: [-1, 0, 0], b: [0, 1, 0] },
      { n: [1, 0, 0], t: [0, 0, -1], b: [0, 1, 0] },
      { n: [-1, 0, 0], t: [0, 0, 1], b: [0, 1, 0] },
      { n: [0, 1, 0], t: [1, 0, 0], b: [0, 0, -1] },
      { n: [0, -1, 0], t: [1, 0, 0], b: [0, 0, 1] }
    ];
    const pos = [], norm = [], tan = [], uv = [], idx = [];
    let baseIdx = 0;
    faces.forEach(f => {
      const s = 0.85;
      const corners = [
        [-1, -1, 0, 0],
        [1, -1, 1, 0],
        [1, 1, 1, 1],
        [-1, 1, 0, 1]
      ];
      corners.forEach(c => {
        const px = (f.n[0] + f.t[0] * c[0] + f.b[0] * c[1]) * s;
        const py = (f.n[1] + f.t[1] * c[0] + f.b[1] * c[1]) * s;
        const pz = (f.n[2] + f.t[2] * c[0] + f.b[2] * c[1]) * s;
        pos.push(px, py, pz);
        norm.push(f.n[0], f.n[1], f.n[2]);
        tan.push(f.t[0], f.t[1], f.t[2]);
        uv.push(c[2], c[3]);
      });
      idx.push(baseIdx, baseIdx + 1, baseIdx + 2, baseIdx, baseIdx + 2, baseIdx + 3);
      baseIdx += 4;
    });
    return {
      positions: new Float32Array(pos),
      normals: new Float32Array(norm),
      tangents: new Float32Array(tan),
      uvs: new Float32Array(uv),
      indices: new Uint16Array(idx)
    };
  }

  function buildPlane(subdivisions) {
    const n = subdivisions || 16;
    const pos = [], norm = [], tan = [], uv = [], idx = [];
    const half = 1.15;
    for (let y = 0; y <= n; y += 1) {
      const v = y / n;
      for (let x = 0; x <= n; x += 1) {
        const u = x / n;
        pos.push((u * 2 - 1) * half, (v * 2 - 1) * half, 0);
        norm.push(0, 0, 1);
        tan.push(1, 0, 0);
        uv.push(u, v);
      }
    }
    for (let y = 0; y < n; y += 1) {
      for (let x = 0; x < n; x += 1) {
        const a = y * (n + 1) + x;
        const b = a + n + 1;
        idx.push(a, a + 1, b + 1, a, b + 1, b);
      }
    }
    return {
      positions: new Float32Array(pos),
      normals: new Float32Array(norm),
      tangents: new Float32Array(tan),
      uvs: new Float32Array(uv),
      indices: new Uint16Array(idx)
    };
  }

  function compileShader(gl, type, source) {
    const s = gl.createShader(type);
    gl.shaderSource(s, source);
    gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) {
      const info = gl.getShaderInfoLog(s) || "Shader compile error";
      gl.deleteShader(s);
      throw new Error(info);
    }
    return s;
  }

  class PreviewRenderer {
    constructor(canvas, statusEl, onFallback) {
      this.canvas = canvas;
      this.statusEl = statusEl;
      this.onFallback = onFallback;
      this.gl = null;
      this.program = null;
      this.meshes = {};
      this.textures = {};
      this.uniforms = {};
      this.disposed = false;
      this.contextLost = false;
      this.cachedSources = { matcap: null, env: null, maps: null };
      this.hasMatcap = false;
      this.hasEnvironment = false;

      this.geometry = "sphere";
      this.projection = "perspective";
      this.mode = "studio";
      this.fov = 48;
      this.yaw = 0.35;
      this.pitch = 0.22;
      this.distance = 3.1;
      this.panX = 0;
      this.panY = 0;
      this.uvTilingX = 1;
      this.uvTilingY = 1;
      this.relief = { enabled: true, depthAmount: 0.65, midpoint: 0.5, quality: "medium" };
      this.normalConvention = "opengl";
      this.envExposure = 0;
      this.envRotation = 0;
      this.envIntensity = 1;
      this.lightKeyIntensity = 1.0;

      this.drag = null;
      this.initContext();
      this.bindEvents();
    }

    setStatus(msg) {
      if (this.statusEl) this.statusEl.textContent = msg;
    }

    initContext() {
      const gl = this.canvas.getContext("webgl2", { alpha: true, antialias: true, preserveDrawingBuffer: true });
      if (!gl) {
        this.gl = null;
        this.setStatus("WebGL2 unavailable · 2D map preview remains active");
        if (this.onFallback) this.onFallback(true);
        return false;
      }
      this.gl = gl;
      try {
        this.buildPipeline();
        this.resize();
        this.setStatus("WebGL2 · GGX + POM preview active");
        if (this.onFallback) this.onFallback(false);
        this.draw();
        return true;
      } catch (err) {
        this.setStatus("Shader error: " + String(err.message || err));
        if (this.onFallback) this.onFallback(true);
        return false;
      }
    }

    buildPipeline() {
      const gl = this.gl;
      const prog = gl.createProgram();
      const vs = compileShader(gl, gl.VERTEX_SHADER, vertexSource);
      const fs = compileShader(gl, gl.FRAGMENT_SHADER, fragmentSource);
      gl.attachShader(prog, vs);
      gl.attachShader(prog, fs);
      gl.linkProgram(prog);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
        const msg = gl.getProgramInfoLog(prog) || "Program link error";
        gl.deleteProgram(prog);
        throw new Error(msg);
      }
      this.program = prog;
      const names = [
        "uMvp", "uModel", "uView", "uNormalMatrix",
        "uBaseColor", "uNormalMap", "uHeightMap", "uRoughness", "uMetallic",
        "uMatcap", "uEnvironment", "uMode", "uHasEnvironment", "uHasMatcap", "uCameraPos",
        "uUvTiling", "uReliefDepth", "uReliefMidpoint",
        "uReliefSamplesMin", "uReliefSamplesMax", "uNormalConvention",
        "uEnvExposure", "uEnvRotation", "uEnvIntensity", "uLightKeyIntensity", "uAlphaCutoff"
      ];
      this.uniforms = {};
      names.forEach(n => { this.uniforms[n] = gl.getUniformLocation(prog, n); });

      this.meshes = {
        sphere: this.uploadMesh(buildSphere(56, 36)),
        cube: this.uploadMesh(buildCube()),
        plane: this.uploadMesh(buildPlane(24))
      };

      this.textures = {
        baseColor: this.makeSolidTexture([185, 190, 198, 255]),
        normal: this.makeSolidTexture([128, 128, 255, 255]),
        height: this.makeSolidTexture([128, 128, 128, 255]),
        roughness: this.makeSolidTexture([140, 140, 140, 255]),
        metallic: this.makeSolidTexture([0, 0, 0, 255]),
        matcap: this.buildDefaultMatcap(),
        env: this.makeSolidTexture([72, 92, 118, 255])
      };
      this.hasEnvironment = Boolean(this.cachedSources.env);
      if (this.cachedSources.maps) this.setMaps(this.cachedSources.maps);
      if (this.cachedSources.matcap) this.setMatcap(this.cachedSources.matcap);
      if (this.cachedSources.env) this.setEnvironment(this.cachedSources.env);

      gl.enable(gl.DEPTH_TEST);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
      gl.clearColor(0, 0, 0, 0);
    }

    uploadMesh(data) {
      const gl = this.gl;
      const vao = gl.createVertexArray();
      gl.bindVertexArray(vao);
      const buffers = [];
      function bindAttr(loc, arr, size) {
        const buf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, buf);
        gl.bufferData(gl.ARRAY_BUFFER, arr, gl.STATIC_DRAW);
        gl.enableVertexAttribArray(loc);
        gl.vertexAttribPointer(loc, size, gl.FLOAT, false, 0, 0);
        buffers.push(buf);
      }
      bindAttr(0, data.positions, 3);
      bindAttr(1, data.normals, 3);
      bindAttr(2, data.tangents, 3);
      bindAttr(3, data.uvs, 2);
      const ib = gl.createBuffer();
      gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib);
      gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, data.indices, gl.STATIC_DRAW);
      buffers.push(ib);
      gl.bindVertexArray(null);
      return { vao: vao, buffers: buffers, count: data.indices.length };
    }

    makeSolidTexture(rgba) {
      const gl = this.gl;
      const tex = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.REPEAT);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(rgba));
      gl.bindTexture(gl.TEXTURE_2D, null);
      return tex;
    }

    makeCanvasOrImageTexture(source, clampEdges) {
      const gl = this.gl;
      const tex = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, clampEdges ? gl.CLAMP_TO_EDGE : gl.REPEAT);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, clampEdges ? gl.CLAMP_TO_EDGE : gl.REPEAT);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, source);
      gl.bindTexture(gl.TEXTURE_2D, null);
      return tex;
    }

    buildDefaultMatcap() {
      const c = document.createElement("canvas");
      c.width = c.height = 128;
      const ctx = c.getContext("2d");
      const g = ctx.createRadialGradient(44, 36, 4, 64, 64, 68);
      g.addColorStop(0, "#ffffff");
      g.addColorStop(0.28, "#9ec2dc");
      g.addColorStop(0.62, "#354b68");
      g.addColorStop(0.86, "#9fb4c8");
      g.addColorStop(1, "#141a24");
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, 128, 128);
      return this.makeCanvasOrImageTexture(c, true);
    }

    bindEvents() {
      const canvas = this.canvas;
      this.observe = new ResizeObserver(() => this.resize());
      this.observe.observe(canvas);

      this.onPointerDown = e => {
        const pan = e.shiftKey || e.button === 1 || e.button === 2;
        this.drag = {
          x: e.clientX,
          y: e.clientY,
          yaw: this.yaw,
          pitch: this.pitch,
          panX: this.panX,
          panY: this.panY,
          pan: pan
        };
        canvas.setPointerCapture(e.pointerId);
      };
      this.onPointerMove = e => {
        if (!this.drag) return;
        const dx = e.clientX - this.drag.x;
        const dy = e.clientY - this.drag.y;
        if (this.drag.pan) {
          this.panX = Math.max(-1.6, Math.min(1.6, this.drag.panX - dx * 0.004));
          this.panY = Math.max(-1.6, Math.min(1.6, this.drag.panY + dy * 0.004));
        } else {
          this.yaw = this.drag.yaw + dx * 0.009;
          this.pitch = Math.max(-1.38, Math.min(1.38, this.drag.pitch + dy * 0.009));
        }
        this.draw();
      };
      this.onPointerUp = () => { this.drag = null; };
      this.onWheel = e => {
        e.preventDefault();
        this.distance = Math.max(1.35, Math.min(8.5, this.distance + e.deltaY * 0.0025));
        this.draw();
      };
      this.onContextMenu = e => e.preventDefault();
      this.onContextLost = e => {
        e.preventDefault();
        this.contextLost = true;
        this.setStatus("WebGL2 context lost · waiting to restore");
      };
      this.onContextRestored = () => {
        this.contextLost = false;
        this.initContext();
      };

      canvas.addEventListener("pointerdown", this.onPointerDown);
      canvas.addEventListener("pointermove", this.onPointerMove);
      canvas.addEventListener("pointerup", this.onPointerUp);
      canvas.addEventListener("pointercancel", this.onPointerUp);
      canvas.addEventListener("wheel", this.onWheel, { passive: false });
      canvas.addEventListener("contextmenu", this.onContextMenu);
      canvas.addEventListener("webglcontextlost", this.onContextLost);
      canvas.addEventListener("webglcontextrestored", this.onContextRestored);
    }

    resize() {
      if (!this.gl || this.contextLost) return;
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const w = Math.max(1, Math.floor(this.canvas.clientWidth * dpr));
      const h = Math.max(1, Math.floor(this.canvas.clientHeight * dpr));
      if (this.canvas.width !== w || this.canvas.height !== h) {
        this.canvas.width = w;
        this.canvas.height = h;
      }
      this.draw();
    }

    setMaps(canvases) {
      this.cachedSources.maps = canvases;
      if (!this.gl || this.contextLost) return;
      ["baseColor", "normal", "height", "roughness", "metallic"].forEach(k => {
        if (canvases && canvases[k]) {
          const next = this.makeCanvasOrImageTexture(canvases[k], false);
          if (this.textures[k]) this.gl.deleteTexture(this.textures[k]);
          this.textures[k] = next;
        }
      });
      this.draw();
    }

    setGeometry(geo) {
      this.geometry = ["sphere", "cube", "plane"].includes(geo) ? geo : "sphere";
      this.draw();
    }
    setProjection(proj) {
      this.projection = proj === "orthographic" ? "orthographic" : "perspective";
      this.draw();
    }
    setPreviewMode(mode) {
      this.mode = ["studio", "matcap", "hdri"].includes(mode) ? mode : "studio";
      if (this.mode === "matcap" && !this.hasMatcap) this.setStatus("No custom MatCap loaded · using Studio 3-point lighting fallback");
      else if (this.mode === "hdri" && !this.hasEnvironment) this.setStatus("No HDRI loaded · using Studio 3-point lighting fallback");
      else if (this.mode === "studio") this.setStatus("Studio 3-point lighting active");
      this.draw();
    }
    setFov(fov) {
      this.fov = Math.max(20, Math.min(85, Number(fov) || 48));
      this.draw();
    }
    setTiling(tx, ty) {
      this.uvTilingX = Math.max(1, Math.min(8, Number(tx) || 1));
      this.uvTilingY = Math.max(1, Math.min(8, Number(ty) || 1));
      this.draw();
    }
    setNormalConvention(conv) {
      this.normalConvention = conv === "directx" ? "directx" : "opengl";
      this.draw();
    }
    setRelief(settings) {
      this.relief = Object.assign({}, this.relief, settings || {});
      this.draw();
    }
    setEnvironmentSettings(env) {
      if (!env) return;
      if (Number.isFinite(env.exposure)) this.envExposure = env.exposure;
      if (Number.isFinite(env.rotation)) this.envRotation = env.rotation;
      if (Number.isFinite(env.intensity)) this.envIntensity = env.intensity;
      if (Number.isFinite(env.lightKeyIntensity)) this.lightKeyIntensity = env.lightKeyIntensity;
      this.draw();
    }
    setMatcap(image) {
      this.cachedSources.matcap = image;
      this.hasMatcap = Boolean(image);
      if (!this.gl || this.contextLost) return;
      const next = this.makeCanvasOrImageTexture(image, true);
      if (this.textures.matcap) this.gl.deleteTexture(this.textures.matcap);
      this.textures.matcap = next;
      this.draw();
    }
    setEnvironment(image) {
      this.cachedSources.env = image;
      this.hasEnvironment = Boolean(image);
      this.hasEnvironment = true;
      if (!this.gl || this.contextLost) return;
      const next = this.makeCanvasOrImageTexture(image, false);
      if (this.textures.env) this.gl.deleteTexture(this.textures.env);
      this.textures.env = next;
      this.draw();
    }
    resetCamera() {
      this.yaw = this.geometry === "plane" ? 0.45 : 0.35;
      this.pitch = this.geometry === "plane" ? 0.35 : 0.22;
      this.distance = 3.1;
      this.panX = 0;
      this.panY = 0;
      this.draw();
    }

    draw() {
      if (!this.gl || this.disposed || this.contextLost || !this.program) return;
      const gl = this.gl;
      const w = this.canvas.width;
      const h = Math.max(1, this.canvas.height);
      const aspect = w / h;

      gl.viewport(0, 0, w, h);
      gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.useProgram(this.program);

      const cp = Math.cos(this.pitch), sp = Math.sin(this.pitch);
      const cy = Math.cos(this.yaw), sy = Math.sin(this.yaw);
      const camPos = [
        this.panX + this.distance * cp * sy,
        this.panY + this.distance * sp,
        this.distance * cp * cy
      ];
      const target = [this.panX, this.panY, 0];
      const view = mat4LookAt(camPos, target, [0, 1, 0]);
      const model = mat4Identity();
      const proj = this.projection === "orthographic"
        ? mat4Ortho(this.distance * 0.42, aspect, 0.1, 60)
        : mat4Perspective(this.fov, aspect, 0.1, 60);
      const mvp = mat4Multiply(proj, mat4Multiply(view, model));
      const normalMat = new Float32Array([1,0,0, 0,1,0, 0,0,1]);

      gl.uniformMatrix4fv(this.uniforms.uMvp, false, mvp);
      gl.uniformMatrix4fv(this.uniforms.uModel, false, model);
      gl.uniformMatrix4fv(this.uniforms.uView, false, view);
      gl.uniformMatrix3fv(this.uniforms.uNormalMatrix, false, normalMat);
      gl.uniform3f(this.uniforms.uCameraPos, camPos[0], camPos[1], camPos[2]);
      gl.uniform2f(this.uniforms.uUvTiling, this.uvTilingX, this.uvTilingY);

      const rDepth = (!this.relief.enabled || this.relief.depthAmount <= 0.001)
        ? 0
        : Math.max(0, Math.min(0.22, this.relief.depthAmount * 0.1));
      const q = this.relief.quality || "medium";
      const minS = q === "low" ? 6 : q === "high" ? 16 : 10;
      const maxS = q === "low" ? 12 : q === "high" ? 32 : 20;

      gl.uniform1f(this.uniforms.uReliefDepth, rDepth);
      gl.uniform1f(this.uniforms.uReliefMidpoint, Math.max(0.1, Math.min(0.9, Number(this.relief.midpoint ?? 0.5))));
      gl.uniform1i(this.uniforms.uReliefSamplesMin, rDepth > 0 ? minS : 0);
      gl.uniform1i(this.uniforms.uReliefSamplesMax, rDepth > 0 ? maxS : 0);
      gl.uniform1i(this.uniforms.uNormalConvention, this.normalConvention === "directx" ? 1 : 0);
      gl.uniform1i(this.uniforms.uMode, this.mode === "matcap" ? 1 : this.mode === "hdri" ? 2 : 0);
      gl.uniform1i(this.uniforms.uHasEnvironment, this.hasEnvironment ? 1 : 0);
      gl.uniform1i(this.uniforms.uHasMatcap, this.hasMatcap ? 1 : 0);
      gl.uniform1f(this.uniforms.uEnvExposure, this.envExposure);
      gl.uniform1f(this.uniforms.uEnvRotation, (this.envRotation * Math.PI) / 180);
      gl.uniform1f(this.uniforms.uEnvIntensity, this.envIntensity);
      gl.uniform1f(this.uniforms.uLightKeyIntensity, this.lightKeyIntensity);
      gl.uniform1f(this.uniforms.uAlphaCutoff, 0.02);

      const texSlots = [
        ["baseColor", "uBaseColor"],
        ["normal", "uNormalMap"],
        ["height", "uHeightMap"],
        ["roughness", "uRoughness"],
        ["metallic", "uMetallic"],
        ["matcap", "uMatcap"],
        ["env", "uEnvironment"]
      ];
      texSlots.forEach((pair, slot) => {
        gl.activeTexture(gl.TEXTURE0 + slot);
        gl.bindTexture(gl.TEXTURE_2D, this.textures[pair[0]]);
        gl.uniform1i(this.uniforms[pair[1]], slot);
      });

      const activeMesh = this.meshes[this.geometry] || this.meshes.sphere;
      if (this.geometry === "plane") gl.disable(gl.CULL_FACE);
      else gl.enable(gl.CULL_FACE);
      gl.bindVertexArray(activeMesh.vao);
      gl.drawElements(gl.TRIANGLES, activeMesh.count, gl.UNSIGNED_SHORT, 0);
      gl.bindVertexArray(null);
    }

    dispose() {
      this.disposed = true;
      if (this.observe) this.observe.disconnect();
      const c = this.canvas;
      if (c) {
        c.removeEventListener("pointerdown", this.onPointerDown);
        c.removeEventListener("pointermove", this.onPointerMove);
        c.removeEventListener("pointerup", this.onPointerUp);
        c.removeEventListener("pointercancel", this.onPointerUp);
        c.removeEventListener("wheel", this.onWheel);
        c.removeEventListener("contextmenu", this.onContextMenu);
        c.removeEventListener("webglcontextlost", this.onContextLost);
        c.removeEventListener("webglcontextrestored", this.onContextRestored);
      }
      if (this.gl) {
        Object.values(this.textures).forEach(t => t && this.gl.deleteTexture(t));
        Object.values(this.meshes).forEach(m => {
          if (!m) return;
          m.buffers.forEach(b => this.gl.deleteBuffer(b));
          this.gl.deleteVertexArray(m.vao);
        });
        if (this.program) this.gl.deleteProgram(this.program);
      }
      this.textures = {};
      this.meshes = {};
      this.program = null;
    }
  }

  root.createPreviewRenderer = (canvas, status, onFallback) => new PreviewRenderer(canvas, status, onFallback);
})(typeof window !== "undefined" ? window : globalThis);
