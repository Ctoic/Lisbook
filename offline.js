"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const enable=document.getElementById("offline-enable"),disable=document.getElementById("offline-disable"),status=document.getElementById("offline-status");
  if(!enable||!disable||!status)return;
  if(window.__TAURI__?.core||navigator.userAgent.includes("LisbookAndroid/")){enable.hidden=disable.hidden=true;status.textContent="Les ressources sont déjà incluses dans l’application.";return;}
  if(!("serviceWorker" in navigator)||!window.isSecureContext){enable.disabled=disable.disabled=true;status.textContent="Le cache hors ligne nécessite un navigateur compatible et une connexion sécurisée.";return;}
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
    enable.disabled=disable.disabled=true;status.textContent="Enregistrement des ressources…";
    try{const reg=await navigator.serviceWorker.register("service-worker.js");await waitActive(reg);status.textContent="Cache hors ligne prêt. Conservez vos fichiers originaux.";}
    catch{status.textContent="Impossible d’activer le cache hors ligne. La lecture locale reste disponible.";}
    finally{enable.disabled=disable.disabled=false;}
  });
  disable.addEventListener("click",async()=>{
    enable.disabled=disable.disabled=true;
    try{const reg=await navigator.serviceWorker.getRegistration();if(reg)await reg.unregister();for(const key of await caches.keys())if(key.startsWith("lisbook-shell-"))await caches.delete(key);status.textContent="Cache hors ligne effacé. Votre bibliothèque est inchangée. Actualisez cette page.";}
    catch{status.textContent="Impossible d’effacer le cache hors ligne.";}
    finally{enable.disabled=disable.disabled=false;}
  });
  navigator.serviceWorker.getRegistration().then(reg=>{if(reg?.active)status.textContent="Cache hors ligne activé.";}).catch(()=>{});
});

