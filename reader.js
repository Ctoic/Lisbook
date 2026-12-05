"use strict";
document.addEventListener("DOMContentLoaded",async()=>{
  if(navigator.userAgent.includes("LisbookAndroid/"))document.documentElement.classList.add("android-shell");
  const core=window.__TAURI__?.core;
  const el=id=>document.getElementById(id),status=el("reader-status"),canvas=el("reader-canvas");
  const raw=new URLSearchParams(location.search).get("id");
  const localdoc=navigator.userAgent.includes("LisbookAndroid/")?new URLSearchParams(location.search).get("localdoc"):null;
  const id=raw&&/^[1-9]\d{0,14}$/.test(raw)?Number(raw):null,invoke=(name,args={})=>core.invoke(name,args);
  let count=0,index=0,pdf=null,pdfTask=null,epub=null,book=null,busy=false,videoUrl=null;
  const prev=el("reader-prev"),next=el("reader-next");
  const theme=el("reader-theme"),size=el("reader-size");function preferences(){el("reader-text").dataset.theme=theme.value;el("reader-text").dataset.size=size.value;try{localStorage.setItem("lisbook-reader-theme",theme.value);localStorage.setItem("lisbook-reader-size",size.value);}catch{}}try{const t=localStorage.getItem("lisbook-reader-theme"),s=localStorage.getItem("lisbook-reader-size");if(["dark","paper","light"].includes(t))theme.value=t;if(["small","normal","large"].includes(s))size.value=s;}catch{}theme.addEventListener("change",preferences);size.addEventListener("change",preferences);preferences();
  function update(){theme.disabled=!!pdf;size.disabled=!!pdf;prev.disabled=busy||index<=0;next.disabled=busy||index>=count-1;el("reader-page").textContent=count?(index+1)+" / "+count:"";}
  async function render(){
    if(busy||!book)return;busy=true;update();status.textContent="Loading…";
    try{
      if(pdf){
        const page=await pdf.getPage(index+1);
        const original=page.getViewport({scale:1});
        const scale=Math.min(2, Math.max(.1,(el("reader-panel").clientWidth-40)/original.width), Math.sqrt(12_000_000/(original.width*original.height)));
        const viewport=page.getViewport({scale});
        if(!Number.isFinite(viewport.width)||!Number.isFinite(viewport.height)||viewport.width*viewport.height>12_100_000)throw Error("Page dimensions exceed reader limit.");
        canvas.width=Math.ceil(viewport.width);canvas.height=Math.ceil(viewport.height);
        await page.render({canvas,canvasContext:canvas.getContext("2d"),viewport}).promise;
        canvas.hidden=false;
      }else{
        const chapter=epub?await epub.chapter(index):await invoke("epub_chapter",{id,index});
        el("chapter-title").textContent=chapter.title;el("chapter-text").textContent=chapter.text;
        el("reader-text").hidden=false;
      }
      status.textContent="Ready. "+(pdf?"PDF page":"EPUB chapter");
      if(localdoc&&book.localdoc===localdoc)try{localStorage.setItem("lisbook-document-"+localdoc,String(index));}catch{}
    }catch(e){status.textContent="Unable to render: "+String(e);}
    finally{busy=false;update();}
  }
  prev.addEventListener("click",()=>{if(!busy&&index>0){index--;render();}});
  next.addEventListener("click",()=>{if(!busy&&index+1<count){index++;render();}});
  el("reader-default").addEventListener("click",()=>invoke("open_document",{id}).catch(e=>{status.textContent=String(e);}));
  async function loadPdf(bytes){const lib=await import("./vendor/pdf.mjs");lib.GlobalWorkerOptions.workerSrc=new URL("./vendor/pdf.worker.mjs",location.href).href;pdfTask=lib.getDocument({data:new Uint8Array(bytes),isEvalSupported:false,disableFontFace:true,useSystemFonts:true,enableXfa:false,useWasm:false,maxImageSize:16000000,canvasMaxAreaInBytes:64000000});pdf=await pdfTask.promise;count=pdf.numPages;}
  el("reader-file").addEventListener("change",async()=>{const file=el("reader-file").files[0];if(!file||busy)return;busy=true;el("reader-file").disabled=true;const video=el("reader-video");try{if(pdfTask){await pdfTask.destroy();pdfTask=null;pdf=null;}epub=null;book=null;index=0;count=0;canvas.hidden=true;el("reader-text").hidden=true;el("reader-panel").hidden=true;video.pause();video.removeAttribute("src");video.load();video.hidden=true;if(videoUrl)URL.revokeObjectURL(videoUrl);videoUrl=null;el("reader-title").textContent=file.name;status.textContent="Loading…";if(/\.pdf$/i.test(file.name)){if(file.size>32*1024*1024)throw Error("PDF exceeds 32 MiB.");await loadPdf(await file.arrayBuffer());}else if(/\.epub$/i.test(file.name)){epub=await window.LisbookWebReader.openEpub(file);count=epub.count;}else if(file.type.startsWith("video/")||/\.(mp4|mkv|webm|m4v)$/i.test(file.name)){videoUrl=URL.createObjectURL(file);video.src=videoUrl;video.hidden=false;status.textContent="Press Play. Codec support depends on the device.";return;}else throw Error("Unsupported file type.");book={relative:file.name};el("reader-default").hidden=true;el("reader-panel").hidden=false;busy=false;await render();}catch(e){status.textContent="Unable to open: "+String(e);}finally{busy=false;el("reader-file").disabled=false;}});
  window.addEventListener("pagehide",()=>{if(pdfTask)pdfTask.destroy().catch(()=>{});if(videoUrl)URL.revokeObjectURL(videoUrl);});
  if(localdoc&&/^[a-f0-9]{32}$/.test(localdoc)){
    el("reader-local").hidden=true;el("reader-default").hidden=true;
    try{
      const base="/saved-ebook/"+localdoc;
      const m=await fetch(base+"/metadata");if(!m.ok)throw Error("Book not found.");const meta=await m.json();
      const r=await fetch(base+"/book");if(!r.ok)throw Error("Book unavailable.");
      const blob=await r.blob();el("reader-title").textContent=meta.title;
      if(meta.kind==="pdf"){if(blob.size>32*1024*1024)throw Error("PDF exceeds limit.");await loadPdf(await blob.arrayBuffer());}
      else if(meta.kind==="epub"){epub=await window.LisbookWebReader.openEpub(blob);count=epub.count;}
      else throw Error("Unsupported format.");
      book={relative:meta.title,localdoc};try{index=Math.max(0,Math.min(count-1,Number(localStorage.getItem("lisbook-document-"+localdoc))||0));}catch{}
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
      await loadPdf(await invoke("read_pdf",{id}));
    }else count=await invoke("epub_count",{id});
    await render();
  }catch(e){status.textContent="Integrated reader unavailable: "+String(e)+". Use the default viewer if available.";}

});
