"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const el=id=>document.getElementById(id),results=el("online-results"),status=el("online-status"),audio=el("online-audio");
  const native=window.__TAURI__?.core;
  if(navigator.userAgent.includes("LisbookAndroid/")){status.textContent="Utilisez le catalogue natif Android.";el("online-go").disabled=true;return;}
  let streamQueue=[],streamIndex=-1,streamBook=null;let catalogue=null,selectedTrigger=null,catalogueScroll=0,books=[],offset=0,hasNext=false,busy=false,field="title",q="",detail=false,last=0,chapterPage=0,downloadController=null,saved=new Set();
  const node=(tag,t,cls)=>{const n=document.createElement(tag);n.textContent=t;if(cls)n.className=cls;return n;};
  const btn=(t,f)=>{const n=node("button",t,"ui-button");n.type="button";n.addEventListener("click",f);return n;};
  function validated(raw){try{const u=new URL(raw);return u.protocol==="https:"&&!u.port&&!u.username&&!u.password&&!u.hash&&(u.hostname==="archive.org"||u.hostname.endsWith(".archive.org"))&&u.pathname.toLowerCase().endsWith(".mp3")?u.href:null;}catch{return null;}}
  const dock=el("online-player"),dockNav=document.querySelector(".app-nav"),slider=el("online-seek"),toggle=el("online-toggle");
  const elapsed=el("online-time"),duration=el("online-duration"),rewind=el("online-rewind"),forward=el("online-forward");
  let streamTrigger=null,artworkBook=null;
  function syncDockLayout(){
    if(dock.hidden)return;
    const navHeight=getComputedStyle(dockNav).position==="fixed"?dockNav.getBoundingClientRect().height:0;
    document.body.style.setProperty("--audio-nav-height",Math.ceil(navHeight)+"px");
    const space=Math.ceil(window.innerHeight-dock.getBoundingClientRect().top+12);
    document.body.style.setProperty("--audio-dock-space",space+"px");
  }
  const dockObserver=new ResizeObserver(syncDockLayout);
  dockObserver.observe(dock);
  dockObserver.observe(dockNav);
  window.addEventListener("resize",syncDockLayout);
  function hasDuration(){return streamIndex>=0&&Number.isFinite(audio.duration)&&audio.duration>0&&!audio.error;}
  function syncDock(){
    const valid=hasDuration();
    slider.disabled=!valid;
    toggle.disabled=streamIndex<0||!!audio.error;
    if(toggle.dataset.icon!==(audio.paused?"play":"pause"))window.LisbookIcons.set(toggle,audio.paused?"play":"pause",audio.paused?"Écouter":"Pause");
    if(!slider.matches(":active"))slider.value=valid?String(Math.round(1000*audio.currentTime/audio.duration)):"0";
    slider.style.setProperty("--seek-fill",Number(slider.value)/10+"%");
    const positionText=window.LisbookLibrary.clock(valid?audio.currentTime:0),durationText=window.LisbookLibrary.clock(valid?audio.duration:0);
    if(elapsed.textContent!==positionText)elapsed.textContent=positionText;
    if(duration.textContent!==durationText)duration.textContent=durationText;
    const description=positionText+" sur "+durationText;
    if(slider.getAttribute("aria-valuetext")!==description)slider.setAttribute("aria-valuetext",description);
  }
  function syncStream(){
    syncDock();
    el("online-track-prev").disabled=streamIndex<=0;
    el("online-track-next").disabled=streamIndex<0||streamIndex>=streamQueue.length-1;
    rewind.disabled=forward.disabled=!hasDuration();
  }
  toggle.addEventListener("click",()=>{if(audio.paused)audio.play().catch(()=>{});else audio.pause();});
  slider.addEventListener("input",()=>{
    if(hasDuration())audio.currentTime=Number(slider.value)/1000*audio.duration;
    syncDock();
  });
  for(const event of ["play","pause","timeupdate","seeked"])audio.addEventListener(event,syncDock);
  const streamProgressKey="lisbook.stream.session.v1";let pendingResume=null,lastProgressWrite=0;
  function streamProgress(){try{const saved=JSON.parse(sessionStorage.getItem(streamProgressKey)||"null");return saved&&typeof saved.book==="string"&&/^[1-9]\d{0,9}$/.test(saved.book)&&Number.isInteger(saved.chapter)&&saved.chapter>0&&saved.chapter<=1000&&Number.isFinite(saved.position)&&saved.position>=0?saved:null;}catch{return null;}}
  function saveStreamProgress(force=false){if(!streamBook||streamIndex<0||audio.error||audio.seeking||pendingResume||!Number.isFinite(audio.duration)||audio.duration<=0||!Number.isFinite(audio.currentTime)||(!force&&Date.now()-lastProgressWrite<2000))return;const chapter=streamQueue[streamIndex];if(!chapter||!Number.isInteger(Number(chapter.number))||audio.currentSrc!==validated(chapter.url))return;try{sessionStorage.setItem(streamProgressKey,JSON.stringify({book:String(streamBook.id),chapter:Number(chapter.number),title:String(streamBook.title||"Livre audio").slice(0,300),position:audio.ended?0:audio.currentTime}));lastProgressWrite=Date.now();}catch{}}
  audio.addEventListener("timeupdate",()=>saveStreamProgress());audio.addEventListener("pause",()=>saveStreamProgress(true));audio.addEventListener("seeked",()=>saveStreamProgress(true));window.addEventListener("pagehide",()=>saveStreamProgress(true));
  audio.addEventListener("loadedmetadata",()=>{const resume=pendingResume;pendingResume=null;if(resume&&resume.url===audio.currentSrc&&Number.isFinite(audio.duration)&&resume.position>0&&resume.position<audio.duration-0.1){try{audio.currentTime=resume.position;}catch{}}});
  function streamAt(index,resume=false){
    if(index<0||index>=streamQueue.length)return;
    saveStreamProgress(true);
    const chapter=streamQueue[index],url=validated(chapter.url);
    if(!url)return;
    streamIndex=index;
    const saved=resume?streamProgress():null;
    pendingResume=saved&&saved.book===String(streamBook.id)&&saved.chapter===Number(chapter.number)?{url,position:saved.position}:null;
    if(artworkBook!==streamBook){
      el("online-art").replaceChildren(artwork(streamBook));
      artworkBook=streamBook;
    }
    el("online-track").textContent=streamBook.title;
    el("online-track").title=streamBook.title;
    const chapterName="Chapitre "+(index+1)+"/"+streamQueue.length+" · "+chapter.title;
    el("online-chapter-name").textContent=chapterName;
    el("online-chapter-name").title=chapterName;
    dock.hidden=false;
    document.body.classList.add("dock-open");
    syncDockLayout();
    markActiveChapter();
    audio.src=url;
    audio.playbackRate=Number(el("online-speed").value);
    syncStream();
    audio.play().catch(()=>{if(!audio.error)status.textContent="Lecture non démarrée. Essayez le bouton Lecture ou le lien MP3 original.";});
  }
  function markActiveChapter(){for(const row of results.querySelectorAll(".online-chapter")){const active=!!streamBook&&row.dataset.book===String(streamBook.id)&&row.dataset.number===String(streamQueue[streamIndex]?.number);row.classList.toggle("chapter-active",active);if(active)row.setAttribute("aria-current","true");else row.removeAttribute("aria-current");}}
  function startStream(full,sections,c,trigger){
    saveStreamProgress(true);
    streamTrigger=trigger;
    streamBook=full;
    streamQueue=sections.slice();
    streamIndex=-1;
    streamAt(streamQueue.findIndex(chapter=>chapter.number===c.number),true);
  }
  el("online-track-prev").addEventListener("click",()=>streamAt(streamIndex-1));el("online-track-next").addEventListener("click",()=>streamAt(streamIndex+1));el("online-speed").addEventListener("change",()=>audio.playbackRate=Number(el("online-speed").value));function seek(delta){if(Number.isFinite(audio.duration)&&audio.duration>0)audio.currentTime=Math.max(0,Math.min(audio.duration,audio.currentTime+delta));}el("online-rewind").addEventListener("click",()=>seek(-15));el("online-forward").addEventListener("click",()=>seek(30));for(const name of ["loadedmetadata","durationchange","emptied","error"])audio.addEventListener(name,syncStream);audio.addEventListener("ended",()=>{saveStreamProgress(true);if(streamIndex+1<streamQueue.length)streamAt(streamIndex+1);});
  audio.addEventListener("error",()=>{const e=audio.error;if(e)status.textContent="Lecture indisponible (erreur média "+e.code+"). Essayez le lien MP3 original pour distinguer un problème de source ou de navigateur.";});
  function control(){el("online-loading").hidden=!busy;results.setAttribute("aria-busy",String(busy));el("online-cancel-download").hidden=!downloadController;el("online-search-panel").hidden=detail;el("online-pager").hidden=detail;el("online-go").disabled=busy;el("online-sort").disabled=busy||detail;el("online-prev").disabled=busy||detail||offset===0;el("online-next").disabled=busy||detail||!hasNext;}
  async function request(params){
    if(busy)return null;busy=true;control();status.textContent=params.id?"Chargement des chapitres…":"Vérification des livres audio…";
    try{const delay=Math.max(0,3500-(Date.now()-last));if(delay)await new Promise(r=>setTimeout(r,delay));last=Date.now();let data;if(native){data=await native.invoke("online_catalogue",{field:params.field||"title",q:params.q||"",offset:Number(params.offset||0),id:params.id||null});}else{const res=await fetch("api/librivox?"+new URLSearchParams(params),{signal:AbortSignal.timeout(35000)});if(!res.ok)throw Error("Unavailable");data=await res.json();}if(!Array.isArray(data.books))throw Error("Invalid response");if(!params.id)hasNext=typeof data.hasNext==="boolean"?data.hasNext:data.books.length===20;return data.books;}catch{status.textContent="Catalogue indisponible. Votre bibliothèque locale reste accessible hors ligne.";return null;}finally{busy=false;control();}
  }
  function artwork(book){
    const cover=node("div",book.title||"Sans titre","online-cover");const url=window.LisbookLibrary.coverURL(book.cover);
    if(url){const img=document.createElement("img");img.alt="";img.decoding="async";img.referrerPolicy="no-referrer";img.addEventListener("load",()=>cover.replaceChildren(img),{once:true});img.src=url;}
    return cover;
  }
  function render(){
    detail=false;results.classList.remove("detail-grid");results.replaceChildren();catalogue=node("div","","catalogue-grid editorial-grid");results.append(catalogue);const lang=el("online-language").value;
    const shown=books.filter(b=>!lang||b.language===lang);const order=el("online-sort").value;if(order==="title")shown.sort((x,y)=>String(x.title).localeCompare(String(y.title)));if(order==="author")shown.sort((x,y)=>String(x.author||"").localeCompare(String(y.author||"")));
    if(!shown.length)catalogue.append(node("p","Aucun livre trouvé. Essayez un autre titre ou auteur.","online-empty"));
    for(const b of shown){const card=node("article","","online-book");const cover=artwork(b);cover.setAttribute("aria-hidden","true");const pick=btn("",()=>open(b,pick));pick.className="catalogue-pick";pick.setAttribute("aria-label","Voir les chapitres : "+b.title);pick.setAttribute("aria-pressed","false");pick.append(cover);const info=node("div","","online-info");info.append(node("h2",b.title),node("p",b.author||"Auteur inconnu","muted"),node("p",b.language+" · "+b.duration,"micro"));pick.append(info);card.append(pick);catalogue.append(card);}
    status.textContent=shown.length+(native?" livres avec chapitres référencés · page ":" livres audio vérifiés · page ")+(offset/20+1)+(shown.length?"":" · Aucun audio confirmé. Réessayez ou changez de page.");control();
  }
  async function browse(){const list=await request({field,q,offset:String(offset)});if(list){books=list;render();}}
  async function open(book,trigger){
    if(busy)return;if(!detail)catalogueScroll=window.scrollY;const list=await request({id:book.id});if(!list)return;const full=list[0];if(!full||String(full.id)!==String(book.id)){status.textContent="Livre indisponible";return;}
    detail=true;selectedTrigger=trigger;catalogue?.querySelectorAll(".catalogue-pick").forEach(b=>b.setAttribute("aria-pressed",String(b===trigger)));chapterPage=0;await refreshSaved(full);showChapters(full);results.querySelector(".detail-back")?.focus({preventScroll:true});}
  async function refreshSaved(full){
    try{const book=await window.LisbookLibrary.get("librivox-"+full.id);saved=new Set(book?.chapterNumbers||[]);}catch{saved=new Set();}
  }
  async function directFile(chapter,signal,onProgress){
    const url=validated(chapter.url);if(!url)throw Error("Unsupported source");
    const response=await fetch(url,{credentials:"omit",referrerPolicy:"no-referrer",signal,cache:"no-store"});
    if(!response.ok||!validated(response.url)||!response.body)throw Error("Audio unavailable");
    const type=(response.headers.get("content-type")||"").toLowerCase();
    if(type&&!type.startsWith("audio/")&&!type.startsWith("application/octet-stream"))throw Error("Not an audio file");
    const total=Number(response.headers.get("content-length")||0),limit=100*1024*1024;
    if(total>limit)throw Error("Chapter exceeds 100 MiB");
    const reader=response.body.getReader(),chunks=[];let bytes=0;
    try{for(;;){const {done,value}=await reader.read();if(done)break;bytes+=value.byteLength;if(bytes>limit){await reader.cancel();throw Error("Chapter exceeds 100 MiB");}chunks.push(value);onProgress(bytes,total);}}finally{reader.releaseLock();}
    if(!bytes||(total>0&&bytes!==total))throw Error("Incomplete download");
    const blob=new Blob(chunks,{type:"audio/mpeg"}),header=new Uint8Array(await blob.slice(0,3).arrayBuffer());
    if(!(header[0]===73&&header[1]===68&&header[2]===51)&&!(header[0]===255&&(header[1]&224)===224))throw Error("Invalid MP3");
    return new File([blob],String(chapter.number).padStart(4,"0")+" - "+String(chapter.title||"Chapter").replace(/[\\/:*?"<>|\u0000-\u001f]/g,"_").slice(0,140)+".mp3",{type:"audio/mpeg"});
  }
  function asFile(chapter,blob){return new File([blob],String(chapter.number).padStart(4,"0")+" - "+String(chapter.title||"Chapter").replace(/[\\/:*?"<>|\u0000-\u001f]/g,"_").slice(0,140)+".mp3",{type:"audio/mpeg"});}
  async function downloadFile(full,chapter,signal,onProgress){
    if(native){onProgress(0,0);const bytes=await native.invoke("online_chapter",{id:full.id,number:chapter.number});if(signal.aborted)throw Error("Cancelled");const blob=new Blob([new Uint8Array(bytes)],{type:"audio/mpeg"});if(!blob.size||blob.size>104857600)throw Error("Invalid native audio");onProgress(blob.size,blob.size);return asFile(chapter,blob);}
    try{return await directFile(chapter,AbortSignal.any([signal,AbortSignal.timeout(45000)]),onProgress);}catch(e){if(signal.aborted)throw e;}
    const parts=[];let offset=0,total=0;onProgress(0,0);
    do{let response;for(let attempt=0;attempt<2;attempt++){try{response=await fetch("api/audio-chunk?"+new URLSearchParams({id:full.id,chapter:String(chapter.number),offset:String(offset)}),{signal:AbortSignal.any([signal,AbortSignal.timeout(45000)]),cache:"no-store"});if(response.status!==206)throw Error("Audio relay HTTP "+response.status);break;}catch(e){if(signal.aborted||attempt===1)throw e;await new Promise(r=>setTimeout(r,1200));}}
      const m=/^bytes (\d+)-(\d+)\/(\d+)$/.exec(response.headers.get("content-range")||"");if(!m||Number(m[1])!==offset||Number(m[3])>104857600||(total&&total!==Number(m[3])))throw Error("Invalid audio range");total=Number(m[3]);const bytes=await response.arrayBuffer();if(!bytes.byteLength||bytes.byteLength>1048576||bytes.byteLength!==Number(m[2])-offset+1||offset+bytes.byteLength>total)throw Error("Incomplete audio range");if(offset===0){const b=new Uint8Array(bytes);if(!(b[0]===73&&b[1]===68&&b[2]===51)&&!(b[0]===255&&(b[1]&224)===224))throw Error("Invalid MP3");}parts.push(bytes);offset+=bytes.byteLength;onProgress(offset,total);
    }while(offset<total);return asFile(chapter,new Blob(parts,{type:"audio/mpeg"}));
  }
  async function enableOffline(){
    if(native)return true;
    if(!navigator.serviceWorker||!window.isSecureContext)return false;
    try{
      await navigator.serviceWorker.register("service-worker.js");
      const reg=await Promise.race([navigator.serviceWorker.ready,new Promise(resolve=>setTimeout(()=>resolve(null),30000))]);
      if(navigator.storage?.persist)navigator.storage.persist().catch(()=>{});
      return !!reg?.active;
    }catch{return false;}
  }
  let downloadPrompt=null;
  function confirmDownload(count){
    if(downloadPrompt)return Promise.resolve(false);
    return new Promise(resolve=>{
      const trigger=document.activeElement;const d=document.createElement("dialog");downloadPrompt=d;d.className="lisbook-reader-dialog";d.setAttribute("aria-labelledby","download-dialog-title");
      const h=node("h2","Télécharger pour écouter hors ligne");h.id="download-dialog-title";
      const p=node("p",count===1?"Enregistrer ce chapitre sur cet appareil ?":"Enregistrer "+count+" chapitres manquants ? Jusqu’à 500 Mo par livre. Privilégiez le Wi-Fi.");
      const actions=node("div","","actions ui-actions"),cancel=btn("Annuler",()=>d.close("cancel")),ok=btn("Télécharger",()=>d.close("ok"));cancel.className="ui-button";ok.className="action ui-button ui-button--primary";actions.append(cancel,ok);d.append(h,p,actions);document.body.append(d);
      d.addEventListener("close",()=>{const accepted=d.returnValue==="ok";d.remove();downloadPrompt=null;if(trigger?.isConnected)trigger.focus({preventScroll:true});resolve(accepted);},{once:true});d.showModal();cancel.focus();
    });
  }
  async function save(full,chapters){
    if(busy||downloadController)return;
    if(!await confirmDownload(chapters.length))return;
    if(busy||downloadController)return;
    downloadController=new AbortController();busy=true;control();let done=0,message="";
    const offlineReady=enableOffline();
    try{
      const coverBlob=await window.LisbookLibrary.downloadCover(full.cover);
      for(const chapter of chapters){
        if(saved.has(chapter.number))continue;
        const signal=AbortSignal.any([downloadController.signal,AbortSignal.timeout(600000)]);
        const file=await downloadFile(full,chapter,signal,(bytes,total)=>{status.textContent="Téléchargement "+(done+1)+"/"+chapters.length+" · "+(bytes/1048576).toFixed(1)+" MiB"+(total?" / "+(total/1048576).toFixed(1)+" MiB":"");});
        if(downloadController.signal.aborted)throw Error("Cancelled");
        await window.LisbookLibrary.saveChapter({...full,coverBlob},chapter.number,file);saved.add(chapter.number);done++;
      }
      const ready=await offlineReady;
      message="Chapitre(s) enregistré(s) : "+done+". "+(ready?"Prêt pour l’écoute hors ligne.":"Activez le cache hors ligne dans Paramètres avant de vous déconnecter.");
    }catch(error){
      message=downloadController.signal.aborted?"Téléchargement annulé. Les chapitres terminés sont conservés.":error?.name==="QuotaExceededError"?"Stockage plein. Les chapitres terminés sont conservés." :error?.name==="TimeoutError"?"Délai de transfert dépassé. "+done+" chapitre(s) enregistré(s). Réessayez ou utilisez le lien MP3.":error instanceof TypeError?"Accès réseau ou CORS impossible. "+done+" chapitre(s) enregistré(s). Utilisez le lien MP3 original et l’import manuel.":"Échec du transfert : "+String(error?.message||"audio indisponible").slice(0,120)+". "+done+" chapitre(s) enregistré(s).";
    }finally{downloadController=null;busy=false;showChapters(full);status.textContent=message;control();}
  }
  async function importChapter(full,chapter,file){
    if(!file||busy)return;
    if(file.size===0||file.size>104857600||!window.LisbookLibrary.validAudio(file)){status.textContent="Choisissez un fichier audio de moins de 100 Mio.";return;}
    busy=true;control();try{await window.LisbookLibrary.saveChapter(full,chapter.number,file);saved.add(chapter.number);const ready=await enableOffline();showChapters(full);status.textContent="Chapitre enregistré dans Ma bibliothèque."+(ready?" Prêt pour l’écoute hors ligne.":" Activez le mode hors ligne dans Paramètres.");}catch(e){status.textContent="Impossible d’enregistrer le chapitre. Vérifiez l’espace disponible.";}finally{busy=false;control();}
  }
  function showChapters(full){
    const back=btn("Retour au catalogue",()=>{if(!busy){detail=false;results.classList.remove("detail-grid");results.replaceChildren(catalogue);control();status.textContent=catalogue.querySelectorAll(".online-book").length+" livres · page "+(offset/20+1);window.scrollTo(0,catalogueScroll);selectedTrigger?.setAttribute("aria-pressed","false");selectedTrigger?.focus({preventScroll:true});}});back.className="detail-back ui-button";window.LisbookIcons.prepend(back,"chevron-left");results.classList.add("detail-grid");
    const header=node("section","","book-detail-header ui-panel"),meta=node("div","","book-detail-meta");meta.append(node("h2",full.title),node("p",full.author,"muted"),node("p",full.language+" · "+full.duration,"micro"));header.append(artwork(full),meta);const summary=node("aside","","detail-summary"),chapters=node("section","","detail-chapters");summary.setAttribute("aria-label","Informations du livre");chapters.setAttribute("aria-label","Chapitres du livre");summary.append(header);const panel=node("div","","editorial-detail");panel.append(back,summary,chapters);results.replaceChildren(catalogue,panel);
    const sections=(Array.isArray(full.sections)?full.sections:[]).filter(c=>validated(c.url)&&Number.isInteger(c.number)&&c.number>0&&c.number<=1000);
    if(!sections.length){
      const notice=node("div","","online-empty ui-empty");notice.append(node("h3","Audio indisponible"),node("p","Aucun chapitre lisible pour le moment. L’enregistrement est peut-être incomplet ou la source indisponible."),btn("Retour au catalogue",()=>{books=books.filter(b=>b.id!==full.id);render();}));
      const official=node("a","Consulter la page officielle LibriVox","action secondary ui-button");official.href="https:"+String.fromCharCode(47,47)+"librivox.org/rss/"+encodeURIComponent(full.id);try{const u=new URL(full.official);if(u.protocol==="https:"&&u.hostname==="librivox.org"&&!u.username&&!u.password&&!u.port)official.href=u.href;}catch{}official.target="_blank";official.rel="noopener noreferrer";notice.append(official);chapters.append(notice);status.textContent="Aucun audio lisible trouvé";control();return;
    }
    const missing=sections.filter(c=>!saved.has(c.number));
    const toolbar=node("div","","actions ui-actions"),resume=streamProgress(),resumeChapter=resume&&resume.book===String(full.id)&&resume.position>0?sections.find(c=>Number(c.number)===resume.chapter):null;const listen=btn(resumeChapter?"Reprendre l’écoute":"Écouter",()=>startStream(full,sections,resumeChapter||sections[0],listen));listen.className="action ui-button ui-button--primary";window.LisbookIcons.prepend(listen,"play");toolbar.append(listen);const all=btn("Télécharger ("+missing.length+")",()=>save(full,missing));all.disabled=!missing.length;window.LisbookIcons.prepend(all,"download");toolbar.append(all);const lib=node("a","Bibliothèque","action secondary ui-button");lib.href="library.html";window.LisbookIcons.prepend(lib,"library-big");toolbar.append(lib);toolbar.classList.add("detail-actions");summary.append(toolbar);chapters.append(node("h2",sections.length+" chapitres","chapter-list-title ui-section-title"));
    for(const c of sections.slice(chapterPage*12,(chapterPage+1)*12)){
      const url=validated(c.url),card=node("article","","online-chapter ui-row");card.dataset.book=String(full.id);card.dataset.number=String(c.number);card.append(node("h3",c.number+". "+c.title));
      const actions=node("div","","actions chapter-actions ui-actions");const listenChapter=btn("Listen",()=>startStream(full,sections,c,listenChapter));listenChapter.className="ui-icon-button";window.LisbookIcons.set(listenChapter,"play","Écouter");actions.append(listenChapter);
      if(!saved.has(c.number)){const offline=btn("Écouter après téléchargement",async()=>{if(busy)return;await save(full,[c]);if(saved.has(c.number))location.href="player.html?book="+encodeURIComponent("librivox-"+full.id)+"&chapter="+encodeURIComponent(c.number);});offline.className="ui-icon-button";window.LisbookIcons.set(offline,"headphones","Écouter après téléchargement");actions.append(offline);}
      if(saved.has(c.number)){const link=node("a","Saved · play offline","action secondary ui-icon-button");link.href="player.html?book="+encodeURIComponent("librivox-"+full.id)+"&chapter="+encodeURIComponent(c.number);window.LisbookIcons.set(link,"headphones","Écouter hors ligne");actions.append(link);}else {const dl=btn("Download chapter",()=>save(full,[c]));dl.className="ui-icon-button";window.LisbookIcons.set(dl,"download","Télécharger le chapitre");actions.append(dl);}
      card.append(actions);
      const more=node("details","","chapter-source"),summary=node("summary","Source / import");more.append(summary);
      const source=node("a","Ouvrir la source MP3","action secondary ui-button");source.href=url;source.target="_blank";source.rel="noopener noreferrer";more.append(source);
      const label=node("label","Importer un chapitre déjà téléchargé");const input=document.createElement("input");input.type="file";input.className="ui-field";input.accept="audio/*,.mp3,.m4a,.m4b";input.addEventListener("change",()=>importChapter(full,c,input.files[0]));label.append(input);more.append(label);card.append(more);chapters.append(card);
    }
    if(sections.length>12){const pager=node("div","","actions ui-actions");const prev=btn("Previous chapters",()=>{if(!busy){chapterPage--;showChapters(full);}});prev.className="ui-icon-button";window.LisbookIcons.set(prev,"chevron-left","Chapitres précédents");prev.disabled=chapterPage===0;const next=btn("More chapters",()=>{if(!busy){chapterPage++;showChapters(full);}});next.className="ui-icon-button";window.LisbookIcons.set(next,"chevron-right","Chapitres suivants");next.disabled=(chapterPage+1)*12>=sections.length;pager.append(prev,node("span",(chapterPage+1)+" / "+Math.ceil(sections.length/12),"micro"),next);chapters.append(pager);}
    status.textContent=saved.size+" / "+sections.length+" chapitres enregistrés";markActiveChapter();control();window.scrollTo(0,0);
  }
  el("online-cancel-download").addEventListener("click",()=>downloadController?.abort());
  el("online-go").addEventListener("click",()=>{if(busy)return;offset=0;q=el("online-query").value.trim();field=el("online-field").value;browse();});
  el("online-query").addEventListener("keydown",e=>{if(e.key==="Enter")el("online-go").click();});
  el("online-language").addEventListener("change",()=>{if(!busy&&!detail&&books.length)render();});el("online-sort").addEventListener("change",()=>{if(!busy&&!detail)render();});
  el("online-prev").addEventListener("click",()=>{offset=Math.max(0,offset-20);browse();});
  el("online-next").addEventListener("click",()=>{offset+=20;browse();});
  if(native||navigator.onLine){const resumeId=new URLSearchParams(location.search).get("resume"),savedResume=streamProgress();if(resumeId&&savedResume?.book===resumeId){browse().then(()=>open({id:resumeId},null));}else browse();}else status.textContent="Vous êtes hors ligne. Connectez-vous pour découvrir les livres audio ou ouvrez votre bibliothèque.";
  el("online-close").addEventListener("click",()=>{
    const restoreFocus=dock.contains(document.activeElement);
    saveStreamProgress(true);
    pendingResume=null;
    audio.pause();
    audio.removeAttribute("src");
    audio.load();
    streamQueue=[];
    streamIndex=-1;
    streamBook=null;
    dock.hidden=true;
    document.body.classList.remove("dock-open");
    markActiveChapter();
    syncStream();
    if(restoreFocus){
      const target=streamTrigger?.getClientRects().length?streamTrigger:
        results.querySelector(detail?".detail-back":".catalogue-pick")||el("online-go");
      target.focus({preventScroll:true});
    }
    streamTrigger=null;
  });
});
