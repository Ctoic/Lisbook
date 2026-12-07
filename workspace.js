"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const tr=window.LisbookI18n.t;
  const core=window.__TAURI__?.core;
  if(!core||typeof core.invoke!=="function")return;
  const el=id=>document.getElementById(id),invoke=(name,args={})=>core.invoke(name,args);
  el("web-mode").hidden=true;el("native-mode").hidden=false;
  const status=el("workspace-status"),rootsNode=el("roots"),itemsNode=el("workspace-items"),audio=el("native-audio"),video=el("native-video");
  const videoOptions=window.LisbookLibrary.videoOptions(video,el("native-player"),el("media-state"));
  let roots=[],items=[],busy=false,page=0,selected=null,active=null,media=null,lastSaved=0,restoring=false,mediaEpoch=0;
  const size=40;
  const say=s=>{status.textContent=s;};
  const node=(tag,text,cls)=>{const n=document.createElement(tag);n.textContent=text;if(cls)n.className=cls;return n;};
  const btn=(label,handler)=>{const b=node("button",label,"ui-button");b.type="button";b.disabled=busy;b.addEventListener("click",handler);return b;};
  const files=window.LisbookLibrary;
  const originalName=relative=>String(relative||"").split(/[\\/]/).pop()||String(relative||"");
  function displayName(el,relative){el.textContent=files.fileDisplayTitle(originalName(relative));el.title=relative;el.classList.add("imported-file-title");return el;}
  const mediaMeta=node("p","","micro imported-file-meta");el("media-title").after(mediaMeta);
  const mediaDetails=btn(tr("web.reader.file_details"),()=>{if(!active)return;const d=document.createElement("dialog");d.className="lisbook-reader-dialog";d.setAttribute("aria-label",tr("web.reader.file_details"));const h=node("h2",tr("web.reader.file_details")),name=node("p",active.relative,"imported-file-original"),meta=node("p",mediaMeta.textContent,"micro"),close=btn(tr("common.close"),()=>d.close());d.append(h,name,meta,close);document.body.append(d);d.addEventListener("close",()=>{d.remove();mediaDetails.focus();},{once:true});d.showModal();close.focus();});
  window.LisbookIcons.set(mediaDetails,"ellipsis-vertical",tr("web.reader.file_details"));mediaDetails.className="ui-icon-button";const mediaHeading=node("div","","imported-file-heading");el("media-title").before(mediaHeading);mediaHeading.append(el("media-title"),mediaDetails);mediaHeading.after(mediaMeta);
  const ordered=(a,b)=>a.relative.localeCompare(b.relative,undefined,{numeric:true,sensitivity:"base"});
  function online(item){return item.available&&roots.some(r=>r.id===item.root_id&&r.online);}
  function render(){
    rootsNode.replaceChildren();el("root-empty").hidden=!!roots.length;
    for(const r of roots){
      const card=node("article","","workspace-root ui-row");card.append(node("h3",r.mode==="managed"?tr("web.storage.managed"):tr("web.storage.linked")),node("p",r.path,"muted"),node("p",r.online?tr("web.storage.available"):tr("web.storage.index_preserved"),"micro"));
      const scan=btn(tr("web.storage.scan"),()=>action(async()=>say(tr("web.storage.indexed",{count:await invoke("library_scan",{id:r.id})}))));scan.disabled=busy||!r.online;
      const controls=node("div","","actions ui-actions");
      window.LisbookIcons.prepend(scan,"rotate-cw");
      controls.append(scan);
      if(r.mode==="managed"){const add=btn(tr("web.storage.import"),()=>action(async()=>{const name=await invoke("import_media",{id:r.id});if(name===null){say(tr("web.storage.import_cancelled"));return;}say(tr("web.storage.verified",{name}));await invoke("library_scan",{id:r.id});}));add.disabled=busy||!r.online;window.LisbookIcons.prepend(add,"archive");controls.append(add);}
      card.append(controls);rootsNode.append(card);
    }
    const q=el("workspace-search").value.toLowerCase().trim(),filter=el("workspace-filter").value;
    const shown=items.filter(x=>(filter==="all"||filter==="favorites"&&x.favorite||filter===x.kind)&&[x.relative,x.collection,x.note].join(" ").toLowerCase().includes(q)).sort(ordered);
    page=Math.max(0,Math.min(page,Math.max(0,Math.ceil(shown.length/size)-1)));
    el("workspace-count").textContent=tr("web.storage.page_count",{count:shown.length,page:page+1,total:Math.max(1,Math.ceil(shown.length/size))});
    itemsNode.replaceChildren();
    for(const item of shown.slice(page*size,(page+1)*size)){
      const card=node("article","","workspace-item ui-row");card.append(displayName(node("h3",""),item.relative),node("p",item.kind.toUpperCase()+" · "+files.fileSizeLabel(item.bytes)+" · "+(online(item)?tr("web.storage.available"):tr("web.storage.unavailable"))+" · "+(item.collection||tr("web.storage.uncategorised")),"micro"));
      const controls=node("div","","actions ui-actions");
      if(["audio","video"].includes(item.kind)){
        const play=btn(tr("web.storage.open_player"),()=>open(item));play.dataset.action="play";play.disabled=busy||!online(item);window.LisbookIcons.prepend(play,"play");controls.append(play);
      }else{const openDoc=btn(tr("web.storage.open_system"),()=>action(async()=>{await invoke("open_document",{id:item.id});say(tr("web.storage.opened_system"));}));openDoc.disabled=busy||!online(item);const read=node("a",tr("web.storage.read"),"action ui-button ui-button--primary");read.href="reader.html?id="+encodeURIComponent(item.id);window.LisbookIcons.prepend(read,"book-open");if(online(item))controls.append(read);controls.append(openDoc);}
      controls.append(btn(item.favorite?tr("web.storage.favorite_edit"):tr("web.storage.edit"),()=>edit(item)));
      card.append(controls);itemsNode.append(card);
    }
    el("page-back").disabled=page===0;el("page-next").disabled=(page+1)*size>=shown.length;
  }
  async function refresh(){roots=await invoke("library_roots");items=await invoke("library_items");render();}
  async function action(fn){
    if(busy)return;busy=true;
    for(const id of ["managed","referenced","refresh-roots","export-meta","restore-meta","save-note"])el(id).disabled=true;
    render();
    try{await fn();await refresh();}catch(e){say(tr("web.storage.operation_failed",{error:String(e)}));}
    finally{busy=false;for(const id of ["managed","referenced","refresh-roots","export-meta","restore-meta","save-note"])el(id).disabled=false;render();}
  }
  for(const mode of ["managed","referenced"])el(mode).addEventListener("click",()=>action(async()=>{
    const id=await invoke("choose_root",{mode});
    if(id===null){say(tr("web.storage.folder_cancelled"));return;}
    say(tr("web.storage.scanning"));
    const count=await invoke("library_scan",{id});say(tr("web.storage.location_ready",{count}));
  }));
  el("refresh-roots").addEventListener("click",()=>action(async()=>say(tr("web.storage.refreshed"))));
  for(const id of ["workspace-search","workspace-filter"])el(id).addEventListener(id.endsWith("search")?"input":"change",()=>{page=0;render();});
  el("page-back").addEventListener("click",()=>{page--;render();});el("page-next").addEventListener("click",()=>{page++;render();});
  function edit(item){
    selected=item;el("editor").hidden=false;displayName(el("editor-title"),item.relative);
    el("edit-favorite").checked=item.favorite;el("edit-collection").value=item.collection;el("edit-note").value=item.note;el("mark-position").disabled=active?.id!==item.id||!media;
    el("edit-collection").focus();el("editor").scrollIntoView({block:"nearest"});
  }
  el("cancel-note").addEventListener("click",()=>{selected=null;el("editor").hidden=true;});
  el("save-note").addEventListener("click",()=>action(async()=>{
    if(!selected)return;
    await invoke("save_annotation",{id:selected.id,favorite:el("edit-favorite").checked,collection:el("edit-collection").value,note:el("edit-note").value});
    selected=null;el("editor").hidden=true;say(tr("web.storage.saved"));
  }));
  el("mark-position").addEventListener("click",()=>{
    if(!selected||active?.id!==selected.id||!media)return;
    const sec=Math.floor(media.currentTime);
    el("edit-note").value=(el("edit-note").value+"\n["+Math.floor(sec/3600)+":"+String(Math.floor(sec/60)%60).padStart(2,"0")+":"+String(sec%60).padStart(2,"0")+"] ").slice(0,8000);
  });
  function save(force=false,finished=false){
    if(!active||!media||restoring||media.error||!Number.isFinite(media.duration)||!Number.isFinite(media.currentTime))return;
    if(!force&&Date.now()-lastSaved<3000)return;lastSaved=Date.now();
    const position=finished||media.ended?0:Math.max(0,media.currentTime);
    const saving=active;saving.position=position;
    invoke("save_progress",{id:saving.id,position}).catch(()=>{el("media-state").textContent=tr("web.storage.position_error");});
  }
  function close(){
    save(true);videoOptions.reset();mediaEpoch++;active=null;media=null;restoring=false;
    for(const m of [audio,video]){m.pause();m.removeAttribute("src");m.load();m.hidden=true;}
    el("native-player").hidden=true;el("mark-position").disabled=true;
  }
  function open(item){
    close();active=item;media=item.kind==="audio"?audio:video;const current=media,epoch=mediaEpoch;
    el("native-player").hidden=false;current.hidden=false;if(current===video){videoOptions.show();const clips=items.filter(x=>x.kind==="video"&&online(x)).sort(ordered);const index=clips.findIndex(x=>x.id===item.id);if(index>=0){const go=clip=>clip?()=>open(clip):null;videoOptions.neighbours(go(clips[index-1]),go(clips[index+1]));}}displayName(el("media-title"),item.relative);mediaMeta.textContent=[originalName(item.relative).match(/\.([a-z0-9]+)$/i)?.[1]?.toUpperCase()||item.kind.toUpperCase(),files.fileSizeLabel(item.bytes)].filter(Boolean).join(" · ");el("media-state").textContent=tr("common.loading");restoring=true;lastSaved=0;
    current.addEventListener("loadedmetadata",()=>{
      if(epoch!==mediaEpoch||media!==current)return;
      if(item.position>0&&item.position<current.duration)current.currentTime=item.position;
      restoring=false;el("media-state").textContent=tr("web.storage.ready");if(Number.isFinite(current.duration)&&current.duration>0)mediaMeta.textContent=[originalName(item.relative).match(/\.([a-z0-9]+)$/i)?.[1]?.toUpperCase()||item.kind.toUpperCase(),files.clock(current.duration),files.fileSizeLabel(item.bytes)].filter(Boolean).join(" · ");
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
    m.addEventListener("error",()=>{if(media===m){restoring=false;el("media-state").textContent=tr("web.storage.codec_error");}});
  }
  el("close-media").addEventListener("click",close);
  el("export-meta").addEventListener("click",()=>action(async()=>{const n=await invoke("export_metadata");say(n===null?tr("web.storage.export_cancelled"):tr("web.storage.exported",{count:n}));}));
  el("restore-meta").addEventListener("click",()=>{
    if(busy||document.getElementById("restore-confirm"))return;
    const dialog=node("dialog","");dialog.id="restore-confirm";dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-labelledby","restore-confirm-title");
    const title=node("h2",tr("web.storage.restore_title"));title.id="restore-confirm-title";
    const text=node("p",tr("web.storage.restore_warning"));
    const controls=node("div","","actions ui-actions"),cancel=btn(tr("common.cancel"),()=>dialog.close()),ok=btn(tr("web.storage.restore"),()=>{dialog.close();action(async()=>{const n=await invoke("restore_metadata");say(n===null?tr("web.storage.restore_cancelled"):tr("web.storage.restored",{count:n}));});});
    cancel.className="ui-button";ok.className="ui-button ui-button--primary";
    controls.append(cancel,ok);dialog.append(title,text,controls);document.body.append(dialog);dialog.addEventListener("close",()=>dialog.remove(),{once:true});dialog.showModal();cancel.focus();
  });
  const poll=setInterval(()=>{if(!busy&&!document.hidden&&!selected)refresh().catch(()=>{});},5000);
  window.addEventListener("pagehide",()=>{clearInterval(poll);close();});
  refresh().catch(e=>say(tr("web.storage.library_unavailable",{error:String(e)})));
});
