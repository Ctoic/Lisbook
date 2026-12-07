"use strict";
(() => {
  let pending;
  function open() {
    if (!pending) pending = new Promise((resolve,reject) => {
      const request = indexedDB.open("lisbook.library",1);
      request.onupgradeneeded = () => request.result.createObjectStore("books",{keyPath:"id"});
      request.onsuccess = () => {
        const db=request.result;
        db.onversionchange=()=>{db.close();pending=null;};
        resolve(db);
      };
      request.onerror=()=>reject(request.error);
      request.onblocked=()=>reject(new Error("Library database is blocked by another tab."));
    }).catch(error=>{pending=null;throw error;});
    return pending;
  }
  async function run(mode, operation) {
    const db=await open();
    return new Promise((resolve,reject)=>{
      const tx=db.transaction("books",mode);
      let result;
      tx.oncomplete=()=>resolve(result);
      tx.onerror=()=>reject(tx.error);
      tx.onabort=()=>reject(tx.error || new Error("Library transaction aborted."));
      try {
        const request=operation(tx.objectStore("books"));
        request.onsuccess=()=>{result=request.result;};
      } catch(error){tx.abort();reject(error);}
    });
  }
  const validAudio = file => file.type.startsWith("audio/") || /\.(mp3|m4a|m4b|ogg|wav|flac|aac|opus)$/i.test(file.name);
  function coverURL(raw){try{const u=new URL(raw);return u.protocol==="https:"&&!u.port&&!u.username&&!u.password&&!u.hash&&["archive.org","librivox.org"].some(h=>u.hostname===h||u.hostname.endsWith("."+h))?u.href:null;}catch{return null;}}
  const validCover=b=>b instanceof Blob&&b.size>0&&b.size<=2097152&&["image/jpeg","image/png","image/webp"].includes(b.type);
  async function downloadCover(raw){const url=coverURL(raw);if(!url)return null;try{
    const r=await fetch(url,{signal:AbortSignal.timeout(5000),credentials:"omit",referrerPolicy:"no-referrer",cache:"no-store"});const type=(r.headers.get("content-type")||"").split(";")[0];if(!r.ok||!coverURL(r.url)||!r.body||!["image/jpeg","image/png","image/webp"].includes(type)||Number(r.headers.get("content-length"))>2097152)return null;
    const reader=r.body.getReader(),chunks=[];let bytes=0;try{for(;;){const {done,value}=await reader.read();if(done)break;bytes+=value.byteLength;if(bytes>2097152){await reader.cancel();return null;}chunks.push(value);}}finally{reader.releaseLock();}
    const b=new Blob(chunks,{type});return validCover(b)?b:null;
  }catch{return null;}}
  function localCover(element,book){if(!validCover(book.coverBlob))return;const img=document.createElement("img"),url=URL.createObjectURL(book.coverBlob);img.alt="";img.addEventListener("load",()=>{element.replaceChildren(img);URL.revokeObjectURL(url);},{once:true});img.addEventListener("error",()=>URL.revokeObjectURL(url),{once:true});img.src=url;}
  function activity(books){const map=new Map();let entries=[];try{const h=JSON.parse(localStorage.getItem("lisbook.audio.progress.v1")||"null");if(h?.enabled!==false&&Array.isArray(h?.entries))entries=h.entries.filter(e=>e&&typeof e.key==="string"&&Number.isFinite(e.updated)&&Number.isFinite(e.position));}catch{}const byKey=new Map(entries.map(e=>[e.key,e]));for(const b of books){let recent;for(const file of b.files||[]){const entry=byKey.get(JSON.stringify([file.name,file.size,file.lastModified]));if(entry&&(!recent||entry.updated>recent.updated))recent=entry;}if(recent)map.set(b.id,recent);}return map;}
  const clock=seconds=>{const n=Math.max(0,Math.floor(seconds));return Math.floor(n/60)+":"+String(n%60).padStart(2,"0");};
  let documentsDb;
  function documentsOpen(){if(!documentsDb)documentsDb=new Promise((resolve,reject)=>{const r=indexedDB.open("lisbook.documents",1);r.onupgradeneeded=()=>r.result.createObjectStore("documents",{keyPath:"key"});r.onsuccess=()=>{r.result.onversionchange=()=>{r.result.close();documentsDb=null;};resolve(r.result);};r.onerror=()=>reject(r.error);r.onblocked=()=>reject(Error("Bibliothèque occupée"));}).catch(e=>{documentsDb=null;throw e;});return documentsDb;}
  async function documentsRun(mode,work){const db=await documentsOpen();return new Promise((resolve,reject)=>{const tx=db.transaction("documents",mode),s=tx.objectStore("documents");let value;tx.oncomplete=()=>resolve(value);tx.onerror=()=>reject(tx.error);tx.onabort=()=>reject(tx.error||Error("Transaction interrompue"));try{work(s,v=>value=v);}catch(e){tx.abort();reject(e);}});}
  const documents=Object.freeze({list:()=>documentsRun("readonly",(s,done)=>{s.getAll().onsuccess=e=>done(e.target.result);}),get:key=>documentsRun("readonly",(s,done)=>{s.get(key).onsuccess=e=>done(e.target.result);}),change:(key,patch)=>documentsRun("readwrite",(s,done)=>{s.get(key).onsuccess=e=>{const d=e.target.result;if(!d){if(patch.opened===true)return;tx.abort();return;}if(Object.hasOwn(patch,"favorite"))d.favorite=!!patch.favorite;if(Object.hasOwn(patch,"collection"))d.collection=String(patch.collection).trim().slice(0,80);if(patch.opened===true)d.lastRead=Date.now();if(validCover(patch.coverBlob))d.coverBlob=patch.coverBlob;s.put(d);done(d);};}),position:key=>{try{return Math.max(0,Number(localStorage.getItem("lisbook-position-"+key))||0);}catch{return 0;}}});
  // Separate bounded video storage: never mix large media with EPUB/PDF metadata or audio queues.
  let videoDb;
  const validVideo=file=>file instanceof File&&file.size>0&&(file.type.startsWith("video/")||/\.(mp4|m4v|webm|mkv)$/i.test(file.name));
  function videoOpen(){
    if(!videoDb)videoDb=new Promise((resolve,reject)=>{
      const req=indexedDB.open("lisbook.videos",1);
      req.onupgradeneeded=()=>req.result.createObjectStore("videos",{keyPath:"id"});
      req.onsuccess=()=>{const db=req.result;db.onversionchange=()=>{db.close();videoDb=null;};resolve(db);};
      req.onerror=()=>reject(req.error);req.onblocked=()=>reject(Error("Video database blocked"));
    }).catch(e=>{videoDb=null;throw e;});
    return videoDb;
  }
  async function videoRun(mode,work){
    const db=await videoOpen();
    return new Promise((resolve,reject)=>{
      const tx=db.transaction("videos",mode),store=tx.objectStore("videos");let value,failure;
      tx.oncomplete=()=>resolve(value);tx.onerror=()=>reject(failure||tx.error);tx.onabort=()=>reject(failure||tx.error||Error("Video transaction aborted"));
      const fail=e=>{failure=e;tx.abort();};
      try{work(store,v=>value=v,fail);}catch(e){fail(e);}
    });
  }
  // Progress is small metadata, not a rewrite of the stored video Blob.
  const videoProgressKey="lisbook.video.progress.v1";
  function videoHistory(){
    try{const data=JSON.parse(localStorage.getItem(videoProgressKey)||"{}");return data&&typeof data==="object"&&!Array.isArray(data)?data:{};}catch{return {};}
  }
  const validVideoId=id=>typeof id==="string"&&/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(id);
  function videoProgress(id,position,duration){
    if(!validVideoId(id))return null;
    const history=videoHistory();
    if(position===undefined){const item=history[id];return item&&Number.isFinite(item.position)&&Number.isFinite(item.duration)&&Number.isFinite(item.updated)?item:null;}
    if(!Number.isFinite(position)||!Number.isFinite(duration)||duration<=0)return null;
    history[id]={position:Math.min(duration,Math.max(0,position)),duration,updated:Date.now()};
    const bounded=Object.fromEntries(Object.entries(history).filter(([key,v])=>validVideoId(key)&&Number.isFinite(v?.updated)).sort((a,b)=>b[1].updated-a[1].updated).slice(0,30));
    localStorage.setItem(videoProgressKey,JSON.stringify(bounded));return bounded[id];
  }
  const videos=Object.freeze({
    progress:videoProgress,history:videoHistory,
    list:()=>videoRun("readonly",(s,done)=>{s.getAll().onsuccess=e=>done(e.target.result);}),
    get:id=>videoRun("readonly",(s,done)=>{s.get(id).onsuccess=e=>done(e.target.result);}),
    add:file=>videoRun("readwrite",(s,done,fail)=>{
      if(!validVideo(file)){fail(Error("video.invalid"));return;}
      if(file.size>500000000){fail(Error("video.library_limit"));return;}
      s.getAll().onsuccess=e=>{
        try{
          const all=e.target.result;
          if(all.length>=30||all.reduce((total,x)=>total+x.file.size,0)+file.size>500000000)throw Error("video.library_limit");
          const id=crypto.randomUUID();
          s.add({id,name:file.name.slice(0,300),file,created:Date.now(),favorite:false,collection:""});done(id);
        }catch(error){fail(error);}
      };
    }),
    remove:async id=>{await videoRun("readwrite",(s,done)=>{s.delete(id).onsuccess=()=>done(true);});try{const h=videoHistory();delete h[id];localStorage.setItem(videoProgressKey,JSON.stringify(h));}catch{}return true;},
    change:(id,patch)=>videoRun("readwrite",(s,done,fail)=>{s.get(id).onsuccess=e=>{
      const item=e.target.result;if(!item){fail(Error("Missing video"));return;}
      if(Object.hasOwn(patch,"favorite"))item.favorite=!!patch.favorite;
      if(Object.hasOwn(patch,"collection"))item.collection=String(patch.collection).trim().slice(0,80);
      s.put(item);done(item);
    };})
  });
  // Shared video options organism for browser and WebView2. All files remain local.
  function videoOptions(video,panel,status){
    const tr=window.LisbookI18n.t,bar=document.createElement("div");
    bar.className="video-options ui-actions";bar.hidden=true;
    const label=document.createElement("label");label.className="video-speed";
    const select=document.createElement("select");select.className="ui-field";select.setAttribute("aria-label",tr("web.copy.speed"));
    label.append(select);label.title=tr("web.copy.speed");
    for(const value of [.5,.75,1,1.25,1.5,2])select.add(new Option(value+"×",String(value)));
    select.value="1";select.addEventListener("change",()=>{video.playbackRate=Number(select.value);});
    video.addEventListener("ratechange",()=>{if([...select.options].some(o=>Number(o.value)===video.playbackRate))select.value=String(video.playbackRate);});
    const button=(key,action)=>{const b=document.createElement("button");b.type="button";b.className="ui-button";b.textContent=tr(key);b.addEventListener("click",action);return b;};
    const transport=document.createElement("div");transport.className="video-transport ui-actions";transport.hidden=true;
    const iconButton=(key,glyph,action)=>{const b=button(key,action);b.className="ui-icon-button";b.dataset.videoAction=key;
      window.LisbookIcons.set(b,glyph,tr(key));b.title=tr(key);return b;};
    const toggle=()=>{if(video.paused||video.ended){if(video.ended)video.currentTime=0;video.play().catch(()=>{status.textContent=tr("web.storage.codec_error");});}else video.pause();};
    const jump=delta=>{if(Number.isFinite(video.duration))video.currentTime=Math.max(0,Math.min(video.duration,video.currentTime+delta));};
    const back=iconButton("video.rewind","rotate-ccw",()=>jump(-10)),play=iconButton("video.play","play",toggle),forward=iconButton("video.forward","rotate-cw",()=>jump(10));
    play.classList.add("ui-button--primary","video-primary-action");
    let previousAction=null,nextAction=null;
    const previous=iconButton("video.previous","skip-back",()=>previousAction?.()),next=iconButton("video.next","skip-forward",()=>nextAction?.());
    previous.hidden=next.hidden=true;
    const scrub=document.createElement("input");scrub.type="range";scrub.min="0";scrub.max="1000";scrub.value="0";scrub.className="video-scrub";scrub.setAttribute("aria-label",tr("video.progress"));
    scrub.addEventListener("input",()=>{if(Number.isFinite(video.duration))video.currentTime=video.duration*Number(scrub.value)/1000;});
    const time=document.createElement("output");time.className="micro video-clock";
    const mute=iconButton("video.mute","volume-2",()=>{video.muted=!video.muted;});mute.dataset.videoAction="mute";
    const volume=document.createElement("input");volume.type="range";volume.min="0";volume.max="1";volume.step=".05";volume.value="1";volume.setAttribute("aria-label",tr("video.volume"));
    volume.addEventListener("input",()=>{video.volume=Number(volume.value);video.muted=false;});
    const loop=iconButton("video.loop","repeat",()=>{video.loop=!video.loop;sync();});loop.setAttribute("aria-pressed","false");
    const pip=iconButton("video.pip","picture-in-picture-2",async()=>{try{if(document.pictureInPictureElement===video)await document.exitPictureInPicture();else await video.requestPictureInPicture();}catch{status.textContent=tr("video.pip_error");}});
    pip.hidden=!document.pictureInPictureEnabled||typeof video.requestPictureInPicture!=="function";
    let lastPlaying=null,lastMuted=null;
    function sync(){
      const ready=video.readyState>=1&&!video.error,playing=!video.paused&&!video.ended,d=Number.isFinite(video.duration)?video.duration:0;
      back.disabled=forward.disabled=scrub.disabled=!ready||d<=0;play.disabled=!ready;
      if(playing!==lastPlaying){const key=playing?"audio.pause":"video.play";window.LisbookIcons.set(play,playing?"pause":"play",tr(key));play.title=tr(key);lastPlaying=playing;}
      scrub.value=String(d?Math.min(1000,Math.round(video.currentTime/d*1000)):0);time.textContent=clock(video.currentTime)+" / "+clock(d);
      volume.value=String(video.volume);if(video.muted!==lastMuted){window.LisbookIcons.set(mute,video.muted?"volume-x":"volume-2",tr(video.muted?"video.unmute":"video.mute"));lastMuted=video.muted;}mute.setAttribute("aria-pressed",String(video.muted));loop.setAttribute("aria-pressed",String(video.loop));
    }
    for(const event of ["loadedmetadata","timeupdate","play","pause","ended","volumechange","error","emptied"])video.addEventListener(event,sync);
    const transportButtons=document.createElement("div");transportButtons.className="video-transport-buttons";transportButtons.append(previous,back,play,forward,next);
    const timeline=document.createElement("div");timeline.className="video-timeline";timeline.append(scrub,time);transport.append(timeline,transportButtons);
    panel.addEventListener("keydown",event=>{
      if(event.altKey||event.ctrlKey||event.metaKey||event.shiftKey||transport.hidden||event.target.closest("input,select,button,textarea,a")||event.target===video)return;
      if(event.key===" "){event.preventDefault();toggle();}
      else if(event.key==="ArrowLeft"||event.key==="ArrowRight"){event.preventDefault();jump(event.key==="ArrowLeft"?-10:10);}
      else if(event.key.toLowerCase()==="m"){video.muted=!video.muted;}
      else if(event.key.toLowerCase()==="f"){event.preventDefault();full.click();}
    });
    panel.tabIndex=0;
    const file=document.createElement("input");file.type="file";file.accept=".vtt,text/vtt";file.hidden=true;
    let track=null,url=null,generation=0;
    function clearTrack(){generation++;if(track){track.track.mode="disabled";track.remove();track=null;}if(url){URL.revokeObjectURL(url);url=null;}file.value="";remove.hidden=true;}
    const add=iconButton("video.add_subtitles","captions",()=>file.click());
    const remove=iconButton("video.remove_subtitles","x",clearTrack);remove.hidden=true;
    file.addEventListener("change",async()=>{
      const chosen=file.files[0];clearTrack();const token=generation;
      if(!chosen)return;
      try{
        if(chosen.size>1048576||!chosen.name.toLowerCase().endsWith(".vtt"))throw Error();
        const text=await chosen.text();if(!/^\uFEFF?WEBVTT(?:[ \t][^\r\n]*)?(?:\r?\n|$)/.test(text))throw Error();
        if(token!==generation||bar.hidden)return;
        url=URL.createObjectURL(new Blob([text],{type:"text/vtt"}));track=document.createElement("track");
        track.kind="subtitles";track.srclang="und";track.label=tr("video.subtitles");track.src=url;track.default=true;
        track.addEventListener("error",()=>{if(token===generation)status.textContent=tr("video.subtitle_error");});
        video.append(track);track.track.mode="showing";remove.hidden=false;
      }catch{if(token===generation)status.textContent=tr("video.subtitle_error");}
    });
    const fullTitle=document.createElement("div");fullTitle.className="video-full-title";fullTitle.hidden=true;panel.prepend(fullTitle);
    const nativeVideoShell=navigator.userAgent.includes("LisbookAndroid/")&&location.origin==="https://appassets.androidplatform.net"&&panel.id==="reader-video-panel";
    let viewportFull=false,fullPending=false,hideTimer=0,keyboardMode=false;
    const fullActive=()=>viewportFull||document.fullscreenElement===panel;
    function cancelHide(){clearTimeout(hideTimer);hideTimer=0;}
    function keepControls(){cancelHide();panel.classList.remove("video-controls-hidden");}
    function canHide(){return fullActive()&&!video.paused&&!video.ended&&!video.error&&!menu.open&&!(keyboardMode&&panel.contains(document.activeElement));}
    function hideWhenReady(){
      hideTimer=0;
      if(!canHide())return;
      // Short buffering/seek transitions, including loop boundaries, must not
      // restart the inactivity deadline. Wait for playable data if necessary.
      if(video.readyState<3){hideTimer=setTimeout(hideWhenReady,250);return;}
      if(panel.contains(document.activeElement)&&document.activeElement!==panel)panel.focus({preventScroll:true});
      panel.classList.add("video-controls-hidden");
    }
    function scheduleHide(){keepControls();if(canHide())hideTimer=setTimeout(hideWhenReady,3000);}
    function resumeHide(){if(!hideTimer&&!panel.classList.contains("video-controls-hidden")&&canHide())hideTimer=setTimeout(hideWhenReady,3000);}
    function closeMenu(){menu.open=false;}
    function fullscreenTitle(){const title=document.getElementById(panel.id==="native-player"?"media-title":"reader-title");fullTitle.textContent=title?.textContent||tr("web.copy.video");fullTitle.title=title?.title||fullTitle.textContent;}
    function updateFull(){
      const active=fullActive();window.LisbookIcons.set(full,active?"minimize":"maximize",tr(active?"video.exit_fullscreen":"video.fullscreen"));full.setAttribute("aria-pressed",String(active));panel.classList.toggle("video-immersive",active);fullTitle.hidden=!active;closeMenu();if(active){fullscreenTitle();scheduleHide();}else keepControls();
    }
    function viewportFullscreen(value){
      if(viewportFull===value)return;
      viewportFull=value;panel.classList.toggle("video-viewport-fullscreen",value);document.body.classList.toggle("video-fullscreen-active",value);
      if(nativeVideoShell)location.assign(location.origin+"/reader-shell/video-fullscreen/"+(value?"on":"off"));
      updateFull();
    }
    const full=iconButton("video.fullscreen","maximize",async()=>{
      if(fullPending)return;fullPending=true;
      try{
        if(viewportFull)viewportFullscreen(false);
        else if(document.fullscreenElement===panel)await document.exitFullscreen();
        else if(nativeVideoShell)viewportFullscreen(true);
        else if(document.fullscreenEnabled&&panel.requestFullscreen){try{await panel.requestFullscreen();}catch{if(!bar.hidden)viewportFullscreen(true);}}
        else viewportFullscreen(true);
      }catch{status.textContent=tr("video.fullscreen_error");}finally{fullPending=false;updateFull();}
    });
    document.addEventListener("fullscreenchange",updateFull);
    document.addEventListener("keydown",event=>{if(event.key==="Escape"&&menu.open){event.preventDefault();event.stopPropagation();closeMenu();more.focus();}else if(event.key==="Escape"&&viewportFull){event.preventDefault();viewportFullscreen(false);full.focus();}});
    panel.addEventListener("lisbook-exit-video-fullscreen",()=>{if(viewportFull)viewportFullscreen(false);});
    const menu=document.createElement("details");menu.className="video-extra";
    const more=document.createElement("summary");more.className="ui-icon-button";window.LisbookIcons.set(more,"ellipsis-vertical",tr("web.copy.playback_options"));
    const extras=document.createElement("div");extras.className="video-extra-panel";
    const volumeGroup=document.createElement("label");volumeGroup.className="video-extra-volume";volumeGroup.append(document.createTextNode(tr("video.volume")),volume);
    const menuAction=(element,key)=>{const text=document.createElement("span");text.textContent=tr(key);element.append(text);element.classList.add("video-extra-action");element.addEventListener("click",()=>{closeMenu();scheduleHide();});};
    menuAction(remove,"video.remove_subtitles");menuAction(pip,"video.pip");
    extras.append(volumeGroup,remove,pip);menu.append(more,extras);
    menu.addEventListener("toggle",()=>{if(menu.open)keepControls();else scheduleHide();});
    document.addEventListener("pointerdown",event=>{if(menu.open&&!menu.contains(event.target))closeMenu();});
    panel.addEventListener("pointerdown",event=>{keyboardMode=false;if(event.target!==video)scheduleHide();});
    panel.addEventListener("pointermove",event=>{if(event.pointerType==="mouse"&&fullActive()){keyboardMode=false;scheduleHide();}});
    panel.addEventListener("keydown",()=>{keyboardMode=true;keepControls();});
    panel.addEventListener("focusout",event=>{if(!panel.contains(event.relatedTarget))scheduleHide();});
    video.addEventListener("click",()=>{if(fullActive()){if(panel.classList.contains("video-controls-hidden"))scheduleHide();else if(!video.paused){keepControls();panel.classList.add("video-controls-hidden");}}else toggle();});
    for(const event of ["play","playing","canplay"])video.addEventListener(event,resumeHide);
    for(const event of ["pause","ended","error","emptied"])video.addEventListener(event,keepControls);
    bar.append(mute,loop,label,add,full,menu,file);video.after(transport,bar);video.removeAttribute("controls");updateFull();sync();
    return Object.freeze({
      show(){bar.hidden=false;transport.hidden=false;sync();},
      neighbours(before,after){previousAction=typeof before==="function"?before:null;nextAction=typeof after==="function"?after:null;previous.hidden=!previousAction;next.hidden=!nextAction;},
      reset(){keyboardMode=false;closeMenu();keepControls();if(viewportFull)viewportFullscreen(false);previousAction=nextAction=null;previous.hidden=next.hidden=true;clearTrack();video.playbackRate=1;video.loop=false;select.value="1";bar.hidden=true;transport.hidden=true;if(document.pictureInPictureElement===video&&document.exitPictureInPicture)document.exitPictureInPicture().catch(()=>{});if(document.fullscreenElement===panel)document.exitFullscreen().catch(()=>{});}
    });
  }
  // Android owns its embedded reader's appearance; Web/Windows own theirs.
  const nativeShell=navigator.userAgent.includes("LisbookAndroid/"),appearanceKey="lisbook-app-theme",appearanceDefault="system";
  let nativeTheme=null;
  const systemAppearance=matchMedia("(prefers-color-scheme: light)");
  const normalizeAppearance=value=>["dark","light","system"].includes(value)?value:appearanceDefault;
  let appearance=appearanceDefault;
  try{appearance=normalizeAppearance(localStorage.getItem(appearanceKey));}catch{}
  function applyAppearance(value){
    appearance=normalizeAppearance(value);
    document.documentElement.dataset.appTheme=nativeTheme||(appearance==="system"?(systemAppearance.matches?"light":"dark"):appearance);
    const picker=document.getElementById("app-theme");if(picker)picker.value=appearance;
  }
  if(nativeShell)window.LisbookAppearance=Object.freeze({setNativeTheme:value=>{if(value==="light"||value==="dark"){nativeTheme=value;applyAppearance(appearance);}}});
  applyAppearance(appearance);
  systemAppearance.addEventListener("change",()=>{if(appearance==="system")applyAppearance(appearance);});
  window.addEventListener("storage",event=>{if(event.key===appearanceKey||event.key===null){let value;try{value=localStorage.getItem(appearanceKey);}catch{}applyAppearance(value);}});
  document.addEventListener("DOMContentLoaded",()=>{
    const picker=document.getElementById("app-theme");if(!picker)return;
    picker.value=appearance;
    picker.addEventListener("change",()=>{applyAppearance(picker.value);try{localStorage.setItem(appearanceKey,appearance);}catch{document.getElementById("appearance-status").textContent=window.LisbookI18n?.t("settings.save_error")||"Préférence non enregistrée."; }});
  });
  // Presentation only: never rename the underlying imported file or change its identity.
  function fileDisplayTitle(name){
    const raw=String(name||"");return raw.replace(/\.(pdf|epub|mp4|m4v|webm|mkv|mp3|m4a|wav|ogg|flac|aac)$/i,"").replace(/\s*\([^)]*(?:z-library|z-lib|1lib)[^)]*\)/gi,"").replace(/_+/g," ").replace(/\s+/g," ").trim()||raw;
  }
  function fileSizeLabel(bytes){
    if(!Number.isFinite(bytes)||bytes<=0)return "";
    const [unit,divisor]=bytes>=1000000000?["gigabyte",1000000000]:bytes>=1000000?["megabyte",1000000]:bytes>=1000?["kilobyte",1000]:["byte",1];
    return new Intl.NumberFormat(document.documentElement.lang||"fr",{style:"unit",unit,unitDisplay:"short",maximumFractionDigits:1}).format(bytes/divisor);
  }
  window.LisbookLibrary=Object.freeze({
    fileDisplayTitle,fileSizeLabel,
    documents,videos,validVideo,videoOptions,
    activity,clock,
    async setCollection(id,value){const db=await open();return new Promise((resolve,reject)=>{const tx=db.transaction("books","readwrite"),store=tx.objectStore("books"),req=store.get(id);req.onsuccess=()=>{if(req.result){req.result.collection=String(value).trim().slice(0,80);store.put(req.result);}};tx.oncomplete=()=>resolve();tx.onerror=()=>reject(tx.error);tx.onabort=()=>reject(tx.error||Error("Collection non enregistrée"));});},
    coverURL,downloadCover,localCover,
    list:()=>run("readonly",store=>store.getAll()),
    get:id=>run("readonly",store=>store.get(id)),
    add:book=>run("readwrite",store=>store.add(book)),
    remove:id=>run("readwrite",store=>store.delete(id)),
    async saveChapter(book,number,file){
      if(!/^[1-9]\d{0,9}$/.test(String(book.id))||!Number.isInteger(number)||number<1||number>1000||!validAudio(file)||file.size===0||file.size>104857600)throw Error("Invalid chapter");
      const db=await open(),id="librivox-"+book.id;
      return new Promise((resolve,reject)=>{
        const tx=db.transaction("books","readwrite"),store=tx.objectStore("books"),request=store.get(id);let failure;
        tx.oncomplete=()=>resolve(id);tx.onerror=()=>reject(failure||tx.error);tx.onabort=()=>reject(failure||tx.error||Error("Save aborted"));
        request.onsuccess=()=>{
          try{
            const old=request.result;
            const items=(old?.files||[]).map((f,i)=>({number:old.chapterNumbers[i],file:f})).filter(x=>x.number!==number);
            items.push({number,file});items.sort((a,b)=>a.number-b.number);
            const bytes=items.reduce((sum,x)=>sum+x.file.size,0);
            if(bytes>500000000)throw Error("Book exceeds 500 MB local storage limit");
            store.put({id,title:String(book.title).slice(0,300),author:String(book.author||"").slice(0,300),collection:old?.collection??"LibriVox",source:"LibriVox / Internet Archive",chapterNumbers:items.map(x=>x.number),files:items.map(x=>x.file),bytes,favorite:old?.favorite||false,created:old?.created||Date.now(),coverBlob:validCover(book.coverBlob)?book.coverBlob:validCover(old?.coverBlob)?old.coverBlob:null});
          }catch(e){failure=e;tx.abort();}
        };
      });
    },
    async favorite(id){
      const db=await open();
      return new Promise((resolve,reject)=>{
        const tx=db.transaction("books","readwrite"),store=tx.objectStore("books"),request=store.get(id);
        request.onsuccess=()=>{if(request.result){request.result.favorite=!request.result.favorite;store.put(request.result);}};
        tx.oncomplete=()=>resolve();tx.onerror=()=>reject(tx.error);tx.onabort=()=>reject(tx.error || new Error("Library transaction aborted."));
      });
    },
    validAudio
  });
})();
