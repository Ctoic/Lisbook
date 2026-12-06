"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const core=window.__TAURI__?.core;
  if(!core||typeof core.invoke!=="function")return;
  const el=id=>document.getElementById(id),invoke=(name,args={})=>core.invoke(name,args);
  el("web-mode").hidden=true;el("native-mode").hidden=false;
  const status=el("workspace-status"),rootsNode=el("roots"),itemsNode=el("workspace-items"),audio=el("native-audio"),video=el("native-video");
  let roots=[],items=[],busy=false,page=0,selected=null,active=null,media=null,lastSaved=0,restoring=false,mediaEpoch=0;
  const size=40;
  const say=s=>{status.textContent=s;};
  const node=(tag,text,cls)=>{const n=document.createElement(tag);n.textContent=text;if(cls)n.className=cls;return n;};
  const btn=(label,handler)=>{const b=node("button",label,"ui-button");b.type="button";b.disabled=busy;b.addEventListener("click",handler);return b;};
  const ordered=(a,b)=>a.relative.localeCompare(b.relative,undefined,{numeric:true,sensitivity:"base"});
  function online(item){return item.available&&roots.some(r=>r.id===item.root_id&&r.online);}
  function render(){
    rootsNode.replaceChildren();el("root-empty").hidden=!!roots.length;
    for(const r of roots){
      const card=node("article","","workspace-root ui-row");card.append(node("h3",r.mode==="managed"?"Bibliothèque gérée":"Dossier lié"),node("p",r.path,"muted"),node("p",r.online?"Disponible":"Indisponible — index conservé","micro"));
      const scan=btn("Analyser le dossier",()=>action(async()=>say((await invoke("library_scan",{id:r.id}))+" fichiers indexés.")));scan.disabled=busy||!r.online;
      const controls=node("div","","actions ui-actions");
      window.LisbookIcons.prepend(scan,"rotate-cw");
      controls.append(scan);
      if(r.mode==="managed"){const add=btn("Importer dans la boîte de réception",()=>action(async()=>{const name=await invoke("import_media",{id:r.id});if(name===null){say("Importation annulée.");return;}say("Copie vérifiée : "+name);await invoke("library_scan",{id:r.id});}));add.disabled=busy||!r.online;window.LisbookIcons.prepend(add,"archive");controls.append(add);}
      card.append(controls);rootsNode.append(card);
    }
    const q=el("workspace-search").value.toLowerCase().trim(),filter=el("workspace-filter").value;
    const shown=items.filter(x=>(filter==="all"||filter==="favorites"&&x.favorite||filter===x.kind)&&[x.relative,x.collection,x.note].join(" ").toLowerCase().includes(q)).sort(ordered);
    page=Math.max(0,Math.min(page,Math.max(0,Math.ceil(shown.length/size)-1)));
    el("workspace-count").textContent=shown.length+" fichiers · page "+(page+1)+" sur "+Math.max(1,Math.ceil(shown.length/size));
    itemsNode.replaceChildren();
    for(const item of shown.slice(page*size,(page+1)*size)){
      const card=node("article","","workspace-item ui-row");card.append(node("h3",item.relative),node("p",item.kind.toUpperCase()+" · "+(item.bytes/1000000).toFixed(2)+" Mo · "+(online(item)?"Disponible":"Indisponible")+" · "+(item.collection||"Sans catégorie"),"micro"));
      const controls=node("div","","actions ui-actions");
      if(["audio","video"].includes(item.kind)){
        const play=btn("Ouvrir le lecteur",()=>open(item));play.dataset.action="play";play.disabled=busy||!online(item);window.LisbookIcons.prepend(play,"play");controls.append(play);
      }else{const openDoc=btn("Ouvrir avec l’application système",()=>action(async()=>{await invoke("open_document",{id:item.id});say("Ouvert dans la visionneuse système.");}));openDoc.disabled=busy||!online(item);const read=node("a","Lire dans Lisbook","action ui-button ui-button--primary");read.href="reader.html?id="+encodeURIComponent(item.id);window.LisbookIcons.prepend(read,"book-open");if(online(item))controls.append(read);controls.append(openDoc);}
      controls.append(btn(item.favorite?"★ Modifier les informations":"☆ Modifier les informations",()=>edit(item)));
      card.append(controls);itemsNode.append(card);
    }
    el("page-back").disabled=page===0;el("page-next").disabled=(page+1)*size>=shown.length;
  }
  async function refresh(){roots=await invoke("library_roots");items=await invoke("library_items");render();}
  async function action(fn){
    if(busy)return;busy=true;
    for(const id of ["managed","referenced","refresh-roots","export-meta","restore-meta","save-note"])el(id).disabled=true;
    render();
    try{await fn();await refresh();}catch(e){say("Opération impossible : "+String(e));}
    finally{busy=false;for(const id of ["managed","referenced","refresh-roots","export-meta","restore-meta","save-note"])el(id).disabled=false;render();}
  }
  for(const mode of ["managed","referenced"])el(mode).addEventListener("click",()=>action(async()=>{
    const id=await invoke("choose_root",{mode});
    if(id===null){say("Sélection du dossier annulée.");return;}
    say("Emplacement enregistré. Analyse…");
    const count=await invoke("library_scan",{id});say("Emplacement prêt. "+count+" fichiers indexés.");
  }));
  el("refresh-roots").addEventListener("click",()=>action(async()=>say("Emplacements actualisés.")));
  for(const id of ["workspace-search","workspace-filter"])el(id).addEventListener(id.endsWith("search")?"input":"change",()=>{page=0;render();});
  el("page-back").addEventListener("click",()=>{page--;render();});el("page-next").addEventListener("click",()=>{page++;render();});
  function edit(item){
    selected=item;el("editor").hidden=false;el("editor-title").textContent=item.relative;
    el("edit-favorite").checked=item.favorite;el("edit-collection").value=item.collection;el("edit-note").value=item.note;el("mark-position").disabled=active?.id!==item.id||!media;
    el("edit-collection").focus();el("editor").scrollIntoView({block:"nearest"});
  }
  el("cancel-note").addEventListener("click",()=>{selected=null;el("editor").hidden=true;});
  el("save-note").addEventListener("click",()=>action(async()=>{
    if(!selected)return;
    await invoke("save_annotation",{id:selected.id,favorite:el("edit-favorite").checked,collection:el("edit-collection").value,note:el("edit-note").value});
    selected=null;el("editor").hidden=true;say("Informations enregistrées.");
  }));
  el("mark-position").addEventListener("click",()=>{
    if(!selected||active?.id!==selected.id||!media)return;
    const sec=Math.floor(media.currentTime);
    el("edit-note").value=(el("edit-note").value+"\n["+Math.floor(sec/3600)+":"+String(Math.floor(sec/60)%60).padStart(2,"0")+":"+String(sec%60).padStart(2,"0")+"] ").slice(0,8000);
  });
  function save(force=false,finished=false){
    if(!active||!media||restoring||media.error||!Number.isFinite(media.duration)||!Number.isFinite(media.currentTime))return;
    if(!force&&Date.now()-lastSaved<3000)return;lastSaved=Date.now();
    const position=finished?0:Math.max(0,media.currentTime);
    const saving=active;saving.position=position;
    invoke("save_progress",{id:saving.id,position}).catch(()=>{el("media-state").textContent="Impossible d’enregistrer la position.";});
  }
  function close(){
    save(true);mediaEpoch++;active=null;media=null;restoring=false;
    for(const m of [audio,video]){m.pause();m.removeAttribute("src");m.load();m.hidden=true;}
    el("native-player").hidden=true;el("mark-position").disabled=true;
  }
  function open(item){
    close();active=item;media=item.kind==="audio"?audio:video;const current=media,epoch=mediaEpoch;
    el("native-player").hidden=false;current.hidden=false;el("media-title").textContent=item.relative;el("media-state").textContent="Chargement…";restoring=true;lastSaved=0;
    current.addEventListener("loadedmetadata",()=>{
      if(epoch!==mediaEpoch||media!==current)return;
      if(item.position>0&&item.position<current.duration)current.currentTime=item.position;
      restoring=false;el("media-state").textContent="Prêt. Appuyez sur Lecture.";
    },{once:true});
    current.src=core.convertFileSrc(String(item.id),"lisbook-media");
    el("native-player").scrollIntoView({block:"nearest"});
    el("mark-position").disabled=selected?.id!==item.id;
  }
  for(const m of [audio,video]){
    m.addEventListener("timeupdate",()=>{if(media===m)save();});
    m.addEventListener("pause",()=>{if(media===m&&!m.ended)save(true);});
    m.addEventListener("seeked",()=>{if(media===m)save(true);});
    m.addEventListener("ended",()=>{if(media===m)save(true,true);});
    m.addEventListener("error",()=>{if(media===m){restoring=false;el("media-state").textContent="Fichier indisponible ou codec non pris en charge.";}});
  }
  el("close-media").addEventListener("click",close);
  el("export-meta").addEventListener("click",()=>action(async()=>{const n=await invoke("export_metadata");say(n===null?"Exportation annulée.":n+" enregistrements exportés.");}));
  el("restore-meta").addEventListener("click",()=>{
    if(busy||document.getElementById("restore-confirm"))return;
    const dialog=node("dialog","");dialog.id="restore-confirm";dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-labelledby","restore-confirm-title");
    const title=node("h2","Restaurer les informations ?");title.id="restore-confirm-title";
    const text=node("p","Les notes et positions existantes des fichiers correspondants seront remplacées.");
    const controls=node("div","","actions ui-actions"),cancel=btn("Annuler",()=>dialog.close()),ok=btn("Restaurer",()=>{dialog.close();action(async()=>{const n=await invoke("restore_metadata");say(n===null?"Restauration annulée.":n+" enregistrements restaurés.");});});
    cancel.className="ui-button";ok.className="ui-button ui-button--primary";
    controls.append(cancel,ok);dialog.append(title,text,controls);document.body.append(dialog);dialog.addEventListener("close",()=>dialog.remove(),{once:true});dialog.showModal();cancel.focus();
  });
  const poll=setInterval(()=>{if(!busy&&!document.hidden&&!selected)refresh().catch(()=>{});},5000);
  window.addEventListener("pagehide",()=>{clearInterval(poll);save(true);});
  refresh().catch(e=>say("Bibliothèque indisponible : "+String(e)));
});
