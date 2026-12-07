"use strict";
document.addEventListener("DOMContentLoaded",async()=>{
  const tr=window.LisbookI18n.t;
  if(navigator.userAgent.includes("LisbookAndroid/"))document.documentElement.classList.add("android-shell");
  const core=window.__TAURI__?.core;
  const el=id=>document.getElementById(id),status=el("reader-status"),canvas=el("reader-canvas");
  const hubTitle=el("reader-title").textContent,hubStatus=status.textContent;
  const heading=el("reader-title"),fileMeta=document.createElement("p"),fileDetails=document.createElement("button");
  fileMeta.className="micro reader-file-meta";fileMeta.hidden=true;
  fileDetails.type="button";fileDetails.className="ui-icon-button reader-file-details";fileDetails.hidden=true;
  window.LisbookIcons.set(fileDetails,"ellipsis-vertical",tr("web.reader.file_details"));
  const titleRow=document.createElement("div");titleRow.className="reader-file-heading";heading.before(titleRow);titleRow.append(heading,fileDetails);titleRow.after(fileMeta);
  let fullFileName="",fileFormat="",fileBytes=0;
  function updateFileMeta(duration){
    fileMeta.textContent=[fileFormat,Number.isFinite(duration)&&duration>0?window.LisbookLibrary.clock(duration):"",window.LisbookLibrary.fileSizeLabel(fileBytes)].filter(Boolean).join(" · ");
    fileMeta.hidden=!fileMeta.textContent;
  }
  function displayFile(name,kind="",bytes=0){
    fullFileName=String(name||"");fileFormat=(kind||fullFileName.match(/\.([A-Za-z0-9]{2,5})$/)?.[1]||"").toUpperCase();fileBytes=bytes;
    heading.textContent=window.LisbookLibrary.fileDisplayTitle(fullFileName);heading.title=fullFileName;heading.classList.add("reader-import-title");fileDetails.hidden=false;updateFileMeta();
  }
  function resetFileTitle(){heading.textContent=hubTitle;heading.removeAttribute("title");heading.classList.remove("reader-import-title");fullFileName="";fileMeta.hidden=fileDetails.hidden=true;}
  fileDetails.addEventListener("click",()=>{
    const dialog=document.createElement("dialog");dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-label",tr("web.reader.file_details"));
    const h=document.createElement("h2"),p=document.createElement("p"),meta=document.createElement("p"),close=document.createElement("button");
    h.textContent=tr("web.reader.file_details");p.textContent=fullFileName;p.className="reader-full-file-name";meta.textContent=fileMeta.textContent;meta.className="micro";
    close.type="button";close.className="ui-button";close.textContent=tr("common.close");close.addEventListener("click",()=>dialog.close());
    dialog.append(h,p,meta,close);document.body.append(dialog);dialog.addEventListener("close",()=>{dialog.remove();fileDetails.focus({preventScroll:true});},{once:true});dialog.showModal();close.focus();
  });

  function readerDialog(title,{value=null,confirmLabel=tr("web.copy.save")}={}){return new Promise(resolve=>{const dialog=document.createElement("dialog");dialog.className="lisbook-reader-dialog";const trigger=document.activeElement;dialog.setAttribute("aria-label",title);const heading=document.createElement("h2");heading.textContent=title;dialog.append(heading);let input=null;if(value!==null){input=document.createElement("textarea");input.className="ui-field";input.value=String(value);input.maxLength=1500;input.setAttribute("aria-label",title);dialog.append(input);}const actions=document.createElement("div");actions.className="actions ui-actions";const cancel=document.createElement("button"),ok=document.createElement("button");cancel.type=ok.type="button";cancel.textContent=tr("common.cancel");ok.textContent=confirmLabel;cancel.className="ui-button";ok.className="action ui-button ui-button--primary";if([tr("web.library.delete"),tr("web.copy.remove")].includes(confirmLabel))ok.classList.add("ui-button--danger");actions.append(cancel,ok);dialog.append(actions);document.body.append(dialog);let result=null;cancel.addEventListener("click",()=>dialog.close());ok.addEventListener("click",()=>{result=input?input.value:true;dialog.close();});dialog.addEventListener("close",()=>{dialog.remove();if(trigger?.isConnected)trigger.focus({preventScroll:true});resolve(result);},{once:true});dialog.showModal();if(input)input.focus();else cancel.focus();});}
  const params=new URLSearchParams(location.search),raw=params.get("id"),savedKey=params.get("saved");
  const android=navigator.userAgent.includes("LisbookAndroid/"),linked=android?params.get("linked"):null;
  const localdoc=android?params.get("localdoc"):null;
  const nativeKey=linked||localdoc;
  const nativeShell=android&&location.origin==="https://appassets.androidplatform.net";
  const hasSavedCopy=/^sha256:[a-f0-9]{64}$/.test(savedKey||"");
  const nativeBack=nativeShell&&(/^[a-f0-9]{32}$/.test(nativeKey||"")||(hasSavedCopy&&params.get("from")==="home"));
  const readerExit=el("reader-exit"),readerFile=el("reader-file"),chooseFile=el("reader-open-file");
  if(nativeBack){
    readerExit.setAttribute("aria-label",tr("web.reader.back_previous"));
    readerExit.title=tr("web.reader.back_previous");
  }
  function signalSavedDocument(key,name){
    if(!nativeShell||!/^sha256:[a-f0-9]{64}$/.test(key))return;
    const query=new URLSearchParams({key});
    const action=name===undefined?"forget":"recent";
    if(name!==undefined){
      const title=name.replace(/[\x00-\x1f\x7f]/g," ").trim().slice(0,160);
      if(!title)return;
      query.set("name",title);
    }
    location.assign(location.origin+"/reader-shell/"+action+"?"+query);
  }
  const id=raw&&/^[1-9]\d{0,14}$/.test(raw)?Number(raw):null,invoke=(name,args={})=>core.invoke(name,args);
  let count=0,index=0,pdf=null,pdfTask=null,epub=null,book=null,busy=false,videoUrl=null,docKey="",renderedIndex=-1,pending=null,searchToken=0,tocToken=0,pdfItems=[],pdfViewport=null,epubStyles=[],epubAnchors=[],epubArt=[],imageUrls=[];
  const video=el("reader-video"),videoPanel=el("reader-video-panel"),videoStatus=el("reader-video-status");
  const videoOptions=window.LisbookLibrary.videoOptions(video,videoPanel,videoStatus),videoSave=el("reader-save-video"),videoLibraryStatus=el("reader-video-library-status");
  let videoFile=null,videoId=null,resumeAt=0,lastProgress=0,restoringVideo=false;
  function saveVideoProgress(force=false){
    if(!videoId||restoringVideo||video.error||!Number.isFinite(video.duration)||video.duration<=0)return;
    if(!force&&Date.now()-lastProgress<2500)return;lastProgress=Date.now();
    try{window.LisbookLibrary.videos.progress(videoId,video.ended?0:video.currentTime,video.duration);}catch{videoLibraryStatus.textContent=tr("video.resume_error");}
  }
  video.addEventListener("seeked",()=>{restoringVideo=false;saveVideoProgress(true);});
  for(const event of ["pause","ended"])video.addEventListener(event,()=>saveVideoProgress(true));
  video.addEventListener("timeupdate",()=>saveVideoProgress());
  videoSave.addEventListener("click",async()=>{
    const chosen=videoFile;if(!chosen)return;videoSave.disabled=true;
    try{const id=await window.LisbookLibrary.videos.add(chosen);if(videoFile===chosen){videoId=id;saveVideoProgress(true);linkVideoNeighbours(id);videoSave.hidden=true;videoLibraryStatus.textContent=tr("video.saved");}}
    catch(error){if(videoFile===chosen)videoLibraryStatus.textContent=tr(["video.invalid","video.library_limit"].includes(error.message)?error.message:"video.save_error");}
    finally{videoSave.disabled=false;}
  });
  async function linkVideoNeighbours(id){
    try{const list=(await window.LisbookLibrary.videos.list()).sort((a,b)=>a.name.localeCompare(b.name,undefined,{numeric:true})||a.id.localeCompare(b.id));
      if(videoId!==id)return;const index=list.findIndex(item=>item.id===id);if(index<0)return;
      const go=item=>item?()=>{saveVideoProgress(true);location.href="reader.html?video="+encodeURIComponent(item.id);}:null;
      videoOptions.neighbours(go(list[index-1]),go(list[index+1]));
    }catch{}
  }
  function closeVideo(){
    saveVideoProgress(true);videoId=null;resumeAt=0;restoringVideo=false;lastProgress=0;
    videoOptions.reset();videoFile=null;videoSave.hidden=true;videoLibraryStatus.textContent="";
    const old=videoUrl;videoUrl=null;
    video.pause();video.removeAttribute("src");video.load();
    video.hidden=true;videoPanel.hidden=true;videoStatus.textContent="";
    if(old)URL.revokeObjectURL(old);
  }
  el("reader-close-video").addEventListener("click",()=>{
    closeVideo();readerFile.value="";resetFileTitle();status.textContent=hubStatus;
    chooseFile.focus();
  });
  video.addEventListener("loadedmetadata",()=>{if(!videoUrl)return;
    if(resumeAt>0&&resumeAt<video.duration){restoringVideo=true;video.currentTime=resumeAt;if(!video.seeking)restoringVideo=false;}
    else restoringVideo=false;
    resumeAt=0;videoStatus.textContent=tr("web.storage.ready");updateFileMeta(video.duration);
  });
  video.addEventListener("error",()=>{if(videoUrl)videoStatus.textContent=tr("web.storage.codec_error");});
  video.addEventListener("playing",()=>{if(videoUrl)videoStatus.textContent=tr("web.player.playing");});
  video.addEventListener("pause",()=>{if(videoUrl&&!video.error&&!video.ended)videoStatus.textContent=tr("web.player.paused");});
  video.addEventListener("ended",()=>{if(videoUrl)videoStatus.textContent=tr("web.player.ended");});
  const prev=el("reader-prev"),next=el("reader-next");
  const theme=el("reader-theme"),size=el("reader-size");function preferences(){el("reader-text").dataset.theme=theme.value;el("reader-text").dataset.size=size.value;try{localStorage.setItem("lisbook-reader-theme",theme.value);localStorage.setItem("lisbook-reader-size",size.value);}catch{}}try{const t=localStorage.getItem("lisbook-reader-theme"),s=localStorage.getItem("lisbook-reader-size");if(["dark","paper","light"].includes(t))theme.value=t;if(["small","normal","large"].includes(s))size.value=s;}catch{}theme.addEventListener("change",preferences);size.addEventListener("change",preferences);preferences();
  const panel=el("reader-panel"),layout=panel.querySelector(".reader-layout"),notebook=el("reader-notebook"),main=el("main"),noteHome=document.createComment("notebook");
  const topbar=panel.querySelector(".reader-topbar"),annotationBar=panel.querySelector(".active-toolbar"),positionBar=panel.querySelector(".reader-navigation"),footer=panel.querySelector(".reader-bottom");
  if(android)footer.prepend(positionBar);
  notebook.before(noteHome);
  const settings=el("reader-settings"),settingsHome=document.createComment("settings");
  settings.before(settingsHome);
  const settingsHeading=el("reader-settings-title");
  let panelFitTimer,renderedGeometry="",deferredRefit=false;
  function geometry(){return [el("reader-stage").clientWidth,el("reader-zoom").value==="page"?Math.round(pdfPageHeight()):0,spread()].join("|");}
  function panelRefit(){
    clearTimeout(panelFitTimer);panelFitTimer=setTimeout(()=>{
      if(!book||panel.hidden){deferredRefit=false;return;}
      if(busy){panelRefit();return;}
      if(!pdf){syncHorizontal();return;}
      if(!["fit","page"].includes(el("reader-zoom").value)||geometry()===renderedGeometry){deferredRefit=false;return;}
      if(!el("reader-note-editor").hidden||getSelection()?.toString()){deferredRefit=true;return;}
      deferredRefit=false;render(true);
    },180);
  }
  const controls=["reader-font","reader-line","reader-width","reader-zoom","reader-flow"];
  for(const key of controls){const c=el(key);try{const v=localStorage.getItem("lisbook-"+key);if([...c.options].some(o=>o.value===v))c.value=v;}catch{}c.addEventListener("change",()=>{try{localStorage.setItem("lisbook-"+key,c.value);}catch{}applyReadingPrefs();if((key==="reader-zoom"||key==="reader-flow")&&pdf&&!busy&&book)render();if(key==="reader-flow"&&!pdf&&book){el("chapter-text").scrollLeft=0;syncHorizontal();}});}
  function applyReadingPrefs(){const t=el("reader-text");t.dataset.font=el("reader-font").value;t.dataset.line=el("reader-line").value;t.dataset.width=el("reader-width").value;t.dataset.flow=el("reader-flow").value;}
  if(!android&&innerWidth>=600){try{if(localStorage.getItem("lisbook-reader-flow")===null)el("reader-flow").value="pages";if(localStorage.getItem("lisbook-reader-zoom")===null)el("reader-zoom").value="page";}catch{}}if(android){try{if(localStorage.getItem("lisbook-reader-zoom")===null)el("reader-zoom").value="page";if(!localStorage.getItem("lisbook-android-flow-v2")){el("reader-flow").value="pages";localStorage.setItem("lisbook-reader-flow","pages");localStorage.setItem("lisbook-android-flow-v2","1");}}catch{el("reader-flow").value="pages";}}
  applyReadingPrefs();
  const buttonState=(key,on)=>el(key).setAttribute("aria-expanded",String(on));
  function horizontal(){return !!book&&!pdf&&el("reader-flow").value==="pages";}
  function pageMetrics(){
    const host=el("chapter-text"),paper=el("reader-text");
    const double=horizontal()&&innerWidth>innerHeight&&host.clientWidth>=560&&!paper.classList.contains("illustration-only");
    const columns=double?2:1;
    // The measured reading width, not the device's nominal screen size,
    // determines whether two legible columns fit.
    if(host.dataset.columns!==String(columns))host.dataset.columns=String(columns);
    const gap=parseFloat(getComputedStyle(host).columnGap)||24;
    const stride=Math.max(1,host.clientWidth+gap),pageWidth=stride/columns;
    const total=Math.max(1,Math.round((host.scrollWidth+gap)/pageWidth));
    const max=Math.max(0,host.scrollWidth-host.clientWidth);
    const first=Math.max(1,Math.min(total,Math.round(host.scrollLeft/pageWidth)+1));
    return {host,columns,stride,total,max,first,last:Math.min(total,first+columns-1)};
  }
  function syncHorizontal(){
    const on=horizontal();el("reader-horizontal").hidden=!on;
    if(!on){if(android&&!pdf)paintProgress();return;}
    const m=pageMetrics();
    el("reader-horizontal-prev").disabled=m.host.scrollLeft<2&&index===0;
    el("reader-horizontal-next").disabled=m.host.scrollLeft>=m.max-2&&index>=count-1;
    const locationText=(m.first===m.last?"Page "+m.first:"Pages "+m.first+"–"+m.last)+" / "+m.total+" · Section "+(index+1)+"/"+count;
    el("reader-horizontal-status").textContent=locationText;
    if(android){el("reader-focus-page").textContent=locationText;paintProgress(m);}
  }
  function paintProgress(pages){
    const estimated=android&&!pdf;
    let portion=1;
    if(estimated){
      portion=0;
      if(!busy&&renderedIndex===index){
        if(pages)portion=pages.last/pages.total;
        else if(!horizontal()){
          const stage=el("reader-stage").getBoundingClientRect();
          const visibleBottom=footer.getBoundingClientRect().top||innerHeight;
          portion=Math.max(0,Math.min(1,(visibleBottom-stage.top)/Math.max(1,stage.height)));
        }
      }
    }
    const percent=count?Math.round((index+portion)*100/count):0;
    const progress=el("reader-progress");
    progress.value=percent;
    progress.setAttribute("aria-label",estimated?tr("web.reader.estimated_progress"):tr("web.copy.document_progress"));
    el("reader-percent").textContent=(estimated?"≈ ":"")+percent+" %";
  }
  let pdfRotation=0;
  const rotation=el("reader-rotation");rotation.addEventListener("change",()=>{if(!pdf||!book||busy){rotation.value=String(pdfRotation);return;}pdfRotation=Number(rotation.value);render();});
  function viewOf(page,scale){return page.getViewport({scale,rotation:(page.rotate+pdfRotation)%360});}
  function pdfPageHeight(){
    const chrome=[topbar,annotationBar,footer];
    if(!android)chrome.push(positionBar);
    return Math.max(140,innerHeight-chrome.reduce((sum,element)=>sum+element.getBoundingClientRect().height,0)-48);
  }
  function spread(){return !!pdf&&el("reader-flow").value==="pages"&&el("reader-stage").clientWidth>=760&&["fit","page"].includes(el("reader-zoom").value)&&index+1<count;}
  async function renderSecond(){const b=el("reader-second-page"),c=el("reader-second-canvas");b.hidden=true;if(!spread()){c.width=c.height=1;return;}const page=await pdf.getPage(index+2),original=viewOf(page,1),available=Math.max(120,(el("reader-stage").clientWidth-36)/2),zoom=el("reader-zoom").value,target=zoom==="fit"?available/original.width:Math.min(available/original.width,pdfPageHeight()/original.height),scale=Math.min(3,Math.max(.1,target),Math.sqrt(12_000_000/(original.width*original.height))),v=viewOf(page,scale);c.width=Math.ceil(v.width);c.height=Math.ceil(v.height);await page.render({canvas:c,canvasContext:c.getContext("2d"),viewport:v}).promise;el("reader-second-label").textContent=tr("web.reader.second_page",{number:index+2});b.hidden=false;}
  el("reader-second-page").addEventListener("click",()=>jump(index+1));
  function side(which){const s=el("reader-sidebar"),toc=el("reader-toc"),search=el("reader-search");const open=!s.hidden&&!(which==="toc"?toc.hidden:search.hidden);s.hidden=open;toc.hidden=which!=="toc";search.hidden=which!=="search";buttonState("reader-toc-toggle",!open&&which==="toc");buttonState("reader-search-toggle",!open&&which==="search");if(!open){showNotes(false,false);settings.hidden=true;buttonState("reader-settings-toggle",false);}panelRefit();if(!open&&which==="search")el("reader-search-query").focus();}
  el("reader-toc-toggle").addEventListener("click",()=>side("toc"));
  el("reader-search-toggle").addEventListener("click",()=>side("search"));
  function showSettings(on){
    if(on){showNotes(false,false);el("reader-sidebar").hidden=true;buttonState("reader-toc-toggle",false);buttonState("reader-search-toggle",false);}
    settings.hidden=!on;buttonState("reader-settings-toggle",on);panelRefit();
  }
  el("reader-settings-toggle").addEventListener("click",()=>showSettings(settings.hidden));
  function showNotes(on,refit=true){if(on){settings.hidden=true;buttonState("reader-settings-toggle",false);el("reader-sidebar").hidden=true;buttonState("reader-toc-toggle",false);buttonState("reader-search-toggle",false);}notebook.hidden=!on;buttonState("reader-notes-toggle",on);if(refit)panelRefit();}
  el("reader-notes-toggle").addEventListener("click",()=>showNotes(notebook.hidden));
  function focus(on){const changed=document.body.classList.contains("reader-focus")!==on;document.body.classList.toggle("reader-focus",on);if(changed&&android&&location.origin==="https://appassets.androidplatform.net")location.assign(location.origin+"/reader-shell/focus/"+(on?"on":"off"));el("reader-focus-navigation").hidden=!on;el("reader-focus").setAttribute("aria-pressed",String(on));if(on){el("reader-sidebar").hidden=true;buttonState("reader-toc-toggle",false);buttonState("reader-search-toggle",false);showNotes(false);el("reader-settings").hidden=true;buttonState("reader-settings-toggle",false);}}
  el("reader-focus").addEventListener("click",()=>focus(!document.body.classList.contains("reader-focus")));el("reader-focus-prev").addEventListener("click",()=>move(-1));el("reader-focus-next").addEventListener("click",()=>move(1));el("reader-focus-annotate").addEventListener("pointerdown",captureSelection);el("reader-focus-annotate").addEventListener("click",()=>el("reader-annotate").click());
  function readingMode(on){
    document.body.classList.toggle("reading-mode",on);
    if(on){clearTimeout(panelFitTimer);renderedGeometry="";deferredRefit=false;el("reader-saved").hidden=true;layout.append(settings,notebook);showNotes(false,false);el("reader-notes-filter").value="current";el("reader-book-name").textContent=(book.relative||"Document").replace(/\.(epub|pdf)$/i,"").replace(/\s*\([^)]*(?:z-library|z-lib|1lib)[^)]*\)/gi,"").replace(/_/g," ").trim();renderNotebook();window.scrollTo(0,0);}
    else{el("reader-saved").hidden=false;focus(false);settingsHome.after(settings);noteHome.after(notebook);notebook.hidden=false;el("reader-notes-filter").value="all";el("reader-sidebar").hidden=true;buttonState("reader-toc-toggle",false);buttonState("reader-search-toggle",false);el("reader-settings").hidden=true;buttonState("reader-settings-toggle",false);renderNotebook();}
  }
  let exitPending=false;
  function exitReader(){
    if(panel.hidden)return;
    const label=readerExit.querySelector(".reader-exit-label");
    if(busy){
      exitPending=true;
      label.textContent=tr("web.reader.returning");
      readerExit.setAttribute("aria-busy","true");
      return;
    }
    exitPending=false;
    label.textContent=tr("common.back");
    readerExit.removeAttribute("aria-busy");
    saveScroll();
    searchToken++;
    tocToken++;
    if(nativeBack){
      location.assign(location.origin+"/reader-shell/back");
      return;
    }
    panel.hidden=true;
    readingMode(false);
    el("reader-local").hidden=false;
    if(android){
      resetFileTitle();
      status.textContent=hubStatus;
      el("reader-title").focus({preventScroll:true});
    }
    refreshDocuments();
    window.scrollTo(0,0);
  }
  readerExit.addEventListener("click",exitReader);
  async function jump(n,anchor=""){if(busy||!book||!Number.isInteger(n)||n<0||n>=count)return;if(n!==index||renderedIndex!==index){saveScroll();clearTimeout(scrollTimer);index=n;await render();}const target=anchor?[...el("chapter-text").querySelectorAll("[data-anchor]")].find(x=>x.dataset.anchor===anchor):null;if(target)target.scrollIntoView({block:"nearest",inline:"start"});else if(!horizontal())el("reader-stage").scrollIntoView({block:"start"});else window.scrollTo(0,0);if(innerWidth<1051){el("reader-sidebar").hidden=true;buttonState("reader-toc-toggle",false);buttonState("reader-search-toggle",false);}}
  el("reader-jump-go").addEventListener("click",()=>jump(Number(el("reader-jump").value)-1));
  el("reader-jump").addEventListener("keydown",e=>{if(e.key==="Enter")el("reader-jump-go").click();});
  function dismissReaderPanel(){
    const toggle=topbar.querySelector("[aria-expanded='true']");
    if(!toggle)return false;
    toggle.click();
    toggle.focus({preventScroll:true});
    return true;
  }
  document.addEventListener("keydown",e=>{
    if(e.defaultPrevented||!document.body.classList.contains("reading-mode")||e.altKey||e.ctrlKey||e.metaKey||e.shiftKey)return;
    if(e.key==="Escape"){
      if(e.target.closest?.("dialog")||!el("reader-note-editor").hidden)return;
      if(dismissReaderPanel())e.preventDefault();
      else if(document.body.classList.contains("reader-focus")&&!getSelection()?.toString()){
        e.preventDefault();
        focus(false);
        el("reader-focus").focus({preventScroll:true});
      }
      return;
    }
    if(/^(INPUT|SELECT|TEXTAREA|BUTTON)$/.test(e.target.tagName)||getSelection()?.toString())return;
    if(e.key==="ArrowLeft"||e.key==="ArrowRight"){
      e.preventDefault();
      move(e.key==="ArrowLeft"?-1:1);
    }
  });
  const textButton=(title,click)=>{const b=document.createElement("button");b.type="button";b.className="reader-entry";b.textContent=title;b.addEventListener("click",click);return b;};
  function emptyMessage(text){
    const message=document.createElement("p");
    message.className="ui-empty reader-empty";
    message.textContent=text;
    return message;
  }
  function activeToc(){let title="";for(const b of el("reader-toc-list").querySelectorAll("button[data-index]")){const active=Number(b.dataset.index)===index;b.setAttribute("aria-current",active?"page":"false");if(active&&!title)title=b.textContent.trim();}const shown=title&&!/^(Section|Page) \d+$/i.test(title)?title:(pdf?"":el("chapter-title").textContent||"");el("reader-footer-title").textContent=shown;el("reader-footer-title").title=shown;}
  async function makeToc(){
    const token=++tocToken,list=el("reader-toc-list");list.replaceChildren();el("reader-toc-status").textContent=pdf?tr("web.reader.pdf_contents"):tr("web.reader.sections");
    const add=(title,i,anchor="",depth=0)=>{if(i<0||i>=count)return;const b=textButton(title,()=>jump(i,anchor));b.dataset.index=String(i);b.dataset.depth=String(Math.min(4,Math.max(0,depth)));list.append(b);};
    if(pdf){try{const doc=pdf,outline=await doc.getOutline();const stack=[...(outline||[])].reverse();let added=0;while(stack.length&&added<200&&token===tocToken){const item=stack.pop();try{const dest=typeof item.dest==="string"?await doc.getDestination(item.dest):item.dest;if(dest){const p=typeof dest[0]==="number"?dest[0]:await doc.getPageIndex(dest[0]);if(token!==tocToken)return;add(item.title||"Page "+(p+1),p);added++;}}catch{}for(const x of [...(item.items||[])].reverse())stack.push(x);}}catch{}}
    else if(epub?.toc){try{for(const t of await epub.toc()){if(token!==tocToken)return;add(t.title,t.index,t.anchor,t.depth);}}catch{}}
    if(token!==tocToken)return;
    if(!list.children.length){for(let i=0;i<Math.min(count,1000);i++)add(tr(pdf?"web.copy.page_number":"web.copy.section_number",{number:i+1}),i);if(count>1000)el("reader-toc-status").textContent=tr("web.reader.toc_limit");}
    activeToc();
  }
  async function sectionText(i){if(pdf){const p=await pdf.getPage(i+1);return (await p.getTextContent()).items.filter(x=>typeof x.str==="string").map(x=>x.str+(x.hasEOL?"\n":" ")).join("");}const c=epub?await epub.chapter(i,{includeImages:false}):await invoke("epub_chapter",{id,index:i});return c.text;}
  let searchCursor=0,searchQuery="",searchDocument="",searchFound=0,searchFailed=0;
  el("reader-search-stop").addEventListener("click",()=>{searchToken++;el("reader-search-stop").hidden=true;el("reader-search-more").hidden=searchCursor>=count;el("reader-search-status").textContent="Recherche interrompue · "+searchCursor+"/"+count+" sections.";});
  async function searchBook(continuation=false){
    const q=el("reader-search-query").value.trim().toLocaleLowerCase();if(!q||!book)return;
    const token=++searchToken,list=el("reader-search-results"),s=el("reader-search-status");
    if(!continuation||q!==searchQuery||docKey!==searchDocument){searchCursor=0;searchFound=0;searchFailed=0;searchQuery=q;searchDocument=docKey;list.replaceChildren();}
    el("reader-search-stop").hidden=false;el("reader-search-more").hidden=true;let scanned=0,hits=0;
    while(searchCursor<count&&token===searchToken&&scanned<250&&hits<100){const i=searchCursor;try{const text=await sectionText(i);if(token!==searchToken)return;const at=text.toLocaleLowerCase().indexOf(q);if(at>=0){hits++;searchFound++;if(list.childElementCount>=300)list.firstElementChild.remove();list.append(textButton(tr(pdf?"web.copy.page_number":"web.copy.section_number",{number:i+1})+" · "+text.slice(Math.max(0,at-35),at+q.length+65).trim(),()=>jump(i)));}}catch{if(token!==searchToken)return;searchFailed++;}searchCursor++;scanned++;s.textContent=searchFound+" résultat(s) · "+searchCursor+"/"+count+" sections";if(scanned%5===0)await new Promise(r=>setTimeout(r,0));}
    if(token===searchToken){el("reader-search-stop").hidden=true;el("reader-search-more").hidden=searchCursor>=count;s.textContent=searchFound+" résultat(s) · "+searchCursor+"/"+count+" sections parcourues."+(searchFailed?" "+searchFailed+" section(s) illisibles.":"")+(searchFound>300?" 300 derniers résultats affichés.":"");}
  }
  el("reader-search-go").addEventListener("click",()=>searchBook());el("reader-search-more").addEventListener("click",()=>searchBook(true));el("reader-search-query").addEventListener("keydown",e=>{if(e.key==="Enter")searchBook();});
  // Stable file-content identity for imported and downloaded editions. No network.
  async function fingerprint(bytes){const hash=await crypto.subtle.digest("SHA-256",bytes);return "sha256:"+Array.from(new Uint8Array(hash),x=>x.toString(16).padStart(2,"0")).join("");}
  const notesKey="lisbook-active-reading-v1",colors=["yellow","green","blue","pink"],activeStatus=el("reader-active-status");
  function notes(){try{const a=JSON.parse(localStorage.getItem(notesKey)||"[]");return Array.isArray(a)?a.filter(n=>n&&typeof n.id==="string"&&typeof n.doc==="string"&&Number.isInteger(n.index)&&n.index>=0&&["quote","bookmark"].includes(n.kind)&&typeof n.title==="string"&&typeof n.quote==="string"&&typeof n.note==="string").slice(0,300):[];}catch{return [];}}
  function commitNotes(a){try{localStorage.setItem(notesKey,JSON.stringify(a));return true;}catch{activeStatus.textContent=tr("web.reader.note_storage_error");return false;}}
  function message(s){activeStatus.textContent=s;}
  function textHost(){return pdf?el("reader-pdf-text"):el("chapter-text");}
  function hideEditor(){el("reader-selection-tools").hidden=true;pending=null;el("reader-note-editor").hidden=true;el("reader-note").value="";el("reader-note-tag").value="";}
  function currentNotes(){return notes().filter(n=>n.doc===docKey&&n.index===index);}
  function anchor(n,text){
    if(Number.isInteger(n.start)&&Number.isInteger(n.end)&&n.start>=0&&n.end>n.start&&text.slice(n.start,n.end)===n.quote)return n;
    // Formatting changes may shift offsets. Reanchor only a unique, exact passage.
    if(!n.quote)return null;const start=text.indexOf(n.quote);if(start<0||text.indexOf(n.quote,start+1)>=0)return null;return {...n,start,end:start+n.quote.length};
  }
  function clearImages(){for(const url of imageUrls)URL.revokeObjectURL(url);imageUrls=[];el("chapter-images").replaceChildren();}
  function chapterImages(images){clearImages();epubArt=(images||[]).map(image=>{const url=URL.createObjectURL(image.blob);imageUrls.push(url);return {...image,url};});}
  function insertObjects(fragment,at){for(const anchor of epubAnchors.filter(x=>x.at===at)){const node=document.createElement("span");node.className="epub-anchor";node.dataset.anchor=anchor.id;fragment.append(node);}for(const image of epubArt.filter(x=>x.at===at)){const figure=document.createElement("span"),img=document.createElement("img");figure.className="epub-illustration";img.src=image.url;img.alt=image.alt||tr("web.reader.illustration");img.decoding="async";figure.append(img);fragment.append(figure);}}
  function pdfHighlight(marks){
    const layer=el("reader-pdf-overlay"),selection=el("reader-pdf-selection");layer.replaceChildren();if(!pdf||!pdfViewport)return;const parent=selection.getBoundingClientRect();if(!parent.width||!parent.height)return;
    for(const n of marks){for(const item of pdfItems){const start=Math.max(n.start,item.start),end=Math.min(n.end,item.end);if(start>=end||!item.span.firstChild)continue;const range=document.createRange();range.setStart(item.span.firstChild,start-item.start);range.setEnd(item.span.firstChild,end-item.start);for(const rect of range.getClientRects()){if(!rect.width||!rect.height)continue;const mark=document.createElement("div");mark.className="pdf-highlight "+n.color;mark.style.left=(rect.left-parent.left)+"px";mark.style.top=(rect.top-parent.top)+"px";mark.style.width=rect.width+"px";mark.style.height=rect.height+"px";layer.append(mark);}}}
  }
  function pdfSelection(items,viewport){
    const layer=el("reader-pdf-selection"),overlay=el("reader-pdf-overlay");layer.replaceChildren();overlay.replaceChildren();pdfItems=[];pdfViewport=viewport;
    const filtered=items.filter(x=>typeof x.str==="string"),raw=filtered.map(x=>x.str+(x.hasEOL?"\n":" ")).join(""),leading=raw.length-raw.trimStart().length,text=raw.trim().slice(0,200000);let offset=-leading;
    const ctx=canvas.getContext("2d"),v=viewport.transform;
    for(const item of filtered){const start=offset,end=offset+item.str.length;offset=end+1;if(!item.str||start<0||end>text.length||!Array.isArray(item.transform))continue;const t=item.transform,m=[v[0]*t[0]+v[2]*t[1],v[1]*t[0]+v[3]*t[1],v[0]*t[2]+v[2]*t[3],v[1]*t[2]+v[3]*t[3],v[0]*t[4]+v[2]*t[5]+v[4],v[1]*t[4]+v[3]*t[5]+v[5]];const h=Math.hypot(m[2],m[3]),angle=Math.atan2(m[1],m[0]);if(!Number.isFinite(h)||h<=0||!m.every(Number.isFinite))continue;
      const span=document.createElement("span");span.textContent=item.str;span.dataset.start=String(start);span.dataset.end=String(end);span.style.left=m[4]+"px";span.style.top=(m[5]-h)+"px";span.style.fontSize=h+"px";ctx.font=h+"px sans-serif";const measured=ctx.measureText(item.str).width,w=Math.abs(item.width*viewport.scale);span.style.transform="rotate("+angle+"rad) scaleX("+(measured&&w?w/measured:1)+")";layer.append(span);pdfItems.push({start,end,span});
    }return text;
  }
  function paintHighlights(){
    if(renderedIndex!==index||!docKey)return;const host=textHost(),text=host.textContent,marks=currentNotes().filter(n=>n.kind==="quote"&&colors.includes(n.color)).map(n=>anchor(n,text)).filter(Boolean).sort((a,b)=>a.start-b.start||b.end-a.end);
    const fragment=document.createDocumentFragment();const valid=[];let pos=0;for(const n of marks){if(n.start<pos)continue;valid.push(n);pos=n.end;}
    const styles=pdf?[]:epubStyles.filter(s=>Number.isInteger(s.start)&&s.start>=0&&s.end<=text.length&&s.end>s.start&&["em","strong","code","blockquote","heading","list","cell","sup","sub","link"].includes(s.kind));
    const cuts=[...new Set([0,text.length,...valid.flatMap(n=>[n.start,n.end]),...styles.flatMap(s=>[s.start,s.end]),...(pdf?[]:[...epubArt,...epubAnchors].map(x=>x.at).filter(x=>Number.isInteger(x)&&x>=0&&x<=text.length))])].sort((a,b)=>a-b);let lastMark=null,lastNode=null;
    for(let i=0;i<cuts.length-1;i++){const start=cuts[i],end=cuts[i+1];if(!pdf&&(epubArt.some(x=>x.at===start)||epubAnchors.some(x=>x.at===start))){insertObjects(fragment,start);lastMark=null;lastNode=null;}const n=valid.find(x=>x.start<=start&&x.end>=end);let parent=fragment;if(n){if(lastMark!==n){lastNode=document.createElement("mark");lastNode.className="reader-highlight "+n.color;fragment.append(lastNode);lastMark=n;}parent=lastNode;}else{lastMark=null;lastNode=null;}
      const applicable=styles.filter(s=>s.start<=start&&s.end>=end);for(const s of applicable){const isSpan=["heading","blockquote","list","cell","link"].includes(s.kind),e=document.createElement(isSpan?"span":s.kind);if(isSpan)e.className="epub-"+s.kind;if(s.kind==="link"&&s.link){e.tabIndex=0;e.setAttribute("role","link");const go=()=>jump(s.link.index,s.link.anchor);e.addEventListener("click",go);e.addEventListener("keydown",event=>{if(event.key==="Enter"){event.preventDefault();go();}});}parent.append(e);parent=e;}parent.append(document.createTextNode(text.slice(start,end)));
    }if(!pdf)insertObjects(fragment,text.length);host.replaceChildren(fragment);if(pdf)pdfHighlight(valid);
  }
  function captureSelection(){
    if(busy||!docKey||renderedIndex!==index)return;const selection=getSelection(),host=textHost();if(!selection||selection.rangeCount!==1||selection.isCollapsed)return;
    const range=selection.getRangeAt(0);
    if(pdf&&el("reader-pdf-selection").contains(range.startContainer)&&el("reader-pdf-selection").contains(range.endContainer)){
      const first=range.startContainer.parentElement?.closest("span[data-start]"),last=range.endContainer.parentElement?.closest("span[data-start]");if(!first||!last||range.startContainer.nodeType!==Node.TEXT_NODE||range.endContainer.nodeType!==Node.TEXT_NODE)return;
      const start=Number(first.dataset.start)+range.startOffset,end=Number(last.dataset.start)+range.endOffset,quote=host.textContent.slice(start,end);if(end>start&&quote.trim()&&quote.length<=1500)pending={doc:docKey,index,start,end,quote};return;
    }
    if(!host.contains(range.startContainer)||!host.contains(range.endContainer))return;
    const before=document.createRange();before.selectNodeContents(host);before.setEnd(range.startContainer,range.startOffset);const start=before.toString().length,quote=range.toString();if(!quote.trim()||quote.length>1500){message(tr("web.reader.selection_limit"));return;}
    if(host.textContent.slice(start,start+quote.length)!==quote)return;
    pending={doc:docKey,index,start,end:start+quote.length,quote};
  }
  document.addEventListener("selectionchange",()=>{const selection=getSelection();el("reader-selection-tools").hidden=true;if(!selection||selection.isCollapsed){if(deferredRefit&&el("reader-note-editor").hidden)panelRefit();return;}captureSelection();if(pending&&pending.doc===docKey&&pending.index===index&&selection.toString().trim()===pending.quote.trim())el("reader-selection-tools").hidden=false;});el("reader-quick-note").addEventListener("pointerdown",e=>{e.preventDefault();captureSelection();});el("reader-quick-note").addEventListener("click",()=>el("reader-annotate").click());
  el("reader-annotate").addEventListener("pointerdown",captureSelection);
  el("reader-annotate").addEventListener("click",()=>{captureSelection();if(busy||!pending||pending.doc!==docKey||pending.index!==index||renderedIndex!==index){message(tr("web.reader.select_first"));return;}el("reader-quote").textContent=pending.quote;el("reader-note-editor").hidden=false;el("reader-note-editor").scrollIntoView({block:"nearest"});});
  el("reader-cancel-note").addEventListener("click",()=>{hideEditor();getSelection()?.removeAllRanges();if(deferredRefit)panelRefit();});
  function entry(kind,extra){return {id:crypto.randomUUID(),doc:docKey,title:String(book.relative||"Document").slice(0,300),format:pdf?"PDF":"EPUB",index,kind,quote:"",note:"",tag:"",created:new Date().toISOString(),...extra};}
  el("reader-save-note").addEventListener("click",()=>{if(busy||!pending||pending.doc!==docKey||pending.index!==index||renderedIndex!==index)return;const a=notes();if(a.length>=300){message(tr("web.reader.notes_limit"));return;}if(currentNotes().filter(n=>n.kind==="quote").map(n=>anchor(n,textHost().textContent)).filter(Boolean).some(n=>n.start<pending.end&&n.end>pending.start)){message(tr("web.reader.overlap"));return;}const n=entry("quote",{...pending,color:el("reader-color").value,note:el("reader-note").value.trim().slice(0,1500),tag:el("reader-note-tag").value.trim().slice(0,80)});if(commitNotes([n,...a])){hideEditor();getSelection()?.removeAllRanges();paintHighlights();renderNotebook();message(tr("web.reader.note_saved"));if(deferredRefit)panelRefit();}});
  el("reader-bookmark").addEventListener("click",()=>{if(busy||!docKey||renderedIndex!==index)return;const a=notes(),old=currentNotes().find(n=>n.kind==="bookmark");if(!old&&a.length>=300){message(tr("web.reader.notes_limit_reached"));return;}if(commitNotes(old?a.filter(n=>n.id!==old.id):[entry("bookmark",{}),...a])){renderNotebook();message(old?tr("web.reader.bookmark_removed"):tr("web.reader.bookmark_saved"));}});
  el("reader-pdf-text-toggle").addEventListener("click",()=>{const panel=el("reader-pdf-text-panel");panel.hidden=!panel.hidden;el("reader-pdf-text-toggle").setAttribute("aria-expanded",String(!panel.hidden));if(!panel.hidden)panel.scrollIntoView({block:"nearest"});});
  function renderNotebook(){
    const all=notes(),filter=el("reader-notes-filter"),kind=el("reader-notes-kind").value,q=el("reader-notes-query").value.trim().toLocaleLowerCase(),tagFilter=el("reader-notes-tag"),tag=tagFilter.value;tagFilter.replaceChildren(new Option(tr("web.copy.all_topics"),""));for(const t of [...new Set(all.map(n=>typeof n.tag==="string"?n.tag:"").filter(Boolean))].sort((a,b)=>a.localeCompare(b)))tagFilter.add(new Option(t,t));tagFilter.value=[...tagFilter.options].some(o=>o.value===tag)?tag:"";const visible=(filter.value==="current"?all.filter(n=>n.doc===docKey):all).filter(n=>(kind==="all"||n.kind===kind)&&(!tagFilter.value||n.tag===tagFilter.value)&&(!q||[n.title,n.note,n.quote,n.tag||""].some(t=>String(t).toLocaleLowerCase().includes(q))));el("reader-notes-count").textContent=tr("web.library.items",{shown:visible.length,total:all.length});
    const list=el("reader-notes-list");list.replaceChildren();const bookmark=currentNotes().some(n=>n.kind==="bookmark");el("reader-bookmark").setAttribute("aria-pressed",String(bookmark));el("reader-bookmark").querySelector("span").textContent=bookmark?tr("web.reader.bookmark_added"):tr("reader.bookmark");
    const heading=n=>n.title+" · "+(n.format==="PDF"?"Page ":"Chapitre ")+(n.index+1);
    for(const n of visible){const card=document.createElement("article");card.className="notebook-entry";const h=document.createElement("h3");h.textContent=heading(n);card.append(h);if(typeof n.tag==="string"&&n.tag){const tag=document.createElement("p");tag.className="note-tag";tag.textContent=n.tag;card.append(tag);}if(n.kind==="quote"){const q=document.createElement("blockquote");q.className=colors.includes(n.color)?"reader-highlight "+n.color:"";q.textContent=n.quote;card.append(q);}else{const p=document.createElement("p");p.textContent=tr("reader.bookmark");card.append(p);}if(n.note){const p=document.createElement("p");p.textContent=n.note;card.append(p);}
      const actions=document.createElement("div");actions.className="actions";if(n.doc===docKey&&!panel.hidden){const go=document.createElement("button");go.textContent=tr("web.reader.open_passage");go.addEventListener("click",()=>{if(!busy&&book&&n.index<count){jump(n.index);if(innerWidth<1051)showNotes(false);}});actions.append(go);}else if(/^sha256:[a-f0-9]{64}$/.test(n.doc)){const go=document.createElement("button");go.textContent=tr("web.reader.find_document");go.addEventListener("click",async()=>{try{const d=await window.LisbookLibrary.documents.get(n.doc);if(!d?.file){if(android){let source;try{source=JSON.parse(localStorage.getItem("lisbook-native-source-"+n.doc)||"null");}catch{}if(source&&/^[a-f0-9]{32}$/.test(source.key)){location.href="reader.html?"+(source.linked?"linked":"localdoc")+"="+source.key+"&section="+encodeURIComponent(n.index)+"&identity="+encodeURIComponent(n.doc);return;}}message(tr("web.reader.missing_copy"));el("reader-saved-status").textContent=tr("web.reader.missing_copy");return;}await openFile(d.file,false,true);if(docKey===n.doc)await jump(n.index);}catch{message(tr("web.reader.document_unavailable"));}});actions.append(go);}
      const edit=document.createElement("button");edit.textContent=tr("web.reader.edit_note");edit.addEventListener("click",async()=>{const value=await readerDialog(tr("web.reader.personal_note"),{value:n.note||""});if(value!==null&&commitNotes(notes().map(x=>x.id===n.id?{...x,note:value.slice(0,1500)}:x))){renderNotebook();message(tr("web.reader.note_changed"));}});actions.append(edit);const tagEdit=document.createElement("button");tagEdit.textContent=tr("web.reader.classify");tagEdit.addEventListener("click",async()=>{const value=await readerDialog(tr("web.reader.topic_prompt"),{value:n.tag||""});if(value!==null&&commitNotes(notes().map(x=>x.id===n.id?{...x,tag:value.trim().slice(0,80)}:x)))renderNotebook();});actions.append(tagEdit);const remove=document.createElement("button");remove.textContent=tr("web.library.delete");remove.addEventListener("click",async()=>{if(!await readerDialog(tr("web.reader.delete_note_prompt"),{confirmLabel:tr("web.library.delete")}))return;if(commitNotes(notes().filter(x=>x.id!==n.id))){paintHighlights();renderNotebook();message(tr("web.reader.note_deleted"));}});actions.append(remove);card.append(actions);list.append(card);}
    if(!visible.length)list.append(emptyMessage(tr("web.reader.no_notes")));
    el("reader-notes-export").value=visible.map(n=>"## "+heading(n)+"\n"+(n.kind==="quote"?n.quote.split("\n").map(l=>"> "+l).join("\n"):tr("reader.bookmark"))+(n.note?"\n\n"+n.note:"")+(n.tag?"\n\nThème : "+n.tag:"")).join("\n\n---\n\n");
  }
  el("reader-notes-filter").addEventListener("change",renderNotebook);el("reader-notes-kind").addEventListener("change",renderNotebook);el("reader-notes-query").addEventListener("input",renderNotebook);el("reader-notes-tag").addEventListener("change",renderNotebook);el("reader-export-download").addEventListener("click",()=>{const url=URL.createObjectURL(new Blob([el("reader-notes-export").value],{type:"text/markdown;charset=utf-8"}));const a=document.createElement("a");a.href=url;a.download="lisbook-notes.md";a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);});renderNotebook();
  function update(){el("reader-footer-section").textContent=count?tr(pdf?"web.reader.page_progress":"web.reader.section_progress",{current:index+1,total:count}):"";el("reader-footer-title").textContent=pdf?"":(el("chapter-title").textContent||"");el("reader-annotate").disabled=busy||!docKey||renderedIndex!==index;el("reader-bookmark").disabled=busy||!docKey||renderedIndex!==index;theme.disabled=!!pdf;size.disabled=!!pdf;rotation.hidden=!pdf;rotation.disabled=busy||!pdf;document.querySelector('label[for="reader-rotation"]').hidden=!pdf;for(const id of ["reader-theme","reader-size","reader-font","reader-line","reader-width","reader-zoom"]){const control=el(id),hide=id==="reader-zoom"?!pdf:!!pdf;control.hidden=hide;const label=document.querySelector(`label[for="${id}"]`);if(label)label.hidden=hide;}prev.disabled=busy||(!horizontal()&&index<=0);next.disabled=busy||(!horizontal()&&index>=count-1);el("reader-page").textContent=count?(android?tr(pdf?"web.reader.page_progress":"web.reader.section_progress",{current:index+1,total:count}):(index+1)+" / "+count):"";el("reader-focus-page").textContent=el("reader-page").textContent;el("reader-focus-prev").disabled=prev.disabled;el("reader-focus-next").disabled=next.disabled;el("reader-focus-annotate").disabled=el("reader-annotate").disabled;el("reader-jump").max=String(count||1);el("reader-jump").value=String(index+1);el("reader-jump").disabled=busy;el("reader-jump-go").disabled=busy;el("reader-zoom").disabled=!pdf;const flowOptions=el("reader-flow").options;flowOptions[0].textContent=pdf?tr("web.reader.single_page"):tr("web.reader.vertical_scroll");flowOptions[1].textContent=pdf?(android?tr("web.reader.adaptive_spread"):tr("web.reader.spread")):tr("web.reader.adaptive_pages");for(const k of ["reader-font","reader-line","reader-width"])el(k).disabled=!!pdf;paintProgress();el("reader-location").textContent=android?(pdf?tr("web.reader.pdf_document"):tr("web.reader.epub_book")):(pdf?"PDF":"EPUB")+" · "+tr(pdf?"web.reader.page_progress":"web.reader.section_progress",{current:index+1,total:count});
    const settingsLabel=pdf?tr("web.reader.pdf_layout"):tr("web.reader.epub_layout");
    const settingsToggle=el("reader-settings-toggle");
    settingsToggle.setAttribute("aria-label",settingsLabel);
    settingsToggle.title=settingsLabel;
    settingsHeading.textContent=settingsLabel;
    el("reader-jump").setAttribute("aria-label",pdf?tr("web.reader.page_number"):tr("web.reader.section_number"));
    activeToc();
  }
  async function render(refit=false){
    if(busy||!book)return;clearTimeout(panelFitTimer);deferredRefit=false;const keepPdfText=refit&&!el("reader-pdf-text-panel").hidden;document.body.dataset.readerFormat=pdf?"pdf":"epub";busy=true;renderedIndex=-1;hideEditor();getSelection()?.removeAllRanges();el("reader-pdf-text-panel").hidden=true;el("reader-pdf-text-toggle").hidden=true;el("reader-pdf-text-toggle").setAttribute("aria-expanded","false");message("");update();status.textContent=tr("common.loading");
    try{
      if(pdf){
        const page=await pdf.getPage(index+1);
        const original=viewOf(page,1);renderedGeometry=geometry();
        if(android)panel.style.setProperty("--reader-pdf-viewport",pdfPageHeight()+"px");
        el("reader-spread").classList.toggle("double",spread());const available=Math.max(120,spread()?(el("reader-stage").clientWidth-36)/2:el("reader-stage").clientWidth-24),zoom=el("reader-zoom").value;const target=zoom==="fit"?available/original.width:zoom==="page"?Math.min(available/original.width,pdfPageHeight()/original.height):Number(zoom);const scale=Math.min(3,Math.max(.1,target),Math.sqrt(12_000_000/(original.width*original.height)));
        const viewport=viewOf(page,scale);
        if(!Number.isFinite(viewport.width)||!Number.isFinite(viewport.height)||viewport.width*viewport.height>12_100_000)throw Error("Page dimensions exceed reader limit.");
        canvas.width=Math.ceil(viewport.width);canvas.height=Math.ceil(viewport.height);
        await page.render({canvas,canvasContext:canvas.getContext("2d"),viewport}).promise;
        el("reader-pdf-page").hidden=false;canvas.hidden=false;el("reader-text").hidden=true;canvas.classList.toggle("pdf-zoomed",!["fit","page"].includes(el("reader-zoom").value));const extracted=await page.getTextContent();const text=pdfSelection(extracted.items,viewport);el("reader-pdf-text").textContent=text;el("reader-pdf-text-toggle").hidden=false;if(keepPdfText&&text){el("reader-pdf-text-panel").hidden=false;el("reader-pdf-text-toggle").setAttribute("aria-expanded","true");}if(!text){el("reader-pdf-text-toggle").disabled=true;message(tr("web.reader.no_ocr"));}else el("reader-pdf-text-toggle").disabled=false;try{await renderSecond();}catch{el("reader-second-page").hidden=true;message(tr("web.reader.second_page_failed"));}
      }else{
        const chapter=epub?await epub.chapter(index):await invoke("epub_chapter",{id,index});
        epubStyles=chapter.styles||[];epubAnchors=chapter.anchors||[];chapterImages(chapter.images);el("chapter-title").textContent=/^Chapter \d+$/i.test(chapter.title)?tr("web.copy.section_number",{number:index+1}):chapter.title;el("chapter-text").textContent=chapter.text;
        if(android){
          const leadingLine=chapter.text.trimStart().split("\n",1)[0].trim();
          el("reader-text").classList.toggle("duplicate-chapter-title",leadingLine===el("chapter-title").textContent);
        }
        el("reader-text").classList.toggle("illustration-only",!chapter.text.trim()&&!!chapter.images?.length);el("reader-text").classList.toggle("empty-section",!chapter.text.trim()&&!chapter.images?.length);if(!chapter.text.trim()&&!chapter.images?.length)message(tr("web.reader.empty_section"));
        el("reader-text").hidden=false;canvas.hidden=true;el("reader-pdf-page").hidden=true;el("reader-second-page").hidden=true;el("reader-spread").classList.remove("double");el("chapter-text").scrollLeft=0;
      }
      renderedIndex=index;if(docKey&&window.LisbookLibrary)window.LisbookLibrary.documents.change(docKey,{opened:true}).catch(()=>{});paintHighlights();renderNotebook();status.textContent=pdf?tr("web.reader.pdf_ready"):tr("web.reader.book_ready");document.body.dataset.readerFormat=pdf?"pdf":"epub";if(docKey)try{localStorage.setItem("lisbook-position-"+docKey,String(index));}catch{}
      if(book.localdoc)try{localStorage.setItem("lisbook-document-"+book.localdoc,String(index));localStorage.setItem("lisbook-native-source-"+docKey,JSON.stringify({key:book.localdoc,linked:!!linked}));}catch{}
    }catch(e){status.textContent=tr("web.reader.render_error",{error:String(e)});message(tr("web.reader.section_error",{error:String(e)}));}
    finally{busy=false;update();syncHorizontal();if(exitPending)exitReader();}
  }
  async function move(delta){if(horizontal()){const {host,max,stride}=pageMetrics();if(delta>0&&host.scrollLeft<max-2||delta<0&&host.scrollLeft>2){const page=delta>0?Math.floor((host.scrollLeft+2)/stride)+1:Math.ceil((host.scrollLeft-2)/stride)-1;host.scrollLeft=Math.max(0,Math.min(max,page*stride));syncHorizontal();saveScroll();return;}}const before=index;await jump(index+delta);if(delta<0&&index!==before&&horizontal()){const host=el("chapter-text");host.scrollLeft=host.scrollWidth;syncHorizontal();saveScroll();}}
  let swipeStart=null;const flowHost=el("chapter-text");flowHost.addEventListener("touchstart",e=>{if(!android||!horizontal()||e.touches.length!==1||getSelection()?.toString())return;const t=e.touches[0];swipeStart={x:t.clientX,y:t.clientY,left:flowHost.scrollLeft,at:Date.now()};},{passive:true});flowHost.addEventListener("touchend",e=>{const start=swipeStart;swipeStart=null;if(!start||!horizontal()||!e.changedTouches.length||getSelection()?.toString())return;const t=e.changedTouches[0],dx=t.clientX-start.x,dy=t.clientY-start.y;if(Math.abs(dx)<50||Math.abs(dx)<Math.abs(dy)*1.5||Date.now()-start.at>900)return;flowHost.scrollLeft=start.left;move(dx<0?1:-1);},{passive:true});flowHost.addEventListener("touchcancel",()=>swipeStart=null,{passive:true});
  el("reader-horizontal-prev").addEventListener("click",()=>move(-1));el("reader-horizontal-next").addEventListener("click",()=>move(1));el("chapter-text").addEventListener("scroll",()=>{syncHorizontal();clearTimeout(scrollTimer);scrollTimer=setTimeout(saveScroll,350);},{passive:true});
  prev.addEventListener("click",()=>move(-1));
  next.addEventListener("click",()=>move(1));
  el("reader-default").addEventListener("click",()=>invoke("open_document",{id}).catch(e=>{status.textContent=String(e);}));
  let scrollTimer,restoringScroll=false;
  function scrollKey(){return "lisbook-scroll-"+docKey;}
  function scrollPosition(){if(horizontal()){const h=el("chapter-text");return Math.max(0,Math.min(1,h.scrollLeft/Math.max(1,h.scrollWidth-h.clientWidth)));}const stage=el("reader-stage"),rect=stage.getBoundingClientRect();return Math.max(0,Math.min(1,-rect.top/Math.max(1,rect.height-120)));}
  function saveScroll(){if(!docKey||busy||restoringScroll||panel.hidden||renderedIndex!==index||!document.body.classList.contains("reading-mode"))return;try{localStorage.setItem(scrollKey(),JSON.stringify({index,ratio:scrollPosition(),horizontal:horizontal()}));}catch{}}
  window.addEventListener("scroll",()=>{if(android&&epub&&!horizontal()&&!panel.hidden)paintProgress();clearTimeout(scrollTimer);scrollTimer=setTimeout(saveScroll,350);},{passive:true});
  async function restoreScroll(){let saved;try{saved=JSON.parse(localStorage.getItem(scrollKey())||"null");}catch{}if(!saved||saved.index!==index||!Number.isFinite(saved.ratio)||saved.ratio<0||saved.ratio>1)return;restoringScroll=true;await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)));if(horizontal()){const h=el("chapter-text");if(saved.horizontal)h.scrollLeft=saved.ratio*Math.max(0,h.scrollWidth-h.clientWidth);syncHorizontal();}else if(!saved.horizontal){const rect=el("reader-stage").getBoundingClientRect();window.scrollTo(0,Math.max(0,window.scrollY+rect.top+saved.ratio*Math.max(1,rect.height-120)));}restoringScroll=false;}
  function restorePosition(){try{index=Math.max(0,Math.min(count-1,Number(localStorage.getItem("lisbook-position-"+docKey))||0));}catch{index=0;}}
  async function loadPdf(bytes){pdfRotation=0;rotation.value="0";const lib=await import("./vendor/pdf.mjs");lib.GlobalWorkerOptions.workerSrc=new URL("./vendor/pdf.worker.mjs",location.href).href;pdfTask=lib.getDocument({data:new Uint8Array(bytes),isEvalSupported:false,disableFontFace:true,useSystemFonts:true,enableXfa:false,useWasm:false,maxImageSize:16000000,canvasMaxAreaInBytes:64000000});pdf=await pdfTask.promise;count=pdf.numPages;}
  async function openFile(file,keep,savedCopy=false,savedVideo=false){
    if(!file||busy)return;
    saveScroll();
    searchToken++;
    tocToken++;
    el("reader-search-results").replaceChildren();
    el("reader-search-status").textContent="";
    el("reader-search-stop").hidden=true;
    el("reader-search-more").hidden=true;
    searchDocument="";
    readingMode(false);
    busy=true;
    readerFile.disabled=chooseFile.disabled=true;
    try{
      if(pdfTask){await pdfTask.destroy();pdfTask=null;pdf=null;}
      epub=null;
      clearImages();
      epubStyles=[];epubAnchors=[];epubArt=[];
      book=null;docKey="";renderedIndex=-1;
      hideEditor();
      index=0;count=0;
      renderNotebook();
      canvas.hidden=true;
      el("reader-text").hidden=true;
      panel.hidden=true;
      closeVideo();
      displayFile(file.name,"",file.size);
      status.textContent=tr("common.loading");
      if(/\.pdf$/i.test(file.name)){
        if(file.size>32*1024*1024)throw Error(tr("web.reader.pdf_limit"));
        const bytes=await file.arrayBuffer();
        docKey=await fingerprint(bytes);
        await loadPdf(bytes);
      }else if(/\.epub$/i.test(file.name)){
        if(file.size>64*1024*1024)throw Error(tr("web.reader.epub_limit"));
        docKey=await fingerprint(await file.arrayBuffer());
        epub=await window.LisbookWebReader.openEpub(file);
        count=epub.count;
      }else if(file.type.startsWith("video/")||/\.(mp4|mkv|webm|m4v)$/i.test(file.name)){
        if(!window.LisbookLibrary.validVideo(file))throw Error(tr("video.invalid"));
        videoFile=file;videoId=typeof savedVideo==="string"?savedVideo:null;
        const previous=videoId?window.LisbookLibrary.videos.progress(videoId):null;
        resumeAt=previous?.position||0;restoringVideo=!!videoId;
        videoUrl=URL.createObjectURL(file);
        videoStatus.textContent=tr("common.loading");
        videoPanel.hidden=false;video.hidden=false;videoOptions.show();if(videoId)linkVideoNeighbours(videoId);
        videoSave.hidden=android||savedVideo;
        if(!android&&!savedVideo)videoLibraryStatus.textContent=tr("video.temporary");
        video.src=videoUrl;
        status.textContent=tr("web.reader.video_prompt");
        return;
      }else throw Error(tr("web.reader.unsupported"));
      book={relative:file.name};
      if(keep)try{
        let coverBlob=null;
        try{
          if(epub)coverBlob=await epub.cover();
          else if(pdf){
            const page=await pdf.getPage(1),original=page.getViewport({scale:1});
            const view=page.getViewport({scale:Math.min(240/original.width,360/original.height)});
            const thumb=document.createElement("canvas");
            thumb.width=Math.max(1,Math.ceil(view.width));
            thumb.height=Math.max(1,Math.ceil(view.height));
            await page.render({canvas:thumb,canvasContext:thumb.getContext("2d"),viewport:view}).promise;
            coverBlob=await new Promise(resolve=>thumb.toBlob(resolve,"image/png"));
          }
        }catch{}
        await storeDocument(file,docKey,coverBlob);
        savedCopy=true;
        refreshDocuments();
      }catch(e){el("reader-saved-status").textContent=tr("web.reader.save_copy_error",{error:String(e.message||e)});}
      restorePosition();
      el("reader-default").hidden=true;
      panel.hidden=false;
      busy=false;
      readingMode(true);
      const openedKey=docKey;
      await render();
      if(panel.hidden)return;
      await restoreScroll();
      makeToc();
      if(savedCopy&&docKey===openedKey&&renderedIndex===index&&!panel.hidden)signalSavedDocument(openedKey,file.name);
    }catch(e){status.textContent=tr("web.reader.open_error",{error:String(e)});}
    finally{busy=false;readerFile.disabled=chooseFile.disabled=false;}
  }
  let documentDb;
  function openDocuments(){if(!documentDb)documentDb=new Promise((resolve,reject)=>{const r=indexedDB.open("lisbook.documents",1);r.onupgradeneeded=()=>r.result.createObjectStore("documents",{keyPath:"key"});r.onsuccess=()=>{r.result.onversionchange=()=>{r.result.close();documentDb=null;};resolve(r.result);};r.onerror=()=>reject(r.error);r.onblocked=()=>reject(Error("Bibliothèque occupée"));}).catch(e=>{documentDb=null;throw e;});return documentDb;}
  async function documentTransaction(mode,work){const db=await openDocuments();return new Promise((resolve,reject)=>{const tx=db.transaction("documents",mode),store=tx.objectStore("documents");let result,reason;tx.oncomplete=()=>resolve(result);tx.onerror=()=>reject(reason||tx.error);tx.onabort=()=>reject(reason||tx.error||Error("Stockage indisponible"));try{const r=work(store,tx,e=>{reason=e;tx.abort();});if(r)r.onsuccess=()=>{result=r.result;};}catch(e){reason=e;tx.abort();}});}
  function storeDocument(file,key,coverBlob=null){return documentTransaction("readwrite",(store,tx,fail)=>{const r=store.getAll();r.onsuccess=()=>{try{const others=r.result.filter(x=>x.key!==key);if(others.length>=30||others.reduce((sum,x)=>sum+x.file.size,0)+file.size>256*1024*1024)throw Error("Limite locale de 30 documents ou 256 Mio");const old=r.result.find(x=>x.key===key);store.put({...old,key,name:file.name.slice(0,300),file,coverBlob:coverBlob&&coverBlob.size<=2097152?coverBlob:old?.coverBlob||null,updated:Date.now(),lastRead:Date.now()});}catch(e){fail(e);}};});}
  async function refreshDocuments(){
    const list=el("reader-saved-list");
    try{
      const docs=await documentTransaction("readonly",store=>store.getAll());
      docs.sort((a,b)=>b.updated-a.updated);
      list.replaceChildren();
      for(const d of docs){
        const row=document.createElement("article");
        row.className="reader-saved-item";
        const info=document.createElement("div"),title=document.createElement("strong"),meta=document.createElement("p");
        const pdfDocument=/\.pdf$/i.test(d.name);
        title.textContent=window.LisbookLibrary.fileDisplayTitle(d.name)+(d.favorite?" · ♥":"");title.title=d.name;title.className="reader-saved-title";
        let position=0;
        try{position=Number(localStorage.getItem("lisbook-position-"+d.key))||0;}catch{}
        meta.textContent=(pdfDocument?"PDF":"EPUB")+" · "+tr(pdfDocument?"web.copy.page_number":"web.copy.section_number",{number:position+1})+(d.collection?" · "+d.collection:"");
        info.append(title,meta);
        const resume=textButton(tr("web.copy.resume"),()=>openFile(d.file,false,true));
        const remove=textButton(tr("web.reader.remove_copy"),async()=>{
          if(!await readerDialog(tr("web.reader.remove_prompt"),{confirmLabel:tr("web.copy.remove")}))return;
          try{
            await documentTransaction("readwrite",store=>store.delete(d.key));
            signalSavedDocument(d.key);
            refreshDocuments();
          }catch{el("reader-saved-status").textContent=tr("web.reader.remove_failed");}
        });
        const cover=document.createElement("span");
        cover.className="reader-document-cover";
        cover.setAttribute("aria-hidden","true");
        cover.textContent=pdfDocument?"PDF":"EPUB";
        window.LisbookLibrary.localCover(cover,d);
        const actions=document.createElement("div");
        actions.className="ui-actions reader-document-actions";
        resume.classList.add("ui-button");
        remove.classList.add("ui-button");
        actions.append(resume,remove);
        row.append(cover,info,actions);
        list.append(row);
      }
      if(!docs.length)list.append(emptyMessage(tr("web.reader.empty_documents")));
    }catch{el("reader-saved-status").textContent=tr("web.reader.storage_unavailable");}
  }
  chooseFile.addEventListener("click",()=>readerFile.click());
  readerFile.addEventListener("change",()=>openFile(readerFile.files[0],el("reader-keep").checked));
  el("reader-local").classList.add("reader-picker-ready");
  refreshDocuments();
  const savedVideoId=params.get("video");
  if(!android&&savedVideoId&&/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(savedVideoId))try{
    const saved=await window.LisbookLibrary.videos.get(savedVideoId);
    if(saved?.file)await openFile(saved.file,false,false,savedVideoId);
    else status.textContent=tr("web.reader.local_missing");
  }catch{status.textContent=tr("web.reader.reopen_failed");}
  if(hasSavedCopy&&!savedVideoId)try{
    const d=await window.LisbookLibrary.documents.get(savedKey);
    if(d?.file)await openFile(d.file,false,true);
    else status.textContent=tr("web.reader.local_missing");
  }catch{status.textContent=tr("web.reader.reopen_failed");}
  if(typeof ResizeObserver==="function"){
    const observer=new ResizeObserver(()=>{if(horizontal()&&!panel.hidden)syncHorizontal();});
    observer.observe(el("chapter-text"));
    const chrome=new Map([[topbar,"--reader-top-height"],[annotationBar,"--reader-annotation-height"],[footer,"--reader-footer-height"]]);
    const chromeObserver=new ResizeObserver(entries=>{
      for(const {target} of entries){
        const height=Math.ceil(target.getBoundingClientRect().height);
        panel.style.setProperty(chrome.get(target),height+"px");
      }
    });
    for(const element of chrome.keys())chromeObserver.observe(element);
  }
  window.addEventListener("resize",()=>panelRefit());
  window.addEventListener("pagehide",()=>{saveScroll();if(pdfTask)pdfTask.destroy().catch(()=>{});closeVideo();clearImages();});
  // Local virtual origin only. XHR is a second transport for WebView fetch failures.
  // Never retry an explicit missing/denied response or fall back to the internet.
  async function readNativeResource(path,kind){
    if(!nativeShell||!/^\/(linked|saved)-ebook\/[a-f0-9]{32}\/(metadata|book)$/.test(path))throw Error("Invalid local reader source");
    const missing=()=>Object.assign(new Error("Local document missing"),{missing:true});
    let response;
    try{response=await fetch(path,{cache:"no-store",credentials:"same-origin"});}
    catch{
      return new Promise((resolve,reject)=>{
        const xhr=new XMLHttpRequest();xhr.open("GET",path,true);xhr.responseType=kind==="json"?"json":"blob";xhr.timeout=20000;
        xhr.onload=()=>{if(xhr.status===404||xhr.status===403)reject(missing());else if(xhr.status!==200||!xhr.response)reject(Error("Local reader request failed"));else resolve(xhr.response);};
        xhr.onerror=xhr.ontimeout=xhr.onabort=()=>reject(Error("Local reader request failed"));xhr.send();
      });
    }
    if(response.status===404||response.status===403)throw missing();
    if(!response.ok)throw Error("Local reader request failed");
    return kind==="json"?response.json():response.blob();
  }
  if(nativeKey&&/^[a-f0-9]{32}$/.test(nativeKey)){
    el("reader-local").hidden=true;el("reader-default").hidden=true;
    const recovery=document.createElement("div");recovery.className="ui-actions reader-source-recovery";recovery.hidden=true;
    const retry=document.createElement("button"),pick=document.createElement("button");retry.type=pick.type="button";retry.className="ui-button";pick.className="ui-button ui-button--primary";
    retry.textContent=tr("common.retry");pick.textContent=tr("web.copy.choose_file");recovery.append(retry,pick);status.after(recovery);
    retry.addEventListener("click",()=>loadNativeDocument());pick.addEventListener("click",()=>{el("reader-local").hidden=false;chooseFile.click();});
    readerFile.addEventListener("change",()=>{if(readerFile.files.length)recovery.hidden=true;});
    async function loadNativeDocument(){
      if(busy)return;busy=true;recovery.hidden=true;status.textContent=tr("common.loading");
      try{
        const base=(linked?"/linked-ebook/":"/saved-ebook/")+nativeKey;
        const meta=await readNativeResource(base+"/metadata","json");if(!meta||!["pdf","epub"].includes(meta.kind)||typeof meta.title!=="string")throw Error("Invalid metadata");
        const blob=await readNativeResource(base+"/book","blob");if(!blob.size)throw Error("Empty local document");
        if(blob.size>64*1024*1024)throw Error(tr("web.reader.document_limit"));docKey=await fingerprint(await blob.arrayBuffer());displayFile(meta.fileName||meta.title,meta.kind,blob.size);
        if(meta.kind==="pdf"){if(blob.size>32*1024*1024)throw Error(tr("web.reader.pdf_limit"));await loadPdf(await blob.arrayBuffer());}
        else{epub=await window.LisbookWebReader.openEpub(blob);count=epub.count;}
        book={relative:meta.title,localdoc:nativeKey};restorePosition();try{if(localStorage.getItem("lisbook-position-"+docKey)===null)index=Math.max(0,Math.min(count-1,Number(localStorage.getItem("lisbook-document-"+nativeKey))||0));}catch{}
        const requestedSection=params.get("section"),requestedIdentity=params.get("identity");const exact=requestedSection!==null&&requestedIdentity===docKey&&/^\d{1,6}$/.test(requestedSection)&&Number(requestedSection)<count;if(exact)index=Number(requestedSection);el("reader-panel").hidden=false;readingMode(true);busy=false;await render();if(!exact)await restoreScroll();makeToc();
      }catch(e){
        if(pdfTask){await pdfTask.destroy().catch(()=>{});pdfTask=null;pdf=null;}epub=null;book=null;docKey="";count=0;el("reader-panel").hidden=true;readingMode(false);resetFileTitle();
        status.textContent=tr(e.missing?"web.reader.source_missing":"web.reader.source_unavailable");recovery.hidden=false;el("reader-local").hidden=false;
      }finally{busy=false;}
    }
    await loadNativeDocument();return;
  }
  if(!core||!id)return;
  el("reader-local").hidden=true;
  try{
    book=(await invoke("library_items")).find(x=>x.id===id&&["pdf","epub"].includes(x.kind)&&x.available);
    if(!book)throw Error("Document not indexed or unavailable.");
    displayFile(book.relative,book.kind,book.bytes||book.size);el("reader-panel").hidden=false;prev.disabled=next.disabled=true;
    if(book.kind==="pdf"){
      const bytes=new Uint8Array(await invoke("read_pdf",{id}));docKey=await fingerprint(bytes);await loadPdf(bytes);
    }else{const bytes=new Uint8Array(await invoke("read_epub",{id}));epub=await window.LisbookWebReader.openEpub(new Blob([bytes],{type:"application/epub+zip"}));count=epub.count;docKey="desktop-epub:"+id;}
    restorePosition();readingMode(true);await render();await restoreScroll();makeToc();
  }catch(e){status.textContent=tr("web.reader.embedded_error",{error:String(e)});}

});