document.addEventListener("DOMContentLoaded",()=>{
 const el=id=>document.getElementById(id),center=el("update-center");if(!center||navigator.userAgent.includes("LisbookAndroid/"))return;
 const status=el("update-status"),check=el("update-check"),open=el("update-open"),reload=el("update-reload"),automatic=el("update-auto"),install=el("update-install"),native=window.__TAURI__?.core;
 center.hidden=false;
 if(native){
  const channel=el("update-channel");let installed="",detectedTag="";
  el("update-channel-label").hidden=false;
  try{channel.value=localStorage.getItem("lisbook-update-channel")==="beta"?"beta":"stable";}catch{}
  const label=()=>el("update-version").textContent=(installed?"Version installée : "+installed+" · ":"")+"Canal "+(channel.value==="beta"?"Bêta":"stable")+" · Windows";
  label();native.invoke("installed_version").then(v=>{installed=v;label();}).catch(()=>{});
  channel.addEventListener("change",()=>{install.hidden=true;detectedTag="";try{localStorage.setItem("lisbook-update-channel",channel.value);}catch{}label();verify();});
  open.hidden=false;el("update-auto-label").hidden=false;
  open.addEventListener("click",()=>native.invoke("open_releases").catch(()=>{status.textContent="Impossible d’ouvrir le navigateur.";}));
  async function verify(){if(check.disabled)return;check.disabled=channel.disabled=true;install.hidden=true;detectedTag="";const beta=channel.value==="beta";status.textContent=beta?"Recherche de versions bêta et stables…":"Recherche d’une version stable…";try{const info=await native.invoke("check_updates",{beta});install.hidden=!(info.available&&info.installer);detectedTag=info.available&&info.installer?info.latest:"";status.textContent=!info.latest?(beta?"Aucune version bêta ou stable publiée.":"Aucune release stable disponible."):info.available?"Nouvelle version : "+info.latest+(info.prerelease?(info.installer?" · Version de test signée. Vérification requise avant installation.":" · Version de test. Installation vérifiée indisponible."):". Consultez les releases officielles."):"Vous disposez déjà de cette version ou d’une version plus récente.";}catch{install.hidden=true;status.textContent="Vérification indisponible. Réessayez avec Internet.";}finally{check.disabled=channel.disabled=false;}}
  install.addEventListener("click",()=>{
   if(!detectedTag||check.disabled)return;const expectedTag=detectedTag,beta=channel.value==="beta";
   const dialog=document.createElement("dialog");dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-label","Installer la mise à jour");
   const h=document.createElement("h2");h.textContent="Installer "+expectedTag+" ?";
   const p=document.createElement("p");p.textContent=(expectedTag.includes("-rc.")?"Cette version Bêta peut présenter des anomalies. ":"")+"Enregistrez vos notes et terminez votre lecture. Lisbook se fermera après la vérification et l’ouverture de l’installateur. Une signature incompatible sera refusée.";
   const actions=document.createElement("div");actions.className="actions";const cancel=document.createElement("button"),ok=document.createElement("button");cancel.textContent="Annuler";ok.textContent="Continuer";ok.className="action";actions.append(cancel,ok);dialog.append(h,p,actions);document.body.append(dialog);
   cancel.onclick=()=>dialog.close();dialog.addEventListener("close",()=>dialog.remove(),{once:true});
   ok.onclick=async()=>{dialog.close();check.disabled=install.disabled=channel.disabled=true;status.textContent="Téléchargement et vérification de la signature…";try{await native.invoke("install_update",{beta,expectedTag});}catch{status.textContent="Installation refusée ou indisponible. Vérifiez la signature de votre version et consultez les releases officielles.";}finally{check.disabled=install.disabled=channel.disabled=false;}};
   dialog.showModal();cancel.focus();
  });
  check.addEventListener("click",verify);
  try{automatic.checked=localStorage.getItem("lisbook-update-check")==="1";}catch{}
  automatic.addEventListener("change",()=>{try{localStorage.setItem("lisbook-update-check",automatic.checked?"1":"0");}catch{}if(automatic.checked)verify();});
  if(automatic.checked)verify();return;
 }
 el("update-version").textContent="Application Web · Cache hors ligne";
 if(!navigator.serviceWorker||!window.isSecureContext){check.disabled=true;status.textContent="Vérification du cache indisponible sur ce navigateur.";return;}

 const worker=navigator.serviceWorker;let applying=false,hadController=!!worker.controller,registration=null;
 function waiting(){if(registration?.waiting&&hadController){reload.hidden=false;status.textContent="Mise à jour prête. Fermez les autres onglets Lisbook et terminez votre lecture avant d’actualiser.";return true;}return false;}
 function observe(reg){registration=reg;reg.addEventListener("updatefound",()=>{const candidate=reg.installing;if(candidate)candidate.addEventListener("statechange",()=>{if(candidate.state==="installed")waiting();});});waiting();}
 worker.addEventListener("message",event=>{if(event.data?.type==="LISBOOK_UPDATE_OTHER_TABS"){applying=false;reload.disabled=false;status.textContent="Fermez les autres onglets Lisbook, puis réessayez."; }});
 worker.addEventListener("controllerchange",()=>{const previous=hadController;hadController=!!worker.controller;if(applying&&hadController){location.reload();return;}if(previous&&hadController){reload.hidden=false;status.textContent="Nouvelle version active. Vous pouvez actualiser cette page."; }});
 worker.getRegistration().then(reg=>{if(reg)observe(reg);}).catch(()=>{});
 reload.addEventListener("click",()=>{if(!registration?.waiting){location.reload();return;}applying=true;reload.disabled=true;status.textContent="Activation de la mise à jour…";registration.waiting.postMessage({type:"LISBOOK_ACTIVATE_UPDATE"});setTimeout(()=>{if(applying){applying=false;reload.disabled=false;status.textContent="Activation non confirmée. Réessayez."; }},15000);});
 check.addEventListener("click",async()=>{check.disabled=true;try{const reg=await worker.getRegistration();if(!reg){status.textContent="Mode hors ligne non activé. Le site charge les ressources en ligne.";return;}if(registration!==reg)observe(reg);if(waiting())return;status.textContent="Vérification du cache…";await reg.update();if(!waiting())status.textContent=reg.installing?"Téléchargement de la mise à jour…":"Aucune nouvelle version détectée pour le moment.";}catch{status.textContent="Vérification indisponible hors ligne.";}finally{check.disabled=false;}});
});
