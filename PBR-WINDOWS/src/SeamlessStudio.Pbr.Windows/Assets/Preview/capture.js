(() => {
  "use strict";
  const $ = id => document.getElementById(id);
  const mode = $("sourceMode"), devices = $("cameraDevice"), video = $("localPreview"), ipImage = $("ipPreview");
  let stream = null, activeKind = "", ipFrameReady = false;

  function status(message) {
    $("status").textContent = message;
    window.chrome?.webview?.postMessage({version:1,type:"status",message});
  }
  function stopLocal() {
    if (stream) stream.getTracks().forEach(track => track.stop());
    stream = null; video.srcObject = null;
  }
  function chooseMode() {
    const isIp = mode.value === "ip";
    if (!isIp) window.chrome?.webview?.postMessage({version:1,type:"cancelIp"});
    $("deviceControls").hidden = isIp;
    $("ipControls").hidden = !isIp;
    video.hidden = isIp; ipImage.hidden = !isIp;
    $("captureFrame").disabled = isIp ? !ipFrameReady : !stream;
    $("placeholder").hidden = isIp ? ipFrameReady : Boolean(stream);
    if (!isIp) { ipImage.removeAttribute("src"); ipFrameReady = false; }
    else stopLocal();
  }
  async function refreshDevices() {
    if (!navigator.mediaDevices?.enumerateDevices) {
      status("Camera devices are unavailable in this WebView2 environment."); return;
    }
    const list = await navigator.mediaDevices.enumerateDevices();
    const cameras = list.filter(d => d.kind === "videoinput");
    const selected = devices.value;
    devices.replaceChildren(new Option("Default camera",""));
    cameras.forEach((d,i) => devices.add(new Option(d.label || ("Camera " + (i+1)), d.deviceId)));
    if (cameras.some(d => d.deviceId === selected)) devices.value = selected;
    status(cameras.length ? cameras.length + " camera device(s) found." : "No camera is currently available.");
  }
  async function startCamera() {
    stopLocal();
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw new Error("Windows camera capture is not available. Check the Windows camera privacy permission.");
      const deviceId = devices.value;
      stream = await navigator.mediaDevices.getUserMedia({audio:false,video:deviceId ? {deviceId:{exact:deviceId},width:{ideal:1920},height:{ideal:1080}} : {width:{ideal:1920},height:{ideal:1080}}});
      video.srcObject = stream;
      await video.play();
      activeKind = "device";
      $("captureFrame").disabled = false; $("placeholder").hidden = true;
      await refreshDevices();
      status("Camera ready · " + (video.videoWidth || 0) + "×" + (video.videoHeight || 0));
    } catch (error) {
      status("Could not start camera: " + String(error.message || error));
    }
  }
  function connectIp() {
    const address = $("ipAddress").value.trim();
    if (!/^https?:\/\//i.test(address)) { status("Enter an http:// or https:// IP webcam URL."); return; }
    ipFrameReady = false; activeKind = "ip";
    $("captureFrame").disabled = true; $("placeholder").hidden = false;
    status("Connecting to IP webcam…");
    window.chrome?.webview?.postMessage({version:1,type:"connectIp",url:address});
  }
  function capture() {
    const canvas = document.createElement("canvas");
    let source, w, h;
    if (mode.value === "ip") {
      source = ipImage; w = ipImage.naturalWidth; h = ipImage.naturalHeight;
      if (!ipFrameReady || !w || !h) { status("Wait for a live IP frame before capturing."); return; }
    } else {
      source = video; w = video.videoWidth; h = video.videoHeight;
      if (!stream || !w || !h) { status("Start a camera before capturing."); return; }
    }
    canvas.width = w; canvas.height = h;
    const ctx = canvas.getContext("2d",{alpha:false});
    ctx.drawImage(source,0,0,w,h);
    const dataUrl = canvas.toDataURL("image/png");
    window.chrome?.webview?.postMessage({version:1,type:"captured",dataUrl});
    status("Captured " + w + "×" + h + " texture · returning to editor…");
  }
  window.chrome?.webview?.addEventListener("message", event => {
    const msg = event.data || {};
    if (msg.version !== 1) return;
    if (msg.type === "ipFrame" && typeof msg.dataUrl === "string") {
      ipImage.src = msg.dataUrl;
      ipFrameReady = true; $("captureFrame").disabled = false; $("placeholder").hidden = true;
    } else if (msg.type === "ipEnded") {
      status(msg.message || "IP webcam stream ended.");
    } else if (msg.type === "status" && typeof msg.message === "string") {
      status(msg.message);
    }
  });
  mode.addEventListener("change",chooseMode);
  $("refreshDevices").addEventListener("click",refreshDevices);
  $("startCamera").addEventListener("click",startCamera);
  $("connectIp").addEventListener("click",connectIp);
  $("captureFrame").addEventListener("click",capture);
  $("ipAddress").addEventListener("keydown",e=>{if(e.key==="Enter")connectIp();});
  window.addEventListener("beforeunload",stopLocal);
  chooseMode();
  refreshDevices().catch(error=>status(String(error.message||error)));
})();
