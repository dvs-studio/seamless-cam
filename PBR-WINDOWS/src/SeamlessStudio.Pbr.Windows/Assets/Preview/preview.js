(() => {
  "use strict";
  const canvas = document.getElementById("preview");
  const status = document.getElementById("status");
  let gl = null, program = null, texture = null, mode = "studio", angle = 0, fov = 50;
  const vsrc = \`#version 300 es
  precision highp float;
  layout(location=0) in vec3 position;
  layout(location=1) in vec2 uv;
  uniform mat4 mvp;
  uniform mat4 model;
  out vec2 vUv;
  out vec3 vNormal;
  void main(){vUv=uv;vNormal=mat3(model)*position;gl_Position=mvp*vec4(position,1.0);}\`;
  const fsrc = \`#version 300 es
  precision highp float;
  in vec2 vUv;
  in vec3 vNormal;
  uniform sampler2D baseTex;
  uniform int mode;
  out vec4 outColor;
  vec2 envUv(vec3 d){return vec2(atan(d.z,d.x)/6.2831853+0.5,asin(clamp(d.y,-1.0,1.0))/3.14159265+0.5);}
  void main(){
    vec3 base=texture(baseTex,vUv).rgb;
    vec3 N=normalize(vNormal);
    if(mode==1){vec2 uv=N.xy*0.5+0.5;outColor=vec4(texture(baseTex,uv).rgb,1.0);return;}
    if(mode==2){vec3 R=reflect(vec3(0,0,-1),N);outColor=vec4(texture(baseTex,envUv(R)).rgb,1.0);return;}
    float light=max(dot(N,normalize(vec3(-0.4,0.7,0.9))),0.0);
    vec3 color=base*(0.16+0.84*light);
    color=color/(color+vec3(1.0));
    outColor=vec4(pow(color,vec3(1.0/2.2)),1.0);
  }\`;
  function shader(type, source) {
    const s=gl.createShader(type); gl.shaderSource(s,source); gl.compileShader(s);
    if(!gl.getShaderParameter(s,gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s)||"Shader compile failed");
    return s;
  }
  function matIdentity(){return new Float32Array([1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]);}
  function multiply(a,b){const o=new Float32Array(16);for(let c=0;c<4;c++)for(let r=0;r<4;r++)o[c*4+r]=a[r]*b[c*4]+a[4+r]*b[c*4+1]+a[8+r]*b[c*4+2]+a[12+r]*b[c*4+3];return o;}
  function perspective(degrees,aspect){const f=1/Math.tan(degrees*Math.PI/360),m=new Float32Array(16);m[0]=f/aspect;m[5]=f;m[10]=-1.002;m[11]=-1;m[14]=-0.2002;return m;}
  function createSphere(seg=48,rings=32){
    const p=[],uv=[],idx=[];
    for(let y=0;y<=rings;y++){const v=y/rings,phi=v*Math.PI;for(let x=0;x<=seg;x++){const u=x/seg,t=u*Math.PI*2;p.push(Math.sin(phi)*Math.cos(t),Math.cos(phi),Math.sin(phi)*Math.sin(t));uv.push(u,v);}}
    for(let y=0;y<rings;y++)for(let x=0;x<seg;x++){const a=y*(seg+1)+x,b=a+seg+1;idx.push(a,b,a+1,b,b+1,a+1);}
    return {p:new Float32Array(p),uv:new Float32Array(uv),idx:new Uint16Array(idx)};
  }
  function setImage(source) {
    const image=new Image();
    image.onload=()=>{if(!gl)return;if(texture)gl.deleteTexture(texture);texture=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,texture);gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL,true);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.REPEAT);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,image);draw();window.chrome?.webview?.postMessage({version:1,type:"status",message:"Ready · local image preview loaded"});};
    image.onerror=()=>window.chrome?.webview?.postMessage({version:1,type:"status",message:"Preview image decode failed"});
    image.src=source;
  }
  function draw(){
    if(!gl||!program)return;
    const dpr=Math.min(window.devicePixelRatio||1,2),w=Math.max(1,Math.floor(canvas.clientWidth*dpr)),h=Math.max(1,Math.floor(canvas.clientHeight*dpr));
    if(canvas.width!==w||canvas.height!==h){canvas.width=w;canvas.height=h;}
    gl.viewport(0,0,w,h);gl.clearColor(.07,.09,.12,1);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
    gl.useProgram(program);
    const c=Math.cos(angle),s=Math.sin(angle),model=matIdentity();model[0]=c;model[2]=-s;model[8]=s;model[10]=c;model[14]=-3.2;
    const mvp=multiply(perspective(fov,w/h),model);
    gl.uniformMatrix4fv(gl.getUniformLocation(program,"mvp"),false,mvp);
    gl.uniformMatrix4fv(gl.getUniformLocation(program,"model"),false,model);
    gl.uniform1i(gl.getUniformLocation(program,"mode"),mode==="matcap"?1:mode==="hdri"?2:0);
    gl.activeTexture(gl.TEXTURE0);gl.bindTexture(gl.TEXTURE_2D,texture);
    gl.uniform1i(gl.getUniformLocation(program,"baseTex"),0);
    gl.bindVertexArray(vao);gl.drawElements(gl.TRIANGLES,count,gl.UNSIGNED_SHORT,0);gl.bindVertexArray(null);
  }
  let vao=null,count=0;
  try {
    gl=canvas.getContext("webgl2",{alpha:false,antialias:true});
    if(!gl){status.textContent="WebGL2 unavailable · renderer fallback required";window.chrome?.webview?.postMessage({version:1,type:"status",message:"2D-only fallback · WebGL2 unavailable"});return;}
    program=gl.createProgram();gl.attachShader(program,shader(gl.VERTEX_SHADER,vsrc));gl.attachShader(program,shader(gl.FRAGMENT_SHADER,fsrc));gl.linkProgram(program);
    if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw new Error(gl.getProgramInfoLog(program)||"Program link failed");
    const mesh=createSphere();vao=gl.createVertexArray();gl.bindVertexArray(vao);
    let b=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.bufferData(gl.ARRAY_BUFFER,mesh.p,gl.STATIC_DRAW);gl.enableVertexAttribArray(0);gl.vertexAttribPointer(0,3,gl.FLOAT,false,0,0);
    b=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.bufferData(gl.ARRAY_BUFFER,mesh.uv,gl.STATIC_DRAW);gl.enableVertexAttribArray(1);gl.vertexAttribPointer(1,2,gl.FLOAT,false,0,0);
    b=gl.createBuffer();gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,b);gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,mesh.idx,gl.STATIC_DRAW);count=mesh.idx.length;
    texture=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,texture);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,1,1,0,gl.RGBA,gl.UNSIGNED_BYTE,new Uint8Array([175,185,198,255]));gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);
    gl.enable(gl.DEPTH_TEST);gl.enable(gl.CULL_FACE);
    canvas.addEventListener("pointerdown",e=>{canvas.setPointerCapture(e.pointerId);canvas._dragX=e.clientX;canvas._dragA=angle;});
    canvas.addEventListener("pointermove",e=>{if(canvas.hasPointerCapture(e.pointerId)){angle=canvas._dragA+(e.clientX-canvas._dragX)*.008;draw();}});
    canvas.addEventListener("wheel",e=>{e.preventDefault();fov=Math.max(25,Math.min(85,fov+e.deltaY*.025));draw();},{passive:false});
    window.addEventListener("resize",draw);
    window.addEventListener("message",event=>handleMessage(event.data));
    window.chrome?.webview?.addEventListener("message",event=>handleMessage(event.data));
    window.chrome?.webview?.postMessage({version:1,type:"status",message:"Ready · WebGL2 preview initialised"});
    draw();
  } catch(error) {
    status.textContent="Preview initialisation failed";
    window.chrome?.webview?.postMessage({version:1,type:"status",message:"Preview error: "+String(error.message||error)});
  }
  function handleMessage(message){
    if(!message||message.version!==1||typeof message.type!=="string")return;
    if(message.type==="loadImage"&&typeof message.dataUrl==="string"&&message.dataUrl.length<48*1024*1024){setImage(message.dataUrl);}
    else if(message.type==="setPreviewMode"&&["studio","matcap","hdri"].includes(message.mode)){mode=message.mode;draw();}
    else if(message.type==="setCamera"&&Number.isFinite(message.fieldOfView)){fov=Math.max(25,Math.min(85,message.fieldOfView));draw();}
  }
})();
