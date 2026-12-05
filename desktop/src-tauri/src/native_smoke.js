// Embedded only in the CI-only feature binary. No remote debugging port.
(()=>{
  if(window.top!==window||!["tauri:","http:","https:"].includes(location.protocol)||!["localhost","tauri.localhost"].includes(location.hostname))return;
  const wait=async(test,label)=>{for(let i=0;i<300;i++){const v=test();if(v)return v;await new Promise(r=>setTimeout(r,150));}throw Error("Timeout: "+label);};
  const require=(ok,label)=>{if(!ok)throw Error(label);};
  const el=id=>document.getElementById(id);
  const status=()=>el("reader-status")?.textContent||"";
  async function run(){
    await wait(()=>window.__TAURI__?.core,"Tauri IPC");
    const invoke=window.__TAURI__.core.invoke;
    let rejected=false;try{await invoke("online_catalogue",{field:"url",q:"",offset:0,id:null});}catch{rejected=true;}require(rejected,"Invalid catalogue command accepted");
    rejected=false;try{await invoke("online_chapter",{id:"../secret",number:1});}catch{rejected=true;}require(rejected,"Invalid chapter command accepted");
    const items=await invoke("library_items");
    require(items.length===4,"Expected four indexed fixtures");
    const id=name=>items.find(x=>x.relative===name)?.id;
    if(location.pathname.endsWith("workspace.html")){
      await wait(()=>document.querySelectorAll(".workspace-item").length===4&&el("workspace-count")?.textContent.includes("4 fichiers"),"workspace index");
      for(const [name,selector] of [["audio.wav","native-audio"],["video.webm","native-video"]]){
        const card=await wait(()=>[...document.querySelectorAll(".workspace-item")].find(x=>x.textContent.includes(name)),"card "+name);
        const button=[...card.querySelectorAll("button")].find(x=>x.dataset.action==="play");
        require(button&&!button.disabled,"Play action unavailable "+name);button.click();
        const media=el(selector);
        await wait(()=>media.readyState>=2&&Number.isFinite(media.duration),"decode "+name);
        await media.play();
        await wait(()=>media.currentTime>.2,"play "+name);
        media.pause();media.currentTime=1;
        await wait(()=>!media.seeking&&media.currentTime>=.9,"seek "+name);
        el("close-media").click();
      }
      sessionStorage.setItem("lisbook-smoke-phase","pdf");
      location.href="reader.html?id="+id("sample.pdf");
    }else if(location.pathname.endsWith("reader.html")){
      const phase=sessionStorage.getItem("lisbook-smoke-phase");
      await wait(()=>status()===(phase==="pdf"?"Page PDF prête":"Livre prêt"),"reader "+phase);
      if(phase==="pdf"){
        const canvas=el("reader-canvas");
        require(canvas.width>0&&canvas.height>0&&canvas.getContext("2d").getImageData(0,0,canvas.width,canvas.height).data.some((v,i)=>i%4!==3&&v<100),"PDF canvas empty");
        sessionStorage.setItem("lisbook-smoke-phase","epub");
        location.href="reader.html?id="+id("sample.epub");
      }else if(phase==="epub"){
        require(el("chapter-text").textContent.includes("Local knowledge."),"EPUB text missing");
        require(!el("chapter-text").textContent.includes("active content"),"EPUB active text leaked");
        el("reader-next").click();await wait(()=>el("chapter-title").textContent==="Second chapter","EPUB next chapter");
        document.title="LISBOOK_SMOKE_PASS: WAV, WebM, PDF canvas, EPUB chapters";
      }else throw Error("Invalid reader phase");
    }else throw Error("Unexpected page");
  }
  function start(){setTimeout(()=>run().catch(e=>{document.title="LISBOOK_SMOKE_FAIL: "+String(e).slice(0,500);}),100);}
  if(document.readyState==="complete")start();else window.addEventListener("load",start,{once:true});
})();
