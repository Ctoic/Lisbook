"use strict";
document.addEventListener("DOMContentLoaded",()=>{
 const tr=window.LisbookI18n.t;
  const enable=document.getElementById("offline-enable"),disable=document.getElementById("offline-disable"),status=document.getElementById("offline-status");
  if(!enable||!disable||!status)return;
  if(window.__TAURI__?.core||navigator.userAgent.includes("LisbookAndroid/")){enable.hidden=disable.hidden=true;status.textContent=tr("web.updates.included");return;}
  if(!("serviceWorker" in navigator)||!window.isSecureContext){enable.disabled=disable.disabled=true;status.textContent=tr("web.updates.secure_browser");return;}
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
    enable.disabled=disable.disabled=true;status.textContent=tr("web.updates.caching");
    try{const reg=await navigator.serviceWorker.register("service-worker.js");await waitActive(reg);status.textContent=tr("web.updates.cache_ready");}
    catch{status.textContent=tr("web.updates.cache_failed");}
    finally{enable.disabled=disable.disabled=false;}
  });
  disable.addEventListener("click",async()=>{
    enable.disabled=disable.disabled=true;
    try{const reg=await navigator.serviceWorker.getRegistration();if(reg)await reg.unregister();for(const key of await caches.keys())if(key.startsWith("lisbook-shell-"))await caches.delete(key);status.textContent=tr("web.updates.cache_cleared");}
    catch{status.textContent=tr("web.updates.clear_failed");}
    finally{enable.disabled=disable.disabled=false;}
  });
  navigator.serviceWorker.getRegistration().then(reg=>{if(reg?.active)status.textContent=tr("web.updates.cache_enabled");}).catch(()=>{});
});

