(() => {
  "use strict";
  const canvas = document.getElementById("preview");
  const status = document.getElementById("status");
  let gl = null, program = null;
  let baseTex = null, heightTex = null, normalTex = null, roughnessTex = null, metallicTex = null;
  let matcapTex = null, hdriTex = null;
  let hasMatcap = false, hasHdri = false, hdriMaxMip = 0;
  let mode = "studio", geometry = "sphere", projection = "perspective";
  let yaw = 0.35, pitch = 0.2, distance = 3.1, fov = 50, uvTiling = 1;
  let reliefEnabled = true, reliefDepth = 0.65, reliefMidpoint = 0.5, reliefQuality = "medium";
  let envRotationDeg = 0, envExposure = 1.0, envIntensity = 1.0;
  let clearColorRgb = [0.07, 0.09, 0.12];

  const vsrc = `#version 300 es
  precision highp float;
  layout(location=0) in vec3 position;
  layout(location=1) in vec3 normal;
  layout(location=2) in vec3 tangent;
  layout(location=3) in vec2 uv;
  uniform mat4 mvp;
  uniform mat4 model;
  uniform mat4 view;
  out vec2 vUv;
  out vec3 vNormal;
  out vec3 vTangent;
  out vec3 vBitangent;
  out vec3 vWorldPos;
  out vec3 vViewNormal;
  void main() {
    vec4 wp = model * vec4(position, 1.0);
    vWorldPos = wp.xyz;
    vec3 N = normalize(mat3(model) * normal);
    vec3 T = normalize(mat3(model) * tangent);
    T = normalize(T - dot(T, N) * N);
    vNormal = N;
    vTangent = T;
    vBitangent = cross(N, T);
    vViewNormal = normalize(mat3(view) * N);
    vUv = uv;
    gl_Position = mvp * vec4(position, 1.0);
  }`;

  const fsrc = `#version 300 es
  precision highp float;
  in vec2 vUv;
  in vec3 vNormal;
  in vec3 vTangent;
  in vec3 vBitangent;
  in vec3 vWorldPos;
  in vec3 vViewNormal;
  uniform sampler2D baseTex;
  uniform sampler2D heightTex;
  uniform sampler2D normalTex;
  uniform sampler2D roughnessTex;
  uniform sampler2D metallicTex;
  uniform sampler2D matcapTex;
  uniform sampler2D hdriTex;
  uniform int mode;
  uniform int hasMatcap;
  uniform int hasHdri;
  uniform float hdriMaxMip;
  uniform float envRotationRad;
  uniform float envExposure;
  uniform float envIntensity;
  uniform vec3 cameraPos;
  uniform float uvTiling;
  uniform float reliefDepth;
  uniform float reliefMidpoint;
  uniform int reliefMinSamples;
  uniform int reliefMaxSamples;
  out vec4 outColor;

  vec2 wrapUv(vec2 uv) { return fract(uv); }

  vec2 parallaxOcclusionMap(vec2 uv, vec3 viewTangent) {
    if (reliefDepth <= 0.0005) return uv;
    float ndotv = clamp(abs(viewTangent.z), 0.08, 1.0);
    float layers = mix(float(reliefMaxSamples), float(reliefMinSamples), ndotv);
    float stepDepth = 1.0 / max(layers, 1.0);
    float currDepth = 0.0;
    vec2 P = (viewTangent.xy / max(viewTangent.z, 0.22)) * reliefDepth;
    vec2 delta = P / layers;
    vec2 tc = uv + P * (reliefMidpoint - 0.5) * 0.35;
    float hVal = clamp(1.0 - texture(heightTex, wrapUv(tc)).r, 0.0, 1.0);
    for (int i = 0; i < 40; i++) {
      if (float(i) >= layers || currDepth >= hVal) break;
      tc -= delta;
      hVal = clamp(1.0 - texture(heightTex, wrapUv(tc)).r, 0.0, 1.0);
      currDepth += stepDepth;
    }
    vec2 prevTc = tc + delta;
    float afterD = hVal - currDepth;
    float beforeD = clamp(1.0 - texture(heightTex, wrapUv(prevTc)).r, 0.0, 1.0) - (currDepth - stepDepth);
    float denom = afterD - beforeD;
    float weight = abs(denom) > 1e-5 ? clamp(afterD / denom, 0.0, 1.0) : 0.5;
    return mix(tc, prevTc, weight);
  }

  vec3 rotateY(vec3 v, float rad) {
    float c = cos(rad);
    float s = sin(rad);
    return vec3(c * v.x + s * v.z, v.y, -s * v.x + c * v.z);
  }

  vec2 envUv(vec3 d) {
    return vec2(atan(d.z, d.x) / 6.2831853 + 0.5, asin(clamp(d.y, -1.0, 1.0)) / 3.14159265 + 0.5);
  }

  vec3 acesToneMap(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), vec3(0.0), vec3(1.0));
  }

  vec3 evaluateStudioDirect(vec3 N, vec3 V, vec3 base, float roughness, float metallic) {
    vec3 L1 = normalize(vec3(-0.45, 0.72, 0.9));
    vec3 L2 = normalize(vec3(0.85, 0.25, -0.45));
    vec3 L3 = normalize(vec3(0.0, -0.6, 0.75));
    vec3 lights[3] = vec3[3](L1, L2, L3);
    vec3 rads[3] = vec3[3](
      vec3(3.0, 2.85, 2.65),
      vec3(1.15, 1.28, 1.45),
      vec3(0.55, 0.62, 0.72)
    );

    float nDotV = max(dot(N, V), 0.001);
    float alpha = roughness * roughness;
    float alpha2 = alpha * alpha;
    float k = (roughness + 1.0);
    k = (k * k) * 0.125;
    float Gv = nDotV / (nDotV * (1.0 - k) + k);
    vec3 F0 = mix(vec3(0.04), base, metallic);
    vec3 sum = vec3(0.0);

    for (int i = 0; i < 3; i++) {
      vec3 L = lights[i];
      vec3 H = normalize(V + L);
      float nDotL = max(dot(N, L), 0.0);
      float nDotH = max(dot(N, H), 0.0);
      float vDotH = max(dot(V, H), 0.0);
      float denom = nDotH * nDotH * (alpha2 - 1.0) + 1.0;
      float D = alpha2 / max(3.14159265 * denom * denom, 0.0001);
      float Gl = nDotL / (nDotL * (1.0 - k) + k);
      vec3 F = F0 + (1.0 - F0) * pow(1.0 - vDotH, 5.0);
      vec3 spec = (D * Gv * Gl * F) / max(4.0 * nDotV * nDotL, 0.001);
      vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
      sum += (kD * base / 3.14159265 + spec) * rads[i] * nDotL;
    }
    vec3 ambient = base * (0.12 + 0.08 * (1.0 - roughness)) * (1.0 - metallic);
    return ambient + sum;
  }

  void main() {
    vec3 gN = normalize(vNormal);
    mat3 TBN = mat3(normalize(vTangent), normalize(vBitangent), gN);
    vec3 V = normalize(cameraPos - vWorldPos);
    vec3 viewTan = normalize(transpose(TBN) * V);
    vec2 uv = wrapUv(parallaxOcclusionMap(vUv * uvTiling, viewTan));

    vec4 baseSample = texture(baseTex, uv);
    vec3 base = pow(baseSample.rgb, vec3(2.2));
    vec3 mapN = texture(normalTex, uv).xyz * 2.0 - 1.0;
    vec3 N = normalize(TBN * mapN);
    float roughness = clamp(texture(roughnessTex, uv).r, 0.045, 1.0);
    float metallic = clamp(texture(metallicTex, uv).r, 0.0, 1.0);

    vec3 color;
    if (mode == 1 && hasMatcap == 1) {
      vec3 vN = normalize(vViewNormal + (N - gN) * 0.72);
      vec2 mUv = clamp(vN.xy * 0.48 + 0.5, vec2(0.002), vec2(0.998));
      vec3 matcapLinear = pow(texture(matcapTex, mUv).rgb, vec3(2.2));
      vec3 tintedMatcap = mix(matcapLinear * base * 1.45, matcapLinear, 0.35 + 0.55 * metallic);
      color = tintedMatcap * envExposure * envIntensity;
    } else if (mode == 2 && hasHdri == 1) {
      vec3 rotN = rotateY(N, envRotationRad);
      vec3 R = reflect(-V, N);
      vec3 rotR = rotateY(R, envRotationRad);
      float nDotV = max(dot(N, V), 0.001);

      vec3 diffuseEnv = pow(textureLod(hdriTex, envUv(rotN), hdriMaxMip).rgb, vec3(2.2));
      float specLod = roughness * roughness * hdriMaxMip;
      vec3 specEnv = pow(textureLod(hdriTex, envUv(rotR), specLod).rgb, vec3(2.2));

      vec3 F0 = mix(vec3(0.04), base, metallic);
      vec3 F = F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(1.0 - nDotV, 5.0);
      vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
      float specAtten = 1.0 - 0.35 * roughness;
      vec3 ibl = (kD * base * diffuseEnv + specEnv * F * specAtten) * envExposure * envIntensity;
      vec3 keyFill = evaluateStudioDirect(N, V, base, roughness, metallic) * 0.18;
      color = ibl + keyFill;
    } else {
      color = evaluateStudioDirect(N, V, base, roughness, metallic) * envExposure;
    }

    vec3 mapped = acesToneMap(max(color, vec3(0.0)));
    outColor = vec4(pow(mapped, vec3(1.0 / 2.2)), baseSample.a);
  }`;

  function shader(type, source) {
    const s = gl.createShader(type); gl.shaderSource(s, source); gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s) || "Shader compile failed");
    return s;
  }
  function matIdentity() { return new Float32Array([1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]); }
  function multiply(a, b) {
    const o = new Float32Array(16);
    for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++)
      o[c*4+r] = a[r]*b[c*4] + a[4+r]*b[c*4+1] + a[8+r]*b[c*4+2] + a[12+r]*b[c*4+3];
    return o;
  }
  function perspective(degrees, aspect) {
    const f = 1 / Math.tan(degrees * Math.PI / 360), m = new Float32Array(16);
    m[0] = f / Math.max(0.05, aspect); m[5] = f; m[10] = -1.003; m[11] = -1; m[14] = -0.2003;
    return m;
  }
  function ortho(halfH, aspect) {
    const t = halfH, r = halfH * aspect, m = new Float32Array(16);
    m[0] = 1 / r; m[5] = 1 / t; m[10] = -2 / 49.9; m[14] = -50.1 / 49.9; m[15] = 1;
    return m;
  }
  function lookAt(eye, target) {
    let zx = eye[0]-target[0], zy = eye[1]-target[1], zz = eye[2]-target[2];
    const zl = Math.hypot(zx, zy, zz) || 1; zx /= zl; zy /= zl; zz /= zl;
    let xx = zz, xy = 0, xz = -zx; const xl = Math.hypot(xx, xy, xz) || 1; xx /= xl; xz /= xl;
    const yx = zy*xz - zz*xy, yy = zz*xx - zx*xz, yz = zx*xy - zy*xx;
    const m = matIdentity();
    m[0]=xx; m[4]=xy; m[8]=xz; m[1]=yx; m[5]=yy; m[9]=yz; m[2]=zx; m[6]=zy; m[10]=zz;
    m[12]=-(xx*eye[0]+xy*eye[1]+xz*eye[2]); m[13]=-(yx*eye[0]+yy*eye[1]+yz*eye[2]); m[14]=-(zx*eye[0]+zy*eye[1]+zz*eye[2]);
    return m;
  }
  function uploadMesh(data) {
    const vao = gl.createVertexArray(); gl.bindVertexArray(vao);
    const bind = (loc, arr, sz) => { const b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, arr, gl.STATIC_DRAW); gl.enableVertexAttribArray(loc); gl.vertexAttribPointer(loc, sz, gl.FLOAT, false, 0, 0); };
    bind(0, data.p, 3); bind(1, data.n, 3); bind(2, data.t, 3); bind(3, data.uv, 2);
    const ib = gl.createBuffer(); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, data.idx, gl.STATIC_DRAW);
    gl.bindVertexArray(null);
    return { vao, count: data.idx.length };
  }
  function buildSphere(seg = 48, rings = 32) {
    const p=[], n=[], t=[], uv=[], idx=[];
    for (let y=0; y<=rings; y++) { const v=y/rings, phi=v*Math.PI; for (let x=0; x<=seg; x++) { const u=x/seg, th=u*Math.PI*2; const nx=Math.sin(phi)*Math.cos(th), ny=Math.cos(phi), nz=Math.sin(phi)*Math.sin(th); p.push(nx,ny,nz); n.push(nx,ny,nz); const tx=-Math.sin(th), tz=Math.cos(th), tl=Math.hypot(tx,tz)||1; t.push(tx/tl,0,tz/tl); uv.push(u,1-v); } }
    for (let y=0; y<rings; y++) for (let x=0; x<seg; x++) { const a=y*(seg+1)+x, b=a+seg+1; idx.push(a,b,a+1,b,b+1,a+1); }
    return uploadMesh({ p:new Float32Array(p), n:new Float32Array(n), t:new Float32Array(t), uv:new Float32Array(uv), idx:new Uint16Array(idx) });
  }
  function buildCube() {
    const faces=[{n:[0,0,1],t:[1,0,0],b:[0,1,0]},{n:[0,0,-1],t:[-1,0,0],b:[0,1,0]},{n:[1,0,0],t:[0,0,-1],b:[0,1,0]},{n:[-1,0,0],t:[0,0,1],b:[0,1,0]},{n:[0,1,0],t:[1,0,0],b:[0,0,-1]},{n:[0,-1,0],t:[1,0,0],b:[0,0,1]}];
    const p=[], n=[], t=[], uv=[], idx=[]; let k=0;
    faces.forEach(f => { [[-1,-1,0,0],[1,-1,1,0],[1,1,1,1],[-1,1,0,1]].forEach(c => {
      p.push((f.n[0]+f.t[0]*c[0]+f.b[0]*c[1])*0.85, (f.n[1]+f.t[1]*c[0]+f.b[1]*c[1])*0.85, (f.n[2]+f.t[2]*c[0]+f.b[2]*c[1])*0.85);
      n.push(...f.n); t.push(...f.t); uv.push(c[2], c[3]);
    }); idx.push(k,k+1,k+2,k,k+2,k+3); k+=4; });
    return uploadMesh({ p:new Float32Array(p), n:new Float32Array(n), t:new Float32Array(t), uv:new Float32Array(uv), idx:new Uint16Array(idx) });
  }
  function buildPlane(sub = 16) {
    const p=[], n=[], t=[], uv=[], idx=[];
    for (let y=0; y<=sub; y++) for (let x=0; x<=sub; x++) { const u=x/sub, v=y/sub; p.push((u*2-1)*1.15,(v*2-1)*1.15,0); n.push(0,0,1); t.push(1,0,0); uv.push(u,v); }
    for (let y=0; y<sub; y++) for (let x=0; x<sub; x++) { const a=y*(sub+1)+x, b=a+sub+1; idx.push(a,a+1,b+1,a,b+1,b); }
    return uploadMesh({ p:new Float32Array(p), n:new Float32Array(n), t:new Float32Array(t), uv:new Float32Array(uv), idx:new Uint16Array(idx) });
  }
  function makeSolidTex(rgba) {
    const tex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.REPEAT);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(rgba));
    return tex;
  }
  function deriveHeightAndNormalFromImage(img) {
    const size = 256, c = document.createElement("canvas"); c.width = c.height = size;
    const ctx = c.getContext("2d"); ctx.drawImage(img, 0, 0, size, size);
    const id = ctx.getImageData(0, 0, size, size), d = id.data;
    const hOut = new Uint8ClampedArray(d.length), nOut = new Uint8ClampedArray(d.length);
    const lum = new Float32Array(size * size);
    for (let i = 0; i < size * size; i++) { const p = i*4; lum[i] = (0.2126*d[p] + 0.7152*d[p+1] + 0.0722*d[p+2]) / 255; const v = Math.round(lum[i]*255); hOut[p]=hOut[p+1]=hOut[p+2]=v; hOut[p+3]=255; }
    for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
      const xm = (x-1+size)%size, xp = (x+1)%size, ym = (y-1+size)%size, yp = (y+1)%size;
      const dx = (lum[y*size+xp] - lum[y*size+xm]) * 2.4, dy = (lum[yp*size+x] - lum[ym*size+x]) * 2.4;
      let nx = -dx, ny = -dy, nz = 1, l = Math.hypot(nx, ny, nz) || 1;
      const p = (y*size+x)*4; nOut[p]=((nx/l)*0.5+0.5)*255; nOut[p+1]=((ny/l)*0.5+0.5)*255; nOut[p+2]=((nz/l)*0.5+0.5)*255; nOut[p+3]=255;
    }
    const upload = arr => { const t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t); gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.REPEAT); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, new ImageData(arr, size, size)); return t; };
    if (heightTex) gl.deleteTexture(heightTex); heightTex = upload(hOut);
    if (normalTex) gl.deleteTexture(normalTex); normalTex = upload(nOut);
  }
  function setImage(source) {
    const image = new Image();
    image.onload = () => {
      if (!gl) return;
      if (baseTex) gl.deleteTexture(baseTex);
      baseTex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, baseTex);
      gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.REPEAT);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, image);
      deriveHeightAndNormalFromImage(image);
      draw();
      window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "Ready · PBR + POM preview active" });
    };
    image.onerror = () => window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "Preview image decode failed" });
    image.src = source;
  }
  function uploadImageTexture(image, wrapMode = gl.REPEAT) {
    const tex = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, wrapMode);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, wrapMode);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, image);
    gl.generateMipmap(gl.TEXTURE_2D);
    return tex;
  }

  function decodeLinearFloatBuffer(img, w, h) {
    const c = document.createElement("canvas");
    c.width = w;
    c.height = h;
    const ctx = c.getContext("2d");
    ctx.drawImage(img, 0, 0, w, h);
    const pixels = ctx.getImageData(0, 0, w, h).data;
    const lin = new Float32Array(w * h * 3);
    for (let i = 0; i < w * h; i++) {
      const p = i * 4;
      const o = i * 3;
      lin[o] = Math.pow(pixels[p] / 255, 2.2);
      lin[o + 1] = Math.pow(pixels[p + 1] / 255, 2.2);
      lin[o + 2] = Math.pow(pixels[p + 2] / 255, 2.2);
    }
    return lin;
  }

  function downsampleLinear(src, sw, sh, dw, dh) {
    const dst = new Float32Array(dw * dh * 3);
    for (let y = 0; y < dh; y++) {
      const sy = Math.min(sh - 1, Math.floor((y + 0.5) * sh / dh));
      for (let x = 0; x < dw; x++) {
        const sx = Math.min(sw - 1, Math.floor((x + 0.5) * sw / dw));
        const sp = (sy * sw + sx) * 3;
        const dp = (y * dw + x) * 3;
        dst[dp] = src[sp];
        dst[dp + 1] = src[sp + 1];
        dst[dp + 2] = src[sp + 2];
      }
    }
    return dst;
  }

  function convolveEquirectangularLevel(src, w, h, radius) {
    if (radius <= 0) return src;
    const tmp = new Float32Array(src.length);
    const dst = new Float32Array(src.length);
    const denomX = radius * 2 + 1;
    for (let y = 0; y < h; y++) {
      const lat = ((y + 0.5) / h - 0.5) * Math.PI;
      const latScale = Math.min(3.5, 1.0 / Math.max(0.28, Math.cos(lat)));
      const rx = Math.max(1, Math.round(radius * latScale));
      const count = rx * 2 + 1;
      for (let x = 0; x < w; x++) {
        let r = 0, g = 0, b = 0;
        for (let k = -rx; k <= rx; k++) {
          const sx = ((x + k) % w + w) % w;
          const p = (y * w + sx) * 3;
          r += src[p]; g += src[p + 1]; b += src[p + 2];
        }
        const op = (y * w + x) * 3;
        tmp[op] = r / count; tmp[op + 1] = g / count; tmp[op + 2] = b / count;
      }
    }
    for (let y = 0; y < h; y++) {
      for (let x = 0; x < w; x++) {
        let r = 0, g = 0, b = 0;
        for (let k = -radius; k <= radius; k++) {
          const sy = Math.max(0, Math.min(h - 1, y + k));
          const p = (sy * w + x) * 3;
          r += tmp[p]; g += tmp[p + 1]; b += tmp[p + 2];
        }
        const op = (y * w + x) * 3;
        dst[op] = r / denomX; dst[op + 1] = g / denomX; dst[op + 2] = b / denomX;
      }
    }
    return dst;
  }

  function linearToSrgbBytes(lin, w, h) {
    const out = new Uint8Array(w * h * 4);
    for (let i = 0; i < w * h; i++) {
      const sp = i * 3;
      const dp = i * 4;
      out[dp] = Math.max(0, Math.min(255, Math.round(Math.pow(Math.max(0, lin[sp]), 1 / 2.2) * 255)));
      out[dp + 1] = Math.max(0, Math.min(255, Math.round(Math.pow(Math.max(0, lin[sp + 1]), 1 / 2.2) * 255)));
      out[dp + 2] = Math.max(0, Math.min(255, Math.round(Math.pow(Math.max(0, lin[sp + 2]), 1 / 2.2) * 255)));
      out[dp + 3] = 255;
    }
    return out;
  }

  function uploadPrefilteredHdriTexture(img) {
    const baseW = 512, baseH = 256;
    const baseLinear = decodeLinearFloatBuffer(img, baseW, baseH);
    const tex = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);

    const maxLevel = 8; // 512x256 down to 2x1
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAX_LEVEL, maxLevel);
    let current = baseLinear;
    let w = baseW, h = baseH;
    for (let level = 0; level <= maxLevel; level++) {
      const convolved = level === 0 ? current : convolveEquirectangularLevel(current, w, h, Math.min(6, level + 1));
      const rgba = linearToSrgbBytes(convolved, w, h);
      gl.texImage2D(gl.TEXTURE_2D, level, gl.RGBA, w, h, 0, gl.RGBA, gl.UNSIGNED_BYTE, rgba);
      if (level < maxLevel) {
        const nw = Math.max(1, w >> 1);
        const nh = Math.max(1, h >> 1);
        current = downsampleLinear(convolved, w, h, nw, nh);
        w = nw;
        h = nh;
      }
    }
    return { tex, maxMip: maxLevel };
  }

  async function loadAssetImage(dataUrl, label) {
    return new Promise((resolve, reject) => {
      const image = new Image();
      image.onload = () => resolve(image);
      image.onerror = () => reject(new Error("Could not decode " + label + " texture."));
      image.src = dataUrl;
    });
  }

  async function applyEnvironmentMessage(msg) {
    if (!gl) return;
    if (Number.isFinite(msg.envRotationDeg)) envRotationDeg = msg.envRotationDeg;
    if (Number.isFinite(msg.envExposure)) envExposure = Math.max(0.25, Math.min(3.0, msg.envExposure));
    if (Number.isFinite(msg.envIntensity)) envIntensity = Math.max(0.0, Math.min(2.5, msg.envIntensity));
    if (["studio", "matcap", "hdri"].includes(msg.mode)) mode = msg.mode;

    if (msg.clearMatCap === true) {
      if (matcapTex) gl.deleteTexture(matcapTex);
      matcapTex = makeSolidTex([128, 128, 128, 255]);
      hasMatcap = false;
    }
    if (msg.clearHdri === true) {
      if (hdriTex) gl.deleteTexture(hdriTex);
      hdriTex = makeSolidTex([128, 128, 128, 255]);
      hasHdri = false;
      hdriMaxMip = 0;
    }

    const token = (applyEnvironmentMessage.token || 0) + 1;
    applyEnvironmentMessage.token = token;

    try {
      if (typeof msg.matCapDataUrl === "string" && msg.matCapDataUrl.length < 48 * 1024 * 1024) {
        const img = await loadAssetImage(msg.matCapDataUrl, "MatCap");
        if (token !== applyEnvironmentMessage.token || !gl) return;
        const tex = uploadImageTexture(img, gl.CLAMP_TO_EDGE);
        if (matcapTex) gl.deleteTexture(matcapTex);
        matcapTex = tex;
        hasMatcap = true;
      }
      if (typeof msg.hdriDataUrl === "string" && msg.hdriDataUrl.length < 48 * 1024 * 1024) {
        const img = await loadAssetImage(msg.hdriDataUrl, "HDRI");
        if (token !== applyEnvironmentMessage.token || !gl) return;
        const built = uploadPrefilteredHdriTexture(img);
        if (hdriTex) gl.deleteTexture(hdriTex);
        hdriTex = built.tex;
        hdriMaxMip = built.maxMip;
        hasHdri = true;
      }
      draw();
      window.chrome?.webview?.postMessage({
        version: 1,
        type: "status",
        message: hasHdri && mode === "hdri"
          ? "Ready · roughness-prefiltered HDRI active"
          : (hasMatcap && mode === "matcap" ? "Ready · MatCap asset active" : "Ready · environment updated")
      });
    } catch (err) {
      window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "Environment load failed: " + String(err.message || err) });
    }
  }

  async function setGeneratedMaps(msg) {
    const entries = [
      ["baseColor", msg.baseColorDataUrl],
      ["normal", msg.normalDataUrl],
      ["height", msg.heightDataUrl],
      ["roughness", msg.roughnessDataUrl],
      ["metallic", msg.metallicDataUrl]
    ];
    if (entries.some(pair => typeof pair[1] !== "string" || pair[1].length > 32 * 1024 * 1024)) {
      window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "PBR map payload rejected (missing channel or size limit)." });
      return;
    }
    const token = (setGeneratedMaps.token || 0) + 1;
    setGeneratedMaps.token = token;
    try {
      const loaded = await Promise.all(entries.map(([name, src]) => new Promise((resolve, reject) => {
        const image = new Image();
        image.onload = () => resolve([name, image]);
        image.onerror = () => reject(new Error("Could not decode " + name + " map."));
        image.src = src;
      })));
      if (token !== setGeneratedMaps.token || !gl) return;
      const next = Object.fromEntries(loaded.map(([name, image]) => [name, uploadImageTexture(image)]));
      [baseTex, normalTex, heightTex, roughnessTex, metallicTex].forEach(texture => {
        if (texture) gl.deleteTexture(texture);
      });
      baseTex = next.baseColor; normalTex = next.normal; heightTex = next.height;
      roughnessTex = next.roughness; metallicTex = next.metallic;
      draw();
      window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "Ready · all 5 generated PBR maps active (GGX + POM)" });
    } catch (err) {
      window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "PBR map upload failed: " + String(err.message || err) });
    }
  }

  function applyThemeMessage(msg) {
    if (typeof msg.viewportBgHex === "string" && /^#[0-9a-fA-F]{6}$/.test(msg.viewportBgHex)) {
      const r = parseInt(msg.viewportBgHex.slice(1, 3), 16) / 255;
      const g = parseInt(msg.viewportBgHex.slice(3, 5), 16) / 255;
      const b = parseInt(msg.viewportBgHex.slice(5, 7), 16) / 255;
      clearColorRgb = [r, g, b];
      document.body.style.backgroundColor = msg.viewportBgHex;
    }
    if (typeof msg.textHex === "string" && /^#[0-9a-fA-F]{6}$/.test(msg.textHex) && status) {
      status.style.color = msg.textHex;
    }
    draw();
  }

  let meshes = {};
  function draw() {
    if (!gl || !program) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 2), w = Math.max(1, Math.floor(canvas.clientWidth * dpr)), h = Math.max(1, Math.floor(canvas.clientHeight * dpr));
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    gl.viewport(0, 0, w, h);
    gl.clearColor(clearColorRgb[0], clearColorRgb[1], clearColorRgb[2], 0);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    gl.useProgram(program);
    const cp = Math.cos(pitch), sp = Math.sin(pitch), cy = Math.cos(yaw), sy = Math.sin(yaw);
    const camPos = [distance * cp * sy, distance * sp, distance * cp * cy];
    const view = lookAt(camPos, [0, 0, 0]), model = matIdentity();
    const proj = projection === "orthographic" ? ortho(distance * 0.42, w / h) : perspective(fov, w / h);
    const mvp = multiply(proj, multiply(view, model));
    gl.uniformMatrix4fv(gl.getUniformLocation(program, "mvp"), false, mvp);
    gl.uniformMatrix4fv(gl.getUniformLocation(program, "model"), false, model);
    gl.uniformMatrix4fv(gl.getUniformLocation(program, "view"), false, view);
    gl.uniform3f(gl.getUniformLocation(program, "cameraPos"), camPos[0], camPos[1], camPos[2]);
    gl.uniform1f(gl.getUniformLocation(program, "uvTiling"), uvTiling);
    const effDepth = (!reliefEnabled || reliefDepth <= 0.001) ? 0 : Math.min(0.22, reliefDepth * 0.1);
    const minS = reliefQuality === "low" ? 6 : reliefQuality === "high" ? 16 : 10;
    const maxS = reliefQuality === "low" ? 12 : reliefQuality === "high" ? 32 : 20;
    gl.uniform1f(gl.getUniformLocation(program, "reliefDepth"), effDepth);
    gl.uniform1f(gl.getUniformLocation(program, "reliefMidpoint"), reliefMidpoint);
    gl.uniform1i(gl.getUniformLocation(program, "reliefMinSamples"), effDepth > 0 ? minS : 0);
    gl.uniform1i(gl.getUniformLocation(program, "reliefMaxSamples"), effDepth > 0 ? maxS : 0);
    gl.uniform1i(gl.getUniformLocation(program, "mode"), mode === "matcap" ? 1 : mode === "hdri" ? 2 : 0);
    gl.uniform1i(gl.getUniformLocation(program, "hasMatcap"), hasMatcap ? 1 : 0);
    gl.uniform1i(gl.getUniformLocation(program, "hasHdri"), hasHdri ? 1 : 0);
    gl.uniform1f(gl.getUniformLocation(program, "hdriMaxMip"), hdriMaxMip);
    gl.uniform1f(gl.getUniformLocation(program, "envRotationRad"), envRotationDeg * Math.PI / 180);
    gl.uniform1f(gl.getUniformLocation(program, "envExposure"), envExposure);
    gl.uniform1f(gl.getUniformLocation(program, "envIntensity"), envIntensity);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, baseTex); gl.uniform1i(gl.getUniformLocation(program, "baseTex"), 0);
    gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, heightTex); gl.uniform1i(gl.getUniformLocation(program, "heightTex"), 1);
    gl.activeTexture(gl.TEXTURE2); gl.bindTexture(gl.TEXTURE_2D, normalTex); gl.uniform1i(gl.getUniformLocation(program, "normalTex"), 2);
    gl.activeTexture(gl.TEXTURE3); gl.bindTexture(gl.TEXTURE_2D, roughnessTex); gl.uniform1i(gl.getUniformLocation(program, "roughnessTex"), 3);
    gl.activeTexture(gl.TEXTURE4); gl.bindTexture(gl.TEXTURE_2D, metallicTex); gl.uniform1i(gl.getUniformLocation(program, "metallicTex"), 4);
    gl.activeTexture(gl.TEXTURE5); gl.bindTexture(gl.TEXTURE_2D, matcapTex); gl.uniform1i(gl.getUniformLocation(program, "matcapTex"), 5);
    gl.activeTexture(gl.TEXTURE6); gl.bindTexture(gl.TEXTURE_2D, hdriTex); gl.uniform1i(gl.getUniformLocation(program, "hdriTex"), 6);
    const m = meshes[geometry] || meshes.sphere;
    if (geometry === "plane") gl.disable(gl.CULL_FACE); else gl.enable(gl.CULL_FACE);
    gl.bindVertexArray(m.vao); gl.drawElements(gl.TRIANGLES, m.count, gl.UNSIGNED_SHORT, 0); gl.bindVertexArray(null);
  }
  try {
    gl = canvas.getContext("webgl2", { alpha: true, antialias: true });
    if (!gl) { status.textContent = "WebGL2 unavailable · 2D fallback active"; window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "2D-only fallback · WebGL2 unavailable" }); return; }
    program = gl.createProgram(); gl.attachShader(program, shader(gl.VERTEX_SHADER, vsrc)); gl.attachShader(program, shader(gl.FRAGMENT_SHADER, fsrc)); gl.linkProgram(program);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(program) || "Program link failed");
    meshes = { sphere: buildSphere(), cube: buildCube(), plane: buildPlane() };
    baseTex = makeSolidTex([185, 190, 198, 255]);
    heightTex = makeSolidTex([128, 128, 128, 255]);
    normalTex = makeSolidTex([128, 128, 255, 255]);
    roughnessTex = makeSolidTex([140, 140, 140, 255]);
    metallicTex = makeSolidTex([0, 0, 0, 255]);
    matcapTex = makeSolidTex([128, 128, 128, 255]);
    hdriTex = makeSolidTex([128, 128, 128, 255]);
    gl.enable(gl.DEPTH_TEST); gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
    canvas.addEventListener("pointerdown", e => { canvas.setPointerCapture(e.pointerId); canvas._dx = e.clientX; canvas._dy = e.clientY; canvas._yaw = yaw; canvas._pitch = pitch; });
    canvas.addEventListener("pointermove", e => { if (canvas.hasPointerCapture(e.pointerId)) { yaw = canvas._yaw + (e.clientX - canvas._dx)*0.009; pitch = Math.max(-1.35, Math.min(1.35, canvas._pitch + (e.clientY - canvas._dy)*0.009)); draw(); } });
    canvas.addEventListener("wheel", e => { e.preventDefault(); distance = Math.max(1.4, Math.min(8, distance + e.deltaY * 0.0025)); draw(); }, { passive: false });
    window.addEventListener("resize", draw);
    window.addEventListener("message", ev => handleMessage(ev.data));
    window.chrome?.webview?.addEventListener("message", ev => handleMessage(ev.data));
    window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "Ready · WebGL2 + POM initialised" });
    draw();
  } catch (err) {
    status.textContent = "Preview initialisation failed";
    window.chrome?.webview?.postMessage({ version: 1, type: "status", message: "Preview error: " + String(err.message || err) });
  }
  function handleMessage(msg) {
    if (!msg || msg.version !== 1 || typeof msg.type !== "string") return;
    if (msg.type === "loadImage" && typeof msg.dataUrl === "string" && msg.dataUrl.length < 48 * 1024 * 1024) setImage(msg.dataUrl);
    else if (msg.type === "setMaps") setGeneratedMaps(msg);
    else if (msg.type === "setEnvironment") applyEnvironmentMessage(msg);
    else if (msg.type === "setTheme") applyThemeMessage(msg);
    else if (msg.type === "setPreviewMode" && ["studio", "matcap", "hdri"].includes(msg.mode)) { mode = msg.mode; draw(); }
    else if (msg.type === "setGeometry") {
      if (["sphere", "cube", "plane"].includes(msg.geometry)) geometry = msg.geometry;
      if (["perspective", "orthographic"].includes(msg.projection)) projection = msg.projection;
      if (Number.isFinite(msg.uvTiling)) uvTiling = Math.max(1, Math.min(6, msg.uvTiling));
      draw();
    } else if (msg.type === "setRelief") {
      if (typeof msg.reliefEnabled === "boolean") reliefEnabled = msg.reliefEnabled;
      if (Number.isFinite(msg.reliefDepth)) reliefDepth = Math.max(0, Math.min(2, msg.reliefDepth));
      if (Number.isFinite(msg.reliefMidpoint)) reliefMidpoint = Math.max(0.1, Math.min(0.9, msg.reliefMidpoint));
      if (["low", "medium", "high"].includes(msg.reliefQuality)) reliefQuality = msg.reliefQuality;
      draw();
    } else if (msg.type === "setCamera" && Number.isFinite(msg.fieldOfView)) {
      fov = Math.max(20, Math.min(85, msg.fieldOfView));
      draw();
    }
  }
})();
