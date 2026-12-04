"use strict";
document.addEventListener("DOMContentLoaded",async()=>{
  const core=window.__TAURI__?.core;
  if(!core)return;
  const el=id=>document.getElementById(id),status=el("reader-status"),canvas=el("reader-canvas");
  const raw=new URLSearchParams(location.search).get("id");
  if(!raw||!/^[1-9]\d{0,14}$/.test(raw))return;
  const id=Number(raw),invoke=(name,args={})=>core.invoke(name,args);
  let count=0,index=0,pdf=null,book=null,busy=false;
  const prev=el("reader-prev"),next=el("reader-next");
  function update(){prev.disabled=busy||index<=0;next.disabled=busy||index>=count-1;el("reader-page").textContent=count?(index+1)+" / "+count:"";}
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
        const chapter=await invoke("epub_chapter",{id,index});
        el("chapter-title").textContent=chapter.title;el("chapter-text").textContent=chapter.text;
        el("reader-text").hidden=false;
      }
      status.textContent="Ready. "+(pdf?"PDF page":"EPUB chapter");
    }catch(e){status.textContent="Unable to render: "+String(e);}
    finally{busy=false;update();}
  }
  prev.addEventListener("click",()=>{if(!busy&&index>0){index--;render();}});
  next.addEventListener("click",()=>{if(!busy&&index+1<count){index++;render();}});
  el("reader-default").addEventListener("click",()=>invoke("open_document",{id}).catch(e=>{status.textContent=String(e);}));
  try{
    book=(await invoke("library_items")).find(x=>x.id===id&&["pdf","epub"].includes(x.kind)&&x.available);
    if(!book)throw Error("Document not indexed or unavailable.");
    el("reader-title").textContent=book.relative;el("reader-panel").hidden=false;prev.disabled=next.disabled=true;
    if(book.kind==="pdf"){
      const lib=await import("./vendor/pdf.mjs");
      lib.GlobalWorkerOptions.workerSrc=new URL("./vendor/pdf.worker.mjs",location.href).href;
      const bytes=await invoke("read_pdf",{id});
      const task=lib.getDocument({data:new Uint8Array(bytes),isEvalSupported:false,disableFontFace:true,useSystemFonts:true,enableXfa:false,useWasm:false,maxImageSize:16000000,canvasMaxAreaInBytes:64000000});
      pdf=await task.promise;count=pdf.numPages;
    }else count=await invoke("epub_count",{id});
    await render();
  }catch(e){status.textContent="Integrated reader unavailable: "+String(e)+". Use the default viewer if available.";}
  window.addEventListener("pagehide",()=>{if(pdf)pdf.destroy().catch(()=>{});});
});
