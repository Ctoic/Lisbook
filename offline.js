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

document.addEventListener("DOMContentLoaded",()=>{
 const el=id=>document.getElementById(id),center=el("update-center");if(!center||navigator.userAgent.includes("LisbookAndroid/"))return;
 const status=el("update-status"),check=el("update-check"),open=el("update-open"),reload=el("update-reload"),automatic=el("update-auto"),install=el("update-install"),native=window.__TAURI__?.core;
 center.hidden=false;
 if(native){
  el("update-version").textContent="Canal stable · Windows";
  native.invoke("installed_version").then(v=>el("update-version").textContent="Version installée : "+v+" · Canal stable").catch(()=>{});
  open.hidden=false;el("update-auto-label").hidden=false;
  open.addEventListener("click",()=>native.invoke("open_releases").catch(()=>{status.textContent="Impossible d’ouvrir le navigateur.";}));
  async function verify(){if(check.disabled)return;check.disabled=true;status.textContent="Recherche d’une version stable…";try{const info=await native.invoke("check_updates");install.hidden=!(info.available&&info.installer);status.textContent=!info.latest?"Aucune release stable disponible.":info.available?"Nouvelle version : "+info.latest+". Consultez les releases officielles.":"Vous disposez déjà de cette version ou d’une version plus récente.";}catch{install.hidden=true;status.textContent="Vérification indisponible. Réessayez avec Internet.";}finally{check.disabled=false;}}
  install.addEventListener("click",()=>{
   const dialog=document.createElement("dialog");dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-label","Installer la mise à jour");
   const h=document.createElement("h2");h.textContent="Installer la mise à jour ?";
   const p=document.createElement("p");p.textContent="Enregistrez vos notes et terminez votre lecture. Lisbook se fermera après la vérification et l’ouverture de l’installateur. Une signature incompatible sera refusée.";
   const actions=document.createElement("div");actions.className="actions";const cancel=document.createElement("button"),ok=document.createElement("button");cancel.textContent="Annuler";ok.textContent="Continuer";ok.className="action";actions.append(cancel,ok);dialog.append(h,p,actions);document.body.append(dialog);
   cancel.onclick=()=>dialog.close();dialog.addEventListener("close",()=>dialog.remove(),{once:true});
   ok.onclick=async()=>{dialog.close();check.disabled=install.disabled=true;status.textContent="Téléchargement et vérification de la signature…";try{await native.invoke("install_update");}catch{status.textContent="Installation refusée ou indisponible. Vérifiez la signature de votre version et consultez les releases officielles.";}finally{check.disabled=install.disabled=false;}};
   dialog.showModal();cancel.focus();
  });
  check.addEventListener("click",verify);
  try{automatic.checked=localStorage.getItem("lisbook-update-check")==="1";}catch{}
  automatic.addEventListener("change",()=>{try{localStorage.setItem("lisbook-update-check",automatic.checked?"1":"0");}catch{}if(automatic.checked)verify();});
  if(automatic.checked)verify();return;
 }
 el("update-version").textContent="Application Web · Cache hors ligne";
 if(!navigator.serviceWorker||!window.isSecureContext){check.disabled=true;status.textContent="Vérification du cache indisponible sur ce navigateur.";return;}
 const worker=navigator.serviceWorker;let available=false,hadController=!!worker.controller;
 function notify(){available=true;reload.hidden=false;status.textContent="Nouvelle version du cache détectée. Terminez votre lecture avant d’actualiser.";}
 worker.addEventListener("controllerchange",()=>{const previous=hadController;hadController=!!worker.controller;if(previous&&hadController)notify();});
 reload.addEventListener("click",()=>{if(available)location.reload();});
 check.addEventListener("click",async()=>{check.disabled=true;try{const reg=await worker.getRegistration();if(!reg){status.textContent="Mode hors ligne non activé. Le site charge les ressources en ligne.";return;}status.textContent="Vérification du cache…";if(reg.installing||reg.waiting)notify();await reg.update();if(reg.installing||reg.waiting)notify();if(!available)status.textContent="Aucune nouvelle version détectée pour le moment.";}catch{status.textContent="Vérification indisponible hors ligne.";}finally{check.disabled=false;}});
});
