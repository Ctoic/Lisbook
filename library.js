"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const tr=window.LisbookI18n.t;
  const el=id=>document.getElementById(id), store=window.LisbookLibrary;
  const title=el("book-title"),author=el("book-author"),collection=el("book-collection"),files=el("book-files"),add=el("add-book"),message=el("library-message"),search=el("library-search"),filter=el("library-filter"),grid=el("library-books"),empty=el("library-empty"),count=el("library-count"),usage=el("library-storage");
  let books=[],documents=[],videos=[],busy=false,available=true,refreshGeneration=0;
  const initialFilter=new URLSearchParams(location.search).get("filter");if([...filter.options].some(o=>o.value===initialFilter))filter.value=initialFilter;const collectionFilter=el("library-collection"),sort=el("library-sort"),format=el("library-format");
  const initialFormat=new URLSearchParams(location.search).get("format");if([...format.options].some(o=>o.value===initialFormat))format.value=initialFormat;
  const videoInput=el("library-video-file"),videoImport=el("library-video-import");
  videoImport.addEventListener("click",()=>videoInput.click());
  videoInput.addEventListener("change",async()=>{
    const file=videoInput.files[0];videoInput.value="";if(!file||busy)return;
    if(!store.validVideo(file)){say(tr("video.invalid"));return;}
    busy=true;sync();
    try{const id=await store.videos.add(file);location.href="reader.html?video="+encodeURIComponent(id);}
    catch(error){say(tr(error.message==="video.library_limit"?"video.library_limit":"video.save_error"));}
    finally{busy=false;sync();}
  });
  const mode=(list)=>{grid.classList.toggle("list-view",list);el("library-grid").setAttribute("aria-pressed",String(!list));el("library-list").setAttribute("aria-pressed",String(list));try{localStorage.setItem("lisbook-library-view",list?"list":"grid");}catch{}};let list=false;try{list=localStorage.getItem("lisbook-library-view")==="list";}catch{}mode(list);el("library-grid").addEventListener("click",()=>mode(false));el("library-list").addEventListener("click",()=>mode(true));
  const toggle=el("toggle-import"),panel=el("import-panel");
  function setImportOpen(open){
    panel.hidden=!open;
    toggle.setAttribute("aria-expanded",String(open));
    toggle.querySelector(".ui-label").textContent=open?tr("common.close"):tr("web.copy.import_audio");
    window.LisbookIcons.set(toggle.querySelector("[data-lucide]"),open?"x":"headphones");
    (open?title:toggle).focus();
  }
  toggle.addEventListener("click",()=>setImportOpen(panel.hidden));
  panel.addEventListener("keydown",event=>{
    if(event.key==="Escape"){event.preventDefault();setImportOpen(false);}
  });
  function sync(){add.disabled=busy||!available||!title.value.trim()||!files.files.length;videoImport.disabled=busy;}
  function say(text){message.textContent=text;}
  function closeMenus(except=null,restoreFocus=false){
    for(const menu of grid.querySelectorAll(".library-card-menu[open]")){
      if(menu===except)continue;
      menu.open=false;
      if(restoreFocus)menu.querySelector("summary")?.focus({preventScroll:true});
    }
  }
  grid.addEventListener("click",event=>{
    const menu=event.target.closest(".library-card-menu");
    if(!menu)return;
    if(event.target.closest("summary"))closeMenus(menu);
    if(event.target.closest(".library-menu-items button")){
      menu.open=false;
      menu.querySelector("summary")?.focus({preventScroll:true});
    }
  },true);
  document.addEventListener("click",event=>{
    if(!event.target.closest(".library-card-menu"))closeMenus();
  });
  grid.addEventListener("keydown",event=>{
    if(event.key==="Escape"&&event.target.closest(".library-card-menu[open]")){
      event.preventDefault();event.stopPropagation();closeMenus(null,true);
    }
  });
  let activeDialog=null;
  function libraryDialog(title,{value=null,confirmLabel=tr("web.copy.save")}={}){
    if(activeDialog)return Promise.resolve(null);
    return new Promise(resolve=>{
      const dialog=document.createElement("dialog");activeDialog=dialog;dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-label",title);
      const heading=node("h2",title);dialog.append(heading);
      let input=null,result=null;if(value!==null){input=document.createElement("input");input.type="text";input.className="ui-field";input.value=String(value);input.maxLength=80;input.setAttribute("aria-label",tr("web.copy.collection"));dialog.append(input);}
      const actions=node("div","","actions ui-actions"),cancel=node("button",tr("common.cancel"),"ui-button"),ok=node("button",confirmLabel,"action ui-button ui-button--primary");cancel.type=ok.type="button";if(confirmLabel===tr("web.library.delete"))ok.classList.add("ui-button--danger");
      cancel.addEventListener("click",()=>dialog.close());ok.addEventListener("click",()=>{result=input?input.value:true;dialog.close();});
      actions.append(cancel,ok);dialog.append(actions);const trigger=document.activeElement;document.body.append(dialog);
      dialog.addEventListener("close",()=>{dialog.remove();activeDialog=null;if(trigger?.isConnected)trigger.focus();resolve(result);},{once:true});
      dialog.showModal();(input||cancel).focus();
    });
  }
  function node(tag,text,cls){const n=document.createElement(tag);n.textContent=text;if(cls)n.className=cls;return n;}
  function button(text,handler){const b=node("button",text,"ui-button");b.type="button";b.disabled=busy;b.addEventListener("click",handler);return b;}
  const thumbs=new Map();let thumbnailWork=Promise.resolve();function documentArt(mark,d){if(d.coverBlob){store.localCover(mark,d);return;}if(!/\.epub$/i.test(d.name)||!d.file)return;if(!thumbs.has(d.key)){const job=thumbnailWork.then(async()=>{try{const book=await window.LisbookWebReader.openEpub(d.file);const coverBlob=await book.cover();if(coverBlob)await store.documents.change(d.key,{coverBlob});return coverBlob;}catch{return null;}});thumbs.set(d.key,job);thumbnailWork=job.catch(()=>{});}thumbs.get(d.key).then(coverBlob=>{if(coverBlob&&mark.isConnected)store.localCover(mark,{coverBlob});});}
  function displayTitle(name){return name.replace(/\.(epub|pdf)$/i,"").replace(/\s*\([^)]*(?:z-library|z-lib|1lib)[^)]*\)/gi,"").replace(/_/g," ").trim()||name;}
  function render(){
    const q=search.value.trim().toLowerCase();
    const activity=store.activity(books);const active=collectionFilter.value;collectionFilter.replaceChildren(new Option(tr("web.copy.all_feminine"),""));for(const value of [...new Set([...books,...documents,...videos].map(b=>b.collection).filter(Boolean))].sort((a,b)=>a.localeCompare(b)))collectionFilter.add(new Option(value,value));collectionFilter.value=[...collectionFilter.options].some(o=>o.value===active)?active:"";const shown=books.filter(b=>(format.value==="all"||format.value==="audio")&&(filter.value!=="favorites"||b.favorite)&&(filter.value!=="downloaded"||b.source)&&(filter.value!=="imported"||!b.source)&&(filter.value!=="recent"||activity.get(b.id)?.position>0)&&(!collectionFilter.value||b.collection===collectionFilter.value)&&[b.title,b.author,b.collection].join(" ").toLowerCase().includes(q)).sort((a,b)=>sort.value==="title"?a.title.localeCompare(b.title):sort.value==="author"?String(a.author||"").localeCompare(String(b.author||"")):sort.value==="added"?b.created-a.created:(activity.get(b.id)?.updated||b.created)-(activity.get(a.id)?.updated||a.created));
    const docs=documents.filter(d=>{const kind=/\.pdf$/i.test(d.name)?"pdf":"epub";return (format.value==="all"||format.value===kind)&&(!collectionFilter.value||d.collection===collectionFilter.value)&&(filter.value!=="favorites"||d.favorite)&&filter.value!=="downloaded"&&(filter.value!=="recent"||d.lastRead)&&[d.name,d.collection].join(" ").toLowerCase().includes(q);}).sort((a,b)=>sort.value==="title"||sort.value==="author"?a.name.localeCompare(b.name):sort.value==="added"?b.updated-a.updated:(b.lastRead||b.updated)-(a.lastRead||a.updated));const clips=videos.filter(v=>(format.value==="all"||format.value==="video")&&(!collectionFilter.value||v.collection===collectionFilter.value)&&(filter.value!=="favorites"||v.favorite)&&filter.value!=="downloaded"&&(filter.value!=="recent"||store.videos.progress(v.id))&&[v.name,v.collection].join(" ").toLowerCase().includes(q)).sort((a,b)=>["title","author"].includes(sort.value)?a.name.localeCompare(b.name):sort.value==="added"?b.created-a.created:(store.videos.progress(b.id)?.updated||b.created)-(store.videos.progress(a.id)?.updated||a.created));grid.replaceChildren();empty.hidden=shown.length+docs.length+clips.length>0;count.textContent=tr("web.library.items",{shown:shown.length+docs.length+clips.length,total:books.length+documents.length+videos.length});
    const total=books.reduce((s,b)=>s+b.bytes,0)+documents.reduce((s,d)=>s+(d.file?.size||0),0)+videos.reduce((s,v)=>s+(v.file?.size||0),0);usage.textContent=tr("web.library.usage",{size:(total/1000000).toFixed(2)});
    for(const book of shown){
      const card=node("article","","library-card");
      const mark=node("div",book.title,"book-motif");mark.setAttribute("aria-hidden","true");store.localCover(mark,book);card.append(mark);
      card.append(node("h3",book.title),node("p",book.author||tr("web.library.unknown_author"),"muted"),node("p",(book.collection||tr("web.library.no_collection"))+" · "+tr("web.library.chapters",{count:book.files.length})+(book.source?" · "+tr("web.copy.offline"):""),"micro"));
      const progress=activity.get(book.id);card.append(node("p",progress?.position>0?tr("web.copy.resume_at",{position:store.clock(progress.position)}):"","resume-label"));const actions=node("div","","library-card-actions ui-actions"),link=node("a",progress?.position>0?tr("web.copy.resume"):tr("audio.play"),"action ui-button");
      link.href="player.html?book="+encodeURIComponent(book.id);actions.append(link);
      const fav=button(book.favorite?"♥":"♡",()=>mutate(()=>store.favorite(book.id),tr("web.library.favorite_changed")));fav.className="ui-icon-button";fav.setAttribute("aria-label",book.favorite?tr("web.library.unfavorite"):tr("web.library.favorite"));fav.title=fav.getAttribute("aria-label");window.LisbookIcons.set(fav,"heart",fav.title);
      fav.setAttribute("aria-pressed",String(book.favorite));
      const more=document.createElement("details");more.className="library-card-menu";const menu=node("summary","⋯","ui-icon-button");window.LisbookIcons.set(menu,"ellipsis-vertical",tr("web.library.options",{title:book.title}));const menuItems=node("div","","library-menu-items");more.append(menu,menuItems);menuItems.append(button(tr("web.library.edit_collection"),async()=>{const value=await libraryDialog(tr("web.library.collection_prompt"),{value:book.collection||""});if(value!==null)mutate(()=>store.setCollection(book.id,value),tr("web.library.collection_changed"));}),button(tr("web.library.delete_copy"),async()=>{if(await libraryDialog(tr("web.library.delete_confirm",{title:book.title}),{confirmLabel:tr("web.library.delete")}))mutate(()=>store.remove(book.id),tr("web.library.removed"));}));actions.append(fav,more);
      card.append(actions);grid.append(card);
    }
    for(const d of docs){const card=node("article","","library-card document-card"),kind=/\.pdf$/i.test(d.name)?"PDF":"EPUB",mark=node("div",kind,"book-motif");mark.setAttribute("aria-hidden","true");documentArt(mark,d);card.append(mark,node("h3",displayTitle(d.name)),node("p",kind+" · "+(d.collection||tr("web.library.no_collection")),"micro"));card.querySelector("h3").title=d.name;card.setAttribute("aria-label",d.name);card.append(node("p",d.lastRead?tr("web.copy.resume")+" · "+tr(kind==="PDF"?"web.copy.page_number":"web.copy.section_number",{number:store.documents.position(d.key)+1}):"","resume-label"));const actions=node("div","","library-card-actions ui-actions"),link=node("a",d.lastRead?tr("web.copy.resume"):tr("web.library.read"),"action ui-button");link.href="reader.html?saved="+encodeURIComponent(d.key);const fav=button(d.favorite?"♥":"♡",()=>mutate(()=>store.documents.change(d.key,{favorite:!d.favorite}),tr("web.library.favorite_changed")));fav.className="ui-icon-button";fav.setAttribute("aria-label",d.favorite?tr("web.library.unfavorite"):tr("web.library.favorite"));fav.setAttribute("aria-pressed",String(!!d.favorite));window.LisbookIcons.set(fav,"heart",fav.getAttribute("aria-label"));const more=document.createElement("details");more.className="library-card-menu";const menu=node("summary","⋯","ui-icon-button");window.LisbookIcons.set(menu,"ellipsis-vertical",tr("web.library.options",{title:d.name}));const menuItems=node("div","","library-menu-items");more.append(menu,menuItems);menuItems.append(button(tr("web.library.edit_collection"),async()=>{const value=await libraryDialog(tr("web.library.collection_prompt"),{value:d.collection||""});if(value!==null)mutate(()=>store.documents.change(d.key,{collection:value}),tr("web.library.collection_changed"));}));actions.append(link,fav,more);card.append(actions);grid.append(card);}
    for(const v of clips){
      const card=node("article","","library-card document-card"),mark=node("div",tr("web.copy.video"),"book-motif");
      mark.setAttribute("aria-hidden","true");card.setAttribute("aria-label",v.name);
      card.append(mark,node("h3",store.fileDisplayTitle(v.name)),node("p",tr("web.copy.video")+" · "+store.fileSizeLabel(v.file.size)+" · "+(v.collection||tr("web.library.no_collection")),"micro"));
      const progress=store.videos.progress(v.id);
      card.querySelector("h3").title=v.name;
      card.append(node("p",progress?.position>0?tr("web.copy.resume_at",{position:store.clock(progress.position)}):"","resume-label"));
      const actions=node("div","","library-card-actions ui-actions"),link=node("a",tr(progress?.position>0?"video.resume":"video.play"),"action ui-button");
      link.href="reader.html?video="+encodeURIComponent(v.id);window.LisbookIcons.prepend(link,"play");
      const fav=button(v.favorite?"♥":"♡",()=>mutate(()=>store.videos.change(v.id,{favorite:!v.favorite}),tr("web.library.favorite_changed")));
      fav.className="ui-icon-button";fav.setAttribute("aria-label",v.favorite?tr("web.library.unfavorite"):tr("web.library.favorite"));fav.setAttribute("aria-pressed",String(!!v.favorite));window.LisbookIcons.set(fav,"heart",fav.getAttribute("aria-label"));
      const more=document.createElement("details");more.className="library-card-menu";
      const menu=node("summary","⋯","ui-icon-button");window.LisbookIcons.set(menu,"ellipsis-vertical",tr("web.library.options",{title:v.name}));
      const menuItems=node("div","","library-menu-items");more.append(menu,menuItems);
      menuItems.append(button(tr("web.library.edit_collection"),async()=>{const value=await libraryDialog(tr("web.library.collection_prompt"),{value:v.collection||""});if(value!==null)mutate(()=>store.videos.change(v.id,{collection:value}),tr("web.library.collection_changed"));}),
        button(tr("web.library.delete_copy"),async()=>{if(await libraryDialog(tr("web.library.delete_confirm",{title:v.name}),{confirmLabel:tr("web.library.delete")}))mutate(()=>store.videos.remove(v.id),tr("web.library.removed"));}));
      actions.append(link,fav,more);card.append(actions);grid.append(card);
    }
  }
  async function refresh(){
    const current=++refreshGeneration;
    try{const data=await Promise.allSettled([store.list(),store.documents.list(),store.videos.list()]);if(current!==refreshGeneration)return;if(data.every(x=>x.status==="rejected"))throw Error("Stockage indisponible");books=data[0].status==="fulfilled"?data[0].value:[];documents=data[1].status==="fulfilled"?data[1].value:[];videos=data[2].status==="fulfilled"?data[2].value:[];if(data.some(x=>x.status==="rejected"))say(tr("web.library.partial_unavailable"));available=true;render();}
    catch{if(current!==refreshGeneration)return;available=false;say(tr("web.library.unavailable"));count.textContent=tr("web.library.unavailable_short");}
    sync();
  }
  async function mutate(op,success){
    if(busy)return;
    busy=true;sync();render();
    try{await op();say(success);}catch(error){say(error && error.name==="QuotaExceededError"?tr("web.library.quota"):tr("web.library.save_failed"));}
    finally{busy=false;await refresh();}
  }
  title.addEventListener("input",sync);files.addEventListener("change",sync);search.addEventListener("input",render);filter.addEventListener("change",render);collectionFilter.addEventListener("change",render);sort.addEventListener("change",render);format.addEventListener("change",render);
  add.addEventListener("click",async()=>{
    const chosen=[...files.files],name=title.value.trim();
    if(!name||!chosen.length||busy)return;
    if(chosen.some(file=>!store.validAudio(file)||file.size===0)){say(tr("web.library.invalid_audio"));return;}
    const bytes=chosen.reduce((s,file)=>s+file.size,0);
    if(bytes>500000000){say(tr("web.library.size_limit"));return;}
    const book={id:crypto.randomUUID?crypto.randomUUID():Date.now().toString(36)+"-"+Math.random().toString(36).slice(2),title:name,author:author.value.trim(),collection:collection.value.trim(),files:chosen,bytes,favorite:false,created:Date.now()};
    await mutate(async()=>{await store.add(book);title.value=author.value=collection.value=files.value="";},tr("web.library.saved"));
  });
  refresh();
});
