(function () {
  "use strict";
  const $ = id => document.getElementById(id);
  const channels = {
    baseColor: {title:"Base Color",description:"sRGB base surface colour",controls:[
      ["brightness","Brightness",-0.5,0.5,0.01,0],["contrast","Contrast",0.5,2,0.01,1],["saturation","Saturation",0,2,0.01,1]]},
    normal: {title:"Normal",description:"Tangent-space +Y normal map",controls:[
      ["strength","Strength",0.1,10,0.1,3],["detail","Detail",0.5,3,0.05,1],["invertY","Invert Y",0,1,1,0]]},
    height: {title:"Height",description:"Linear displacement height",controls:[
      ["contrast","Contrast",0.25,2,0.01,1],["midpoint","Midpoint",0,1,0.01,0.5],["scale","Height range",0.1,2,0.01,1]]},
    roughness: {title:"Roughness",description:"Linear roughness heuristic",controls:[
      ["base","Base roughness",0,1,0.01,0.55],["variation","Surface variation",0,1,0.01,0.35],["invert","Invert",0,1,1,0]]},
    metallic: {title:"Metallic",description:"Linear metalness mask",controls:[
      ["amount","Metallic amount",0,1,0.01,0.65],["threshold","Luminance threshold",0,1,0.01,0.48],["softness","Mask softness",0.01,0.5,0.01,0.12]]}
  };
  const state = {
    activeChannel:"baseColor", sourceName:"", sourceDataUrl:"", sourceCanvas:null,
    mapImages:{}, mapCanvases:{}, previewRenderer:null, objectUrl:null,
    settings:{
      baseColor:{brightness:0,contrast:1,saturation:1},
      normal:{strength:3,detail:1,invertY:0},
      height:{contrast:1,midpoint:.5,scale:1},
      roughness:{base:.55,variation:.35,invert:0},
      metallic:{amount:.65,threshold:.48,softness:.12}
    }
  };

  function setStatus(message) { $("statusMessage").textContent=message; }
  function dataUrl(file) {
    return new Promise((resolve,reject)=>{
      const reader=new FileReader(); reader.onload=()=>resolve(reader.result); reader.onerror=()=>reject(reader.error); reader.readAsDataURL(file);
    });
  }
  function canvasFromImage(image) {
    const maxEdge=2048,scale=Math.min(1,maxEdge/Math.max(image.naturalWidth,image.naturalHeight));
    const canvas=document.createElement("canvas");
    canvas.width=Math.max(1,Math.round(image.naturalWidth*scale));
    canvas.height=Math.max(1,Math.round(image.naturalHeight*scale));
    const ctx=canvas.getContext("2d",{willReadFrequently:true});ctx.drawImage(image,0,0,canvas.width,canvas.height);
    return canvas;
  }
  function imageFromFile(file) {
    return new Promise((resolve,reject)=>{
      const url=URL.createObjectURL(file),img=new Image();
      img.onload=()=>{URL.revokeObjectURL(url);resolve(img);};
      img.onerror=()=>{URL.revokeObjectURL(url);reject(new Error("The selected image could not be decoded."));};
      img.src=url;
    });
  }
  function toCanvas(imageData) {
    const canvas=document.createElement("canvas");canvas.width=imageData.width;canvas.height=imageData.height;
    canvas.getContext("2d").putImageData(imageData,0,0);return canvas;
  }
  function channelLabel(key) { return channels[key] ? channels[key].title : key; }

  async function importSourceFile(file) {
    if(!file)return;
    if(!/^image\/(png|jpeg|webp)$/.test(file.type)) { setStatus("Choose a PNG, JPEG or WebP image."); return; }
    if(file.size>48*1024*1024) { setStatus("Image is larger than the 48 MiB safety limit."); return; }
    try {
      setStatus("Decoding local image…");
      const img=await imageFromFile(file);
      state.sourceCanvas=canvasFromImage(img);
      state.sourceName=file.name;
      state.sourceDataUrl=await dataUrl(file);
      $("sourceInfo").textContent=file.name;
      $("sourceInfo").title=file.name;
      $("mapDimensions").textContent=state.sourceCanvas.width+" × "+state.sourceCanvas.height;
      $("emptyHint").hidden=true;
      $("generateMaps").disabled=false;
      await rebuildMaps();
      setStatus("Loaded "+file.name+" · local processing only");
    } catch(error) { setStatus(error.message||"Image import failed."); }
  }

  function rebuildMaps() {
    if(!state.sourceCanvas)return;
    setStatus("Generating five channel previews…");
    const ctx=state.sourceCanvas.getContext("2d",{willReadFrequently:true});
    const source=ctx.getImageData(0,0,state.sourceCanvas.width,state.sourceCanvas.height);
    const settings=state.settings;
    const result=window.PBRCore.generateAll(source,settings);
    Object.keys(result).forEach(key=>{state.mapImages[key]=result[key];state.mapCanvases[key]=toCanvas(result[key]);});
    $("channelState").textContent="Generated";
    $("mapEmpty").hidden=true;
    renderMapPreview();
    if(state.previewRenderer)state.previewRenderer.setMaps(state.mapCanvases);
    setStatus("Five maps generated · review channel settings before export");
  }

  function renderMapPreview() {
    const image=state.mapCanvases[state.activeChannel],canvas=$("mapCanvas"),ctx=canvas.getContext("2d");
    if(!image){$("mapEmpty").hidden=false;return;}
    canvas.width=image.width;canvas.height=image.height;
    ctx.clearRect(0,0,canvas.width,canvas.height);ctx.drawImage(image,0,0);
    $("mapEmpty").hidden=true;
    $("mapDimensions").textContent=image.width+" × "+image.height+" px";
    $("mapChannelName").textContent=channelLabel(state.activeChannel);
    $("activeChannelTitle").textContent=channelLabel(state.activeChannel);
  }

  function renderTabs() {
    document.querySelectorAll(".channel-tab").forEach(button=>{
      const selected=button.dataset.channel===state.activeChannel;
      button.classList.toggle("active",selected);
      button.setAttribute("aria-selected",selected?"true":"false");
    });
    $("activeChannelTitle").textContent=channelLabel(state.activeChannel);
    $("mapChannelName").textContent=channelLabel(state.activeChannel);
    $("channelState").textContent=state.mapCanvases[state.activeChannel]?"Generated":"Waiting";
  }

  function renderControls() {
    const target=$("controlList");target.replaceChildren();
    if(!state.sourceCanvas){target.innerHTML='<p class="empty-controls">Open a source image to activate the PBR controls.</p>';return;}
    channels[state.activeChannel].controls.forEach(def=>{
      const [key,label,min,max,step,initial]=def;
      const current=state.settings[state.activeChannel][key] ?? initial;
      const row=document.createElement("div");row.className="control-row";
      const title=document.createElement("label");title.textContent=label;title.htmlFor="control-"+key;
      const output=document.createElement("output");output.textContent=key==="invertY"||key==="invert"?(current?"On":"Off"):Number(current).toFixed(2);
      const input=document.createElement("input");input.id="control-"+key;input.type="range";input.min=min;input.max=max;input.step=step;input.value=current;
      input.setAttribute("aria-label",label);
      input.addEventListener("input",()=>{
        const value=Number(input.value);state.settings[state.activeChannel][key]=value;
        output.textContent=key==="invertY"||key==="invert"?(value?"On":"Off"):value.toFixed(2);
        if(state.regenerateFrame)cancelAnimationFrame(state.regenerateFrame);
        state.regenerateFrame=requestAnimationFrame(()=>{rebuildMaps();});
      });
      row.append(title,output,input);target.append(row);
    });
    const description=document.createElement("p");description.className="empty-controls";description.textContent=channels[state.activeChannel].description+" · generated from the current source image.";
    target.append(description);
  }

  function selectChannel(key) {
    if(!channels[key])return;
    state.activeChannel=key;renderTabs();renderMapPreview();renderControls();
  }

  function downloadActiveMap() {
    const canvas=state.mapCanvases[state.activeChannel];if(!canvas){setStatus("Generate maps before exporting.");return;}
    canvas.toBlob(blob=>{
      if(!blob){setStatus("PNG export failed.");return;}
      const url=URL.createObjectURL(blob),a=document.createElement("a");
      a.href=url;a.download=(state.sourceName.replace(/\.[^.]+$/,"")||"material")+"_"+state.activeChannel+".png";
      document.body.appendChild(a);a.click();a.remove();URL.revokeObjectURL(url);
      setStatus("Exported "+channelLabel(state.activeChannel)+" PNG");
    },"image/png");
  }

  function saveSession() {
    if(!state.sourceDataUrl){setStatus("Open a source image before saving a session.");return;}
    const payload={
      format:"seamless-studio-web-session",version:1,
      material:{name:state.sourceName.replace(/\.[^.]+$/,"")||"Untitled Material"},
      source:{name:state.sourceName,dataUrl:state.sourceDataUrl},
      settings:state.settings,
      preview:{mode:$("previewMode").value,fov:Number($("fovSlider").value)},
      notice:"Development session format. This is not the shared .ssmat archive."
    };
    const blob=new Blob([JSON.stringify(payload)],{type:"application/json"});
    const url=URL.createObjectURL(blob),a=document.createElement("a");
    a.href=url;a.download="Seamless-Studio-Session.json";document.body.appendChild(a);a.click();a.remove();URL.revokeObjectURL(url);
    setStatus("Session JSON saved locally");
  }

  async function loadPreviewImage(file,kind) {
    if(!file)return;
    try {
      const img=await imageFromFile(file);
      if(kind==="matcap")state.previewRenderer?.setMatcap(img);
      else state.previewRenderer?.setEnvironment(img);
      $("previewMode").value=kind==="matcap"?"matcap":"hdri";
      state.previewRenderer?.setPreviewMode($("previewMode").value);
      setStatus(kind==="matcap"?"MatCap image loaded locally":"Environment panorama loaded locally; roughness prefiltering is not yet applied");
    } catch(error){setStatus(error.message||"Preview image could not be loaded.");}
  }

  function applyAppearance() {
    const dialog=$("appearanceDialog");
    const theme=$("themeSelect").value;
    document.body.dataset.theme=theme;
    document.body.dataset.artwork=$("artworkToggle").checked?"on":"off";
    document.body.style.setProperty("--artwork-opacity",(Number($("artworkOpacity").value)/100).toString());
    document.documentElement.style.setProperty("--accent",$("accentPicker").value);
    dialog.close();
  }

  function initialiseUi() {
    $("sourceFile").addEventListener("change",e=>importSourceFile(e.target.files[0]));
    document.querySelectorAll(".channel-tab").forEach(button=>button.addEventListener("click",()=>selectChannel(button.dataset.channel)));
    $("generateMaps").addEventListener("click",rebuildMaps);
    $("downloadMap").addEventListener("click",downloadActiveMap);
    $("saveSession").addEventListener("click",saveSession);
    $("fitMap").addEventListener("click",renderMapPreview);
    $("oneToOne").addEventListener("click",renderMapPreview);
    $("previewMode").addEventListener("change",e=>state.previewRenderer?.setPreviewMode(e.target.value));
    $("fovSlider").addEventListener("input",e=>{$("fovValue").textContent=e.target.value+"°";state.previewRenderer?.setFov(e.target.value);});
    $("resetCamera").addEventListener("click",()=>state.previewRenderer?.reset());
    $("matcapFile").addEventListener("change",e=>loadPreviewImage(e.target.files[0],"matcap"));
    $("hdriFile").addEventListener("change",e=>loadPreviewImage(e.target.files[0],"hdri"));
    $("appearanceButton").addEventListener("click",()=>$("appearanceDialog").showModal());
    $("applyAppearance").addEventListener("click",e=>{e.preventDefault();applyAppearance();});
    $("artworkOpacity").addEventListener("input",e=>$("artworkOpacityValue").textContent=e.target.value+"%");
    $("panelToggle").addEventListener("click",()=>$("nPanel").classList.toggle("collapsed"));
    state.previewRenderer=window.createPreviewRenderer($("modelCanvas"),$("rendererStatus"));
    renderControls();
    renderTabs();
  }

  document.addEventListener("DOMContentLoaded",initialiseUi);
})();
