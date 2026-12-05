"use strict";
document.addEventListener("DOMContentLoaded",async()=>{
  if(navigator.userAgent.includes("LisbookAndroid/"))document.documentElement.classList.add("android-shell");
  const core=window.__TAURI__?.core;
  const el=id=>document.getElementById(id),status=el("reader-status"),canvas=el("reader-canvas");
  const raw=new URLSearchParams(location.search).get("id");
  const localdoc=navigator.userAgent.includes("LisbookAndroid/")?new URLSearchParams(location.search).get("localdoc"):null;
  const id=raw&&/^[1-9]\d{0,14}$/.test(raw)?Number(raw):null,invoke=(name,args={})=>core.invoke(name,args);
  let count=0,index=0,pdf=null,pdfTask=null,epub=null,book=null,busy=false,videoUrl=null,docKey="",renderedIndex=-1,pending=null;
  const prev=el("reader-prev"),next=el("reader-next");
  const theme=el("reader-theme"),size=el("reader-size");function preferences(){el("reader-text").dataset.theme=theme.value;el("reader-text").dataset.size=size.value;try{localStorage.setItem("lisbook-reader-theme",theme.value);localStorage.setItem("lisbook-reader-size",size.value);}catch{}}try{const t=localStorage.getItem("lisbook-reader-theme"),s=localStorage.getItem("lisbook-reader-size");if(["dark","paper","light"].includes(t))theme.value=t;if(["small","normal","large"].includes(s))size.value=s;}catch{}theme.addEventListener("change",preferences);size.addEventListener("change",preferences);preferences();
  // Stable file-content identity for imported and downloaded editions. No network.
  async function fingerprint(bytes){const hash=await crypto.subtle.digest("SHA-256",bytes);return "sha256:"+Array.from(new Uint8Array(hash),x=>x.toString(16).padStart(2,"0")).join("");}
  const notesKey="lisbook-active-reading-v1",colors=["yellow","green","blue","pink"],activeStatus=el("reader-active-status");
  function notes(){try{const a=JSON.parse(localStorage.getItem(notesKey)||"[]");return Array.isArray(a)?a.filter(n=>n&&typeof n.id==="string"&&typeof n.doc==="string"&&Number.isInteger(n.index)&&n.index>=0&&["quote","bookmark"].includes(n.kind)&&typeof n.title==="string"&&typeof n.quote==="string"&&typeof n.note==="string").slice(0,300):[];}catch{return [];}}
  function commitNotes(a){try{localStorage.setItem(notesKey,JSON.stringify(a));return true;}catch{activeStatus.textContent="Stockage indisponible : annotation non enregistrée.";return false;}}
  function message(s){activeStatus.textContent=s;}
  function textHost(){return pdf?el("reader-pdf-text"):el("chapter-text");}
  function hideEditor(){pending=null;el("reader-note-editor").hidden=true;el("reader-note").value="";}
  function currentNotes(){return notes().filter(n=>n.doc===docKey&&n.index===index);}
  function anchor(n,text){
    if(Number.isInteger(n.start)&&Number.isInteger(n.end)&&n.start>=0&&n.end>n.start&&text.slice(n.start,n.end)===n.quote)return n;
    // Formatting changes may shift offsets. Reanchor only a unique, exact passage.
    if(!n.quote)return null;const start=text.indexOf(n.quote);if(start<0||text.indexOf(n.quote,start+1)>=0)return null;return {...n,start,end:start+n.quote.length};
  }
  function paintHighlights(){
    if(renderedIndex!==index||!docKey)return;const host=textHost(),text=host.textContent,marks=currentNotes().filter(n=>n.kind==="quote"&&colors.includes(n.color)).map(n=>anchor(n,text)).filter(Boolean).sort((a,b)=>a.start-b.start||b.end-a.end);
    const fragment=document.createDocumentFragment();let pos=0;
    for(const n of marks){if(n.start<pos)continue;fragment.append(document.createTextNode(text.slice(pos,n.start)));const mark=document.createElement("mark");mark.className="reader-highlight "+n.color;mark.textContent=n.quote;fragment.append(mark);pos=n.end;}
    fragment.append(document.createTextNode(text.slice(pos)));host.replaceChildren(fragment);
  }
  function captureSelection(){
    if(busy||!docKey||renderedIndex!==index)return;const selection=getSelection(),host=textHost();if(!selection||selection.rangeCount!==1||selection.isCollapsed)return;
    const range=selection.getRangeAt(0);if(!host.contains(range.startContainer)||!host.contains(range.endContainer))return;
    const before=document.createRange();before.selectNodeContents(host);before.setEnd(range.startContainer,range.startOffset);const start=before.toString().length,quote=range.toString();if(!quote.trim()||quote.length>1500){message("Sélectionnez un passage de 1 à 1 500 caractères.");return;}
    if(host.textContent.slice(start,start+quote.length)!==quote)return;
    pending={doc:docKey,index,start,end:start+quote.length,quote};
  }
  document.addEventListener("selectionchange",captureSelection);
  el("reader-annotate").addEventListener("pointerdown",captureSelection);
  el("reader-annotate").addEventListener("click",()=>{captureSelection();if(busy||!pending||pending.doc!==docKey||pending.index!==index||renderedIndex!==index){message("Sélectionnez d’abord une phrase dans le chapitre ou le texte PDF.");return;}el("reader-quote").textContent=pending.quote;el("reader-note-editor").hidden=false;el("reader-note-editor").scrollIntoView({block:"nearest"});});
  el("reader-cancel-note").addEventListener("click",hideEditor);
  function entry(kind,extra){return {id:crypto.randomUUID(),doc:docKey,title:String(book.relative||"Document").slice(0,300),format:pdf?"PDF":"EPUB",index,kind,quote:"",note:"",created:new Date().toISOString(),...extra};}
  el("reader-save-note").addEventListener("click",()=>{if(busy||!pending||pending.doc!==docKey||pending.index!==index||renderedIndex!==index)return;const a=notes();if(a.length>=300){message("Limite de 300 annotations : exportez ou supprimez des notes.");return;}if(currentNotes().filter(n=>n.kind==="quote").map(n=>anchor(n,textHost().textContent)).filter(Boolean).some(n=>n.start<pending.end&&n.end>pending.start)){message("Ce passage chevauche une annotation existante.");return;}const n=entry("quote",{...pending,color:el("reader-color").value,note:el("reader-note").value.trim().slice(0,1500)});if(commitNotes([n,...a])){hideEditor();getSelection()?.removeAllRanges();paintHighlights();renderNotebook();message("Annotation enregistrée sur cet appareil.");}});
  el("reader-bookmark").addEventListener("click",()=>{if(busy||!docKey||renderedIndex!==index)return;const a=notes(),old=currentNotes().find(n=>n.kind==="bookmark");if(!old&&a.length>=300){message("Limite de 300 annotations atteinte.");return;}if(commitNotes(old?a.filter(n=>n.id!==old.id):[entry("bookmark",{}),...a])){renderNotebook();message(old?"Signet retiré.":"Signet enregistré.");}});
  el("reader-pdf-text-toggle").addEventListener("click",()=>{const panel=el("reader-pdf-text-panel");panel.hidden=!panel.hidden;el("reader-pdf-text-toggle").setAttribute("aria-expanded",String(!panel.hidden));if(!panel.hidden)panel.scrollIntoView({block:"nearest"});});
  function renderNotebook(){
    const all=notes(),filter=el("reader-notes-filter"),visible=filter.value==="current"?all.filter(n=>n.doc===docKey):all;
    const list=el("reader-notes-list");list.replaceChildren();const bookmark=currentNotes().some(n=>n.kind==="bookmark");el("reader-bookmark").setAttribute("aria-pressed",String(bookmark));el("reader-bookmark").textContent=bookmark?"✓ Signet":"＋ Signet";
    const heading=n=>n.title+" · "+(n.format==="PDF"?"Page ":"Chapitre ")+(n.index+1);
    for(const n of visible){const card=document.createElement("article");card.className="notebook-entry";const h=document.createElement("h3");h.textContent=heading(n);card.append(h);if(n.kind==="quote"){const q=document.createElement("blockquote");q.className=colors.includes(n.color)?"reader-highlight "+n.color:"";q.textContent=n.quote;card.append(q);}else{const p=document.createElement("p");p.textContent="Signet";card.append(p);}if(n.note){const p=document.createElement("p");p.textContent=n.note;card.append(p);}
      const actions=document.createElement("div");actions.className="actions";if(n.doc===docKey){const go=document.createElement("button");go.textContent="Ouvrir le passage";go.addEventListener("click",()=>{if(!busy&&book&&n.index<count){index=n.index;render();el("reader-panel").scrollIntoView({block:"start"});}});actions.append(go);}
      const remove=document.createElement("button");remove.textContent="Supprimer";remove.addEventListener("click",()=>{if(!confirm("Supprimer cette annotation ?"))return;if(commitNotes(notes().filter(x=>x.id!==n.id))){paintHighlights();renderNotebook();message("Annotation supprimée.");}});actions.append(remove);card.append(actions);list.append(card);}
    if(!visible.length){const p=document.createElement("p");p.className="micro";p.textContent="Aucune note ni signet.";list.append(p);}
    el("reader-notes-export").value=visible.map(n=>"## "+heading(n)+"\n"+(n.kind==="quote"?n.quote.split("\n").map(l=>"> "+l).join("\n"):"Signet")+(n.note?"\n\n"+n.note:"")).join("\n\n---\n\n");
  }
  el("reader-notes-filter").addEventListener("change",renderNotebook);renderNotebook();
  function update(){el("reader-annotate").disabled=busy||!docKey||renderedIndex!==index;el("reader-bookmark").disabled=busy||!docKey||renderedIndex!==index;theme.disabled=!!pdf;size.disabled=!!pdf;prev.disabled=busy||index<=0;next.disabled=busy||index>=count-1;el("reader-page").textContent=count?(index+1)+" / "+count:"";}
  async function render(){
    if(busy||!book)return;busy=true;renderedIndex=-1;hideEditor();getSelection()?.removeAllRanges();el("reader-pdf-text-panel").hidden=true;el("reader-pdf-text-toggle").hidden=true;el("reader-pdf-text-toggle").setAttribute("aria-expanded","false");message("");update();status.textContent="Loading…";
    try{
      if(pdf){
        const page=await pdf.getPage(index+1);
        const original=page.getViewport({scale:1});
        const scale=Math.min(2, Math.max(.1,(el("reader-panel").clientWidth-40)/original.width), Math.sqrt(12_000_000/(original.width*original.height)));
        const viewport=page.getViewport({scale});
        if(!Number.isFinite(viewport.width)||!Number.isFinite(viewport.height)||viewport.width*viewport.height>12_100_000)throw Error("Page dimensions exceed reader limit.");
        canvas.width=Math.ceil(viewport.width);canvas.height=Math.ceil(viewport.height);
        await page.render({canvas,canvasContext:canvas.getContext("2d"),viewport}).promise;
        canvas.hidden=false;el("reader-text").hidden=true;const extracted=await page.getTextContent();const text=extracted.items.filter(x=>typeof x.str==="string").map(x=>x.str+(x.hasEOL?"\n":" ")).join("").trim().slice(0,200000);el("reader-pdf-text").textContent=text;el("reader-pdf-text-toggle").hidden=false;if(!text){el("reader-pdf-text-toggle").disabled=true;message("Cette page ne contient pas de texte sélectionnable. OCR non disponible.");}else el("reader-pdf-text-toggle").disabled=false;
      }else{
        const chapter=epub?await epub.chapter(index):await invoke("epub_chapter",{id,index});
        el("chapter-title").textContent=chapter.title;el("chapter-text").textContent=chapter.text;if(!chapter.text.trim())message("Cette section ne contient pas de texte affichable. Elle peut être une couverture ou une illustration.");
        el("reader-text").hidden=false;canvas.hidden=true;
      }
      renderedIndex=index;paintHighlights();renderNotebook();status.textContent="Ready. "+(pdf?"PDF page":"EPUB chapter");if(docKey)try{localStorage.setItem("lisbook-position-"+docKey,String(index));}catch{}
      if(localdoc&&book.localdoc===localdoc)try{localStorage.setItem("lisbook-document-"+localdoc,String(index));}catch{}
    }catch(e){status.textContent="Unable to render: "+String(e);}
    finally{busy=false;update();}
  }
  async function move(delta){if(busy||index+delta<0||index+delta>=count)return;index+=delta;await render();el("reader-panel").scrollIntoView({block:"start",behavior:"instant"});}
  prev.addEventListener("click",()=>move(-1));
  next.addEventListener("click",()=>move(1));
  el("reader-default").addEventListener("click",()=>invoke("open_document",{id}).catch(e=>{status.textContent=String(e);}));
  function restorePosition(){try{index=Math.max(0,Math.min(count-1,Number(localStorage.getItem("lisbook-position-"+docKey))||0));}catch{index=0;}}
  async function loadPdf(bytes){const lib=await import("./vendor/pdf.mjs");lib.GlobalWorkerOptions.workerSrc=new URL("./vendor/pdf.worker.mjs",location.href).href;pdfTask=lib.getDocument({data:new Uint8Array(bytes),isEvalSupported:false,disableFontFace:true,useSystemFonts:true,enableXfa:false,useWasm:false,maxImageSize:16000000,canvasMaxAreaInBytes:64000000});pdf=await pdfTask.promise;count=pdf.numPages;}
  el("reader-file").addEventListener("change",async()=>{const file=el("reader-file").files[0];if(!file||busy)return;busy=true;el("reader-file").disabled=true;const video=el("reader-video");try{if(pdfTask){await pdfTask.destroy();pdfTask=null;pdf=null;}epub=null;book=null;docKey="";renderedIndex=-1;hideEditor();index=0;count=0;renderNotebook();canvas.hidden=true;el("reader-text").hidden=true;el("reader-panel").hidden=true;video.pause();video.removeAttribute("src");video.load();video.hidden=true;if(videoUrl)URL.revokeObjectURL(videoUrl);videoUrl=null;el("reader-title").textContent=file.name;status.textContent="Loading…";if(/\.pdf$/i.test(file.name)){if(file.size>32*1024*1024)throw Error("PDF exceeds 32 MiB.");const bytes=await file.arrayBuffer();docKey=await fingerprint(bytes);await loadPdf(bytes);}else if(/\.epub$/i.test(file.name)){if(file.size>64*1024*1024)throw Error("EPUB exceeds 64 MiB.");docKey=await fingerprint(await file.arrayBuffer());epub=await window.LisbookWebReader.openEpub(file);count=epub.count;}else if(file.type.startsWith("video/")||/\.(mp4|mkv|webm|m4v)$/i.test(file.name)){videoUrl=URL.createObjectURL(file);video.src=videoUrl;video.hidden=false;status.textContent="Press Play. Codec support depends on the device.";return;}else throw Error("Unsupported file type.");book={relative:file.name};restorePosition();el("reader-default").hidden=true;el("reader-panel").hidden=false;busy=false;await render();}catch(e){status.textContent="Unable to open: "+String(e);}finally{busy=false;el("reader-file").disabled=false;}});
  window.addEventListener("pagehide",()=>{if(pdfTask)pdfTask.destroy().catch(()=>{});if(videoUrl)URL.revokeObjectURL(videoUrl);});
  if(localdoc&&/^[a-f0-9]{32}$/.test(localdoc)){
    el("reader-local").hidden=true;el("reader-default").hidden=true;
    try{
      const base="/saved-ebook/"+localdoc;
      const m=await fetch(base+"/metadata");if(!m.ok)throw Error("Book not found.");const meta=await m.json();
      const r=await fetch(base+"/book");if(!r.ok)throw Error("Book unavailable.");
      const blob=await r.blob();if(blob.size>64*1024*1024)throw Error("Document exceeds limit.");docKey=await fingerprint(await blob.arrayBuffer());el("reader-title").textContent=meta.title;
      if(meta.kind==="pdf"){if(blob.size>32*1024*1024)throw Error("PDF exceeds limit.");await loadPdf(await blob.arrayBuffer());}
      else if(meta.kind==="epub"){epub=await window.LisbookWebReader.openEpub(blob);count=epub.count;}
      else throw Error("Unsupported format.");
      book={relative:meta.title,localdoc};restorePosition();try{if(localStorage.getItem("lisbook-position-"+docKey)===null)index=Math.max(0,Math.min(count-1,Number(localStorage.getItem("lisbook-document-"+localdoc))||0));}catch{}
      el("reader-panel").hidden=false;await render();
    }catch(e){status.textContent="Unable to open saved book: "+String(e);}
    return;
  }
  if(!core||!id)return;
  el("reader-local").hidden=true;
  try{
    book=(await invoke("library_items")).find(x=>x.id===id&&["pdf","epub"].includes(x.kind)&&x.available);
    if(!book)throw Error("Document not indexed or unavailable.");
    el("reader-title").textContent=book.relative;el("reader-panel").hidden=false;prev.disabled=next.disabled=true;
    if(book.kind==="pdf"){
      const bytes=new Uint8Array(await invoke("read_pdf",{id}));docKey=await fingerprint(bytes);await loadPdf(bytes);
    }else{count=await invoke("epub_count",{id});docKey="desktop-epub:"+id;}
    restorePosition();await render();
  }catch(e){status.textContent="Integrated reader unavailable: "+String(e)+". Use the default viewer if available.";}

});
