"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const enable=document.getElementById("offline-enable"),disable=document.getElementById("offline-disable"),status=document.getElementById("offline-status");
  if(!enable||!disable||!status)return;
  if(window.__TAURI__?.core||navigator.userAgent.includes("LisbookAndroid/")){enable.hidden=disable.hidden=true;status.textContent="Application resources are already bundled.";return;}
  if(!("serviceWorker" in navigator)||!window.isSecureContext){enable.disabled=disable.disabled=true;status.textContent="Offline cache needs a supported browser and secure connection.";return;}
  function waitActive(reg){
    return new Promise((resolve,reject)=>{
      const worker=reg.installing||reg.waiting||reg.active;
      if(worker?.state==="activated"){resolve(worker);return;}
      if(!worker){reject(new Error("No offline worker"));return;}
      const timeout=setTimeout(()=>reject(new Error("Offline cache timeout")),30000);
      worker.addEventListener("statechange",()=>{if(worker.state==="activated"){clearTimeout(timeout);resolve(worker);}else if(worker.state==="redundant"){clearTimeout(timeout);reject(new Error("Offline cache installation failed"));}});
    });
  }
  enable.addEventListener("click",async()=>{
    enable.disabled=disable.disabled=true;status.textContent="Saving application resources…";
    try{const reg=await navigator.serviceWorker.register("service-worker.js");await waitActive(reg);status.textContent="Offline application cache ready. Keep your original files.";}
    catch{status.textContent="Unable to enable offline cache. Local playback still works.";}
    finally{enable.disabled=disable.disabled=false;}
  });
  disable.addEventListener("click",async()=>{
    enable.disabled=disable.disabled=true;
    try{const reg=await navigator.serviceWorker.getRegistration();if(reg)await reg.unregister();for(const key of await caches.keys())if(key.startsWith("lisbook-shell-"))await caches.delete(key);status.textContent="Offline application cache removed. Your library is unchanged. Reload this page.";}
    catch{status.textContent="Could not clear offline cache.";}
    finally{enable.disabled=disable.disabled=false;}
  });
  navigator.serviceWorker.getRegistration().then(reg=>{if(reg?.active)status.textContent="Offline application cache enabled.";}).catch(()=>{});
});
