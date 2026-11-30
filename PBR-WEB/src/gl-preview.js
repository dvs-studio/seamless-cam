(function (root) {
  "use strict";

  const vertexSource = \`#version 300 es
  precision highp float;
  layout(location=0) in vec3 aPosition;
  layout(location=1) in vec2 aUv;
  uniform mat4 uMvp;
  uniform mat4 uModel;
  out vec3 vNormal;
  out vec3 vPosition;
  out vec2 vUv;
  void main() {
    vec4 world = uModel * vec4(aPosition, 1.0);
    vPosition = world.xyz;
    vNormal = mat3(uModel) * aPosition;
    vUv = aUv;
    gl_Position = uMvp * vec4(aPosition, 1.0);
  }\`;

  const fragmentSource = \`#version 300 es
  precision highp float;
  in vec3 vNormal;
  in vec3 vPosition;
  in vec2 vUv;
  uniform sampler2D uBaseColor;
  uniform sampler2D uRoughness;
  uniform sampler2D uMetallic;
  uniform sampler2D uMatcap;
  uniform sampler2D uEnvironment;
  uniform int uMode;
  uniform int uHasEnvironment;
  out vec4 fragColor;

  const float PI = 3.14159265359;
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
    return geometrySchlickGGX(max(dot(N,V),0.0),roughness) *
           geometrySchlickGGX(max(dot(N,L),0.0),roughness);
  }
  vec3 fresnelSchlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
  }
  vec2 equirectUv(vec3 direction) {
    vec3 d = normalize(direction);
    return vec2(atan(d.z,d.x)/(2.0*PI)+0.5, asin(clamp(d.y,-1.0,1.0))/PI+0.5);
  }
  void main() {
    vec3 base = texture(uBaseColor, vUv).rgb;
    float roughness = clamp(texture(uRoughness,vUv).r,0.06,1.0);
    float metallic = clamp(texture(uMetallic,vUv).r,0.0,1.0);
    vec3 N = normalize(vNormal);
    vec3 V = normalize(vec3(0.0,0.0,3.2)-vPosition);

    if (uMode == 1) {
      vec2 matUv = clamp(N.xy * 0.5 + 0.5, vec2(0.001), vec2(0.999));
      vec3 matcap = texture(uMatcap, matUv).rgb;
      fragColor = vec4(matcap * mix(vec3(0.45), base + 0.18, 0.22), 1.0);
      return;
    }
    if (uMode == 2 && uHasEnvironment == 1) {
      vec3 reflected = reflect(-V,N);
      vec3 environment = texture(uEnvironment,equirectUv(reflected)).rgb;
      vec3 tint = mix(vec3(1.0),base,0.15);
      fragColor = vec4(environment * tint,1.0);
      return;
    }

    vec3 L = normalize(vec3(-0.45,0.72,0.9));
    vec3 H = normalize(V+L);
    float NdotL = max(dot(N,L),0.0);
    float NdotV = max(dot(N,V),0.001);
    vec3 F0 = mix(vec3(0.04),base,metallic);
    vec3 F = fresnelSchlick(max(dot(H,V),0.0),F0);
    float D = distributionGGX(N,H,roughness);
    float G = geometrySmith(N,V,L,roughness);
    vec3 specular = (D*G*F) / max(4.0*NdotV*max(NdotL,0.001),0.001);
    vec3 kD = (vec3(1.0)-F) * (1.0-metallic);
    vec3 color = (kD*base/PI + specular) * NdotL;
    color += base * 0.10;
    color = color / (color + vec3(1.0));
    color = pow(max(color,vec3(0.0)),vec3(1.0/2.2));
    fragColor = vec4(color,1.0);
  }\`;

  function identity() {
    return new Float32Array([1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1]);
  }
  function multiply(a,b) {
    const out = new Float32Array(16);
    for (let c=0;c<4;c+=1) for (let r=0;r<4;r+=1) {
      out[c*4+r] = a[0*4+r]*b[c*4+0] + a[1*4+r]*b[c*4+1] + a[2*4+r]*b[c*4+2] + a[3*4+r]*b[c*4+3];
    }
    return out;
  }
  function perspective(fov, aspect, near, far) {
    const f=1/Math.tan(fov*Math.PI/360), nf=1/(near-far);
    const m=new Float32Array(16);
    m[0]=f/aspect; m[5]=f; m[10]=(far+near)*nf; m[11]=-1; m[14]=(2*far*near)*nf;
    return m;
  }
  function modelMatrix(angle) {
    const m=identity(), c=Math.cos(angle), s=Math.sin(angle);
    m[0]=c; m[2]=-s; m[8]=s; m[10]=c; m[14]=-3.2;
    return m;
  }
  function createSphere(segments, rings) {
    const positions=[], uvs=[], indices=[];
    for(let y=0;y<=rings;y+=1) {
      const v=y/rings, phi=v*Math.PI;
      for(let x=0;x<=segments;x+=1) {
        const u=x/segments, theta=u*Math.PI*2;
        const px=Math.sin(phi)*Math.cos(theta), py=Math.cos(phi), pz=Math.sin(phi)*Math.sin(theta);
        positions.push(px,py,pz); uvs.push(u,v);
      }
    }
    for(let y=0;y<rings;y+=1) for(let x=0;x<segments;x+=1) {
      const a=y*(segments+1)+x, b=a+segments+1;
      indices.push(a,b,a+1,b,b+1,a+1);
    }
    return {positions:new Float32Array(positions),uvs:new Float32Array(uvs),indices:new Uint16Array(indices)};
  }
  function compile(gl,type,source) {
    const shader=gl.createShader(type);
    gl.shaderSource(shader,source); gl.compileShader(shader);
    if(!gl.getShaderParameter(shader,gl.COMPILE_STATUS)) {
      const message=gl.getShaderInfoLog(shader); gl.deleteShader(shader); throw new Error(message);
    }
    return shader;
  }
  function makeTexture(gl,source) {
    const texture=gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D,texture);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.REPEAT);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.REPEAT);
    gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL,true);
    gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,source);
    gl.bindTexture(gl.TEXTURE_2D,null);
    return texture;
  }

  class PreviewRenderer {
    constructor(canvas,status) {
      this.canvas=canvas; this.status=status; this.gl=canvas.getContext("webgl2",{alpha:true,antialias:true});
      this.angle=0; this.mode=0; this.fov=50; this.hasEnvironment=false; this.drag=null; this.frame=0;
      this.textures={}; this.disposed=false;
      if(!this.gl) { if(status) status.textContent="WebGL2 unavailable · 2D maps remain usable"; return; }
      this.initialise();
      this.resize();
      this.observe = new ResizeObserver(()=>this.resize());
      this.observe.observe(canvas);
      this.pointerDown = e=>{ this.drag={x:e.clientX,angle:this.angle}; canvas.setPointerCapture(e.pointerId); };
      this.pointerMove = e=>{ if(this.drag){this.angle=this.drag.angle+(e.clientX-this.drag.x)*0.008;this.draw();} };
      this.pointerUp = ()=>{this.drag=null;};
      canvas.addEventListener("pointerdown",this.pointerDown);
      canvas.addEventListener("pointermove",this.pointerMove);
      canvas.addEventListener("pointerup",this.pointerUp);
      canvas.addEventListener("pointercancel",this.pointerUp);
      this.draw();
      if(status) status.textContent="WebGL2 · GGX preview active";
    }
    initialise() {
      const gl=this.gl;
      const program=gl.createProgram();
      gl.attachShader(program,compile(gl,gl.VERTEX_SHADER,vertexSource));
      gl.attachShader(program,compile(gl,gl.FRAGMENT_SHADER,fragmentSource));
      gl.linkProgram(program);
      if(!gl.getProgramParameter(program,gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(program));
      this.program=program; gl.useProgram(program);
      this.uniforms={};
      ["uMvp","uModel","uBaseColor","uRoughness","uMetallic","uMatcap","uEnvironment","uMode","uHasEnvironment"].forEach(n=>this.uniforms[n]=gl.getUniformLocation(program,n));
      const mesh=createSphere(48,32);
      this.vao=gl.createVertexArray(); gl.bindVertexArray(this.vao);
      const pos=gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER,pos); gl.bufferData(gl.ARRAY_BUFFER,mesh.positions,gl.STATIC_DRAW);
      gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0,3,gl.FLOAT,false,0,0);
      const uv=gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER,uv); gl.bufferData(gl.ARRAY_BUFFER,mesh.uvs,gl.STATIC_DRAW);
      gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1,2,gl.FLOAT,false,0,0);
      this.indexBuffer=gl.createBuffer(); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,this.indexBuffer); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,mesh.indices,gl.STATIC_DRAW);
      this.indexCount=mesh.indices.length;
      const pixel=new Uint8Array([190,190,190,255]);
      const defaultSource=new Uint8Array(pixel);
      this.textures.base=this.makePixelTexture(defaultSource);
      this.textures.rough=this.makePixelTexture(new Uint8Array([145,145,145,255]));
      this.textures.metal=this.makePixelTexture(new Uint8Array([0,0,0,255]));
      const matcap=document.createElement("canvas");matcap.width=matcap.height=128;
      const ctx=matcap.getContext("2d");
      const grad=ctx.createRadialGradient(48,38,4,64,64,70);
      grad.addColorStop(0,"#f5f8ff");grad.addColorStop(.24,"#91b6cf");grad.addColorStop(.55,"#344b68");grad.addColorStop(.82,"#c1d1db");grad.addColorStop(1,"#141b25");
      ctx.fillStyle=grad;ctx.fillRect(0,0,128,128);
      this.textures.matcap=makeTexture(gl,matcap);
      this.textures.env=this.makePixelTexture(new Uint8Array([78,96,120,255]));
      gl.enable(gl.DEPTH_TEST); gl.enable(gl.CULL_FACE);
      gl.clearColor(0,0,0,0);
    }
    makePixelTexture(pixel) {
      const gl=this.gl, t=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,t);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.REPEAT);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
      gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,1,1,0,gl.RGBA,gl.UNSIGNED_BYTE,pixel);return t;
    }
    resize() {
      if(!this.gl)return;
      const dpr=Math.min(window.devicePixelRatio||1,2);
      const w=Math.max(1,Math.floor(this.canvas.clientWidth*dpr)),h=Math.max(1,Math.floor(this.canvas.clientHeight*dpr));
      if(this.canvas.width!==w||this.canvas.height!==h){this.canvas.width=w;this.canvas.height=h;}
      this.draw();
    }
    setMaps(canvases) {
      if(!this.gl)return;
      const gl=this.gl;
      ["base","rough","metal"].forEach(k=>{
        const key=k==="base"?"baseColor":k==="rough"?"roughness":"metallic";
        if(canvases[key]) {
          const next=makeTexture(gl,canvases[key]);
          if(this.textures[k])gl.deleteTexture(this.textures[k]);
          this.textures[k]=next;
        }
      });
      this.draw();
    }
    setPreviewMode(mode) { this.mode=mode==="matcap"?1:mode==="hdri"?2:0; this.draw(); }
    setFov(value) { this.fov=Math.max(25,Math.min(85,Number(value))); this.draw(); }
    setMatcap(image) { if(!this.gl)return;const next=makeTexture(this.gl,image);if(this.textures.matcap)this.gl.deleteTexture(this.textures.matcap);this.textures.matcap=next;this.draw(); }
    setEnvironment(image) { if(!this.gl)return;const next=makeTexture(this.gl,image);if(this.textures.env)this.gl.deleteTexture(this.textures.env);this.textures.env=next;this.hasEnvironment=true;this.draw(); }
    reset() { this.angle=0;this.draw(); }
    draw() {
      if(!this.gl||this.disposed)return;
      const gl=this.gl;
      gl.viewport(0,0,this.canvas.width,this.canvas.height);
      gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
      gl.useProgram(this.program);
      const model=modelMatrix(this.angle);
      const projection=perspective(this.fov,this.canvas.width/Math.max(1,this.canvas.height),.1,50);
      const mvp=multiply(projection,model);
      gl.uniformMatrix4fv(this.uniforms.uMvp,false,mvp);
      gl.uniformMatrix4fv(this.uniforms.uModel,false,model);
      const keys=["base","rough","metal","matcap","env"];
      const names=["uBaseColor","uRoughness","uMetallic","uMatcap","uEnvironment"];
      keys.forEach((k,i)=>{gl.activeTexture(gl.TEXTURE0+i);gl.bindTexture(gl.TEXTURE_2D,this.textures[k]);gl.uniform1i(this.uniforms[names[i]],i);});
      gl.uniform1i(this.uniforms.uMode,this.mode);
      gl.uniform1i(this.uniforms.uHasEnvironment,this.hasEnvironment?1:0);
      gl.bindVertexArray(this.vao);
      gl.drawElements(gl.TRIANGLES,this.indexCount,gl.UNSIGNED_SHORT,0);
      gl.bindVertexArray(null);
    }
    dispose() {
      this.disposed=true;
      if(this.observe)this.observe.disconnect();
      if(this.gl)Object.values(this.textures).forEach(t=>this.gl.deleteTexture(t));
      if(this.gl&&this.vao)this.gl.deleteVertexArray(this.vao);
    }
  }

  root.createPreviewRenderer=(canvas,status)=>new PreviewRenderer(canvas,status);
})(window);