document.addEventListener("DOMContentLoaded",()=>{
 const tr=window.LisbookI18n.t;
 const el=id=>document.getElementById(id),center=el("update-center");if(!center||navigator.userAgent.includes("LisbookAndroid/"))return;
 const status=el("update-status"),check=el("update-check"),open=el("update-open"),reload=el("update-reload"),automatic=el("update-auto"),install=el("update-install"),native=window.__TAURI__?.core;
 center.hidden=false;
 if(native){
  const channel=el("update-channel");let installed="",detectedTag="";
  el("update-channel-label").hidden=false;
  try{channel.value=localStorage.getItem("lisbook-update-channel")==="beta"?"beta":"stable";}catch{}
  const label=()=>el("update-version").textContent=(installed?"Version installée : "+installed+" · ":"")+"Canal "+(channel.value==="beta"?tr("web.updates.beta"):"stable")+" · Windows";
  label();native.invoke("installed_version").then(v=>{installed=v;label();}).catch(()=>{});
  channel.addEventListener("change",()=>{install.hidden=true;detectedTag="";try{localStorage.setItem("lisbook-update-channel",channel.value);}catch{}label();verify();});
  open.hidden=false;el("update-auto-label").hidden=false;
  open.addEventListener("click",()=>native.invoke("open_releases").catch(()=>{status.textContent=tr("web.updates.browser_error");}));
  async function verify(){if(check.disabled)return;check.disabled=channel.disabled=true;install.hidden=true;detectedTag="";const beta=channel.value==="beta";status.textContent=beta?tr("web.updates.checking_beta"):tr("web.updates.checking_stable");try{const info=await native.invoke("check_updates",{beta});install.hidden=!(info.available&&info.installer);detectedTag=info.available&&info.installer?info.latest:"";status.textContent=!info.latest?(beta?tr("web.updates.no_beta"):tr("web.updates.no_stable")):info.available?tr("web.updates.new_version",{version:info.latest})+(info.prerelease?(info.installer?" · "+tr("web.updates.signed_test"):" · "+tr("web.updates.unsigned_test")):". "+tr("web.updates.official_releases")):tr("web.updates.up_to_date");}catch{install.hidden=true;status.textContent=tr("web.updates.check_failed");}finally{check.disabled=channel.disabled=false;}}
  install.addEventListener("click",()=>{
   if(!detectedTag||check.disabled)return;const expectedTag=detectedTag,beta=channel.value==="beta";
   const dialog=document.createElement("dialog");dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-label",tr("web.updates.install"));
   const h=document.createElement("h2");h.textContent=tr("web.updates.install_version",{version:expectedTag});
   const p=document.createElement("p");p.textContent=(expectedTag.includes("-rc.")?tr("web.updates.beta_warning")+" ":"")+tr("web.updates.install_warning");
   const actions=document.createElement("div");actions.className="actions";const cancel=document.createElement("button"),ok=document.createElement("button");cancel.textContent=tr("common.cancel");ok.textContent=tr("web.updates.continue");ok.className="action";actions.append(cancel,ok);dialog.append(h,p,actions);document.body.append(dialog);
   cancel.onclick=()=>dialog.close();dialog.addEventListener("close",()=>dialog.remove(),{once:true});
   ok.onclick=async()=>{dialog.close();check.disabled=install.disabled=channel.disabled=true;status.textContent=tr("web.updates.verifying");try{await native.invoke("install_update",{beta,expectedTag});}catch{status.textContent=tr("web.updates.install_failed");}finally{check.disabled=install.disabled=channel.disabled=false;}};
   dialog.showModal();cancel.focus();
  });
  check.addEventListener("click",verify);
  try{automatic.checked=localStorage.getItem("lisbook-update-check")==="1";}catch{}
  automatic.addEventListener("change",()=>{try{localStorage.setItem("lisbook-update-check",automatic.checked?"1":"0");}catch{}if(automatic.checked)verify();});
  if(automatic.checked)verify();return;
 }
 el("update-version").textContent=tr("web.updates.web_version");
 if(!navigator.serviceWorker||!window.isSecureContext){check.disabled=true;status.textContent=tr("web.updates.unsupported_cache");return;}

 const worker=navigator.serviceWorker;let applying=false,hadController=!!worker.controller,registration=null;
 function waiting(){if(registration?.waiting&&hadController){reload.hidden=false;status.textContent=tr("web.updates.update_ready");return true;}return false;}
 function observe(reg){registration=reg;reg.addEventListener("updatefound",()=>{const candidate=reg.installing;if(candidate)candidate.addEventListener("statechange",()=>{if(candidate.state==="installed")waiting();});});waiting();}
 worker.addEventListener("message",event=>{if(event.data?.type==="LISBOOK_UPDATE_OTHER_TABS"){applying=false;reload.disabled=false;status.textContent=tr("web.updates.close_tabs"); }});
 worker.addEventListener("controllerchange",()=>{const previous=hadController;hadController=!!worker.controller;if(applying&&hadController){location.reload();return;}if(previous&&hadController){reload.hidden=false;status.textContent=tr("web.updates.active"); }});
 worker.getRegistration().then(reg=>{if(reg)observe(reg);}).catch(()=>{});
 reload.addEventListener("click",()=>{if(!registration?.waiting){location.reload();return;}applying=true;reload.disabled=true;status.textContent=tr("web.updates.activating");registration.waiting.postMessage({type:"LISBOOK_ACTIVATE_UPDATE"});setTimeout(()=>{if(applying){applying=false;reload.disabled=false;status.textContent=tr("web.updates.activation_failed"); }},15000);});
 check.addEventListener("click",async()=>{check.disabled=true;try{const reg=await worker.getRegistration();if(!reg){status.textContent=tr("web.updates.cache_off");return;}if(registration!==reg)observe(reg);if(waiting())return;status.textContent=tr("web.updates.checking_cache");await reg.update();if(!waiting())status.textContent=reg.installing?tr("web.updates.downloading"):tr("web.updates.no_update");}catch{status.textContent=tr("web.updates.offline_check_failed");}finally{check.disabled=false;}});
});
