// Embedded only in the CI-only feature binary. No remote debugging port.
(()=>{
  if(window.top!==window||!["tauri:","http:","https:"].includes(location.protocol)||!["localhost","tauri.localhost"].includes(location.hostname))return;
  const wait=async(test,label,diagnostic=()=> "")=>{for(let i=0;i<300;i++){const v=test();if(v)return v;await new Promise(r=>setTimeout(r,150));}throw Error("Timeout: "+label+" "+diagnostic());};
  const localeKey="lisbook-smoke-locale";
  // Independent expected copy: do not derive the assertions from the catalogue
  // being tested. Each language runs the complete real playback/reader smoke.
  const expectations={
    fr:{theme:"dark",count:"4 fichiers · page 1 sur 1",pdf:"Page PDF prête",epub:"Livre prêt",home:"Accueil"},
    en:{theme:"light",count:"4 files · page 1 of 1",pdf:"PDF page ready",epub:"Book ready",home:"Home"}
  };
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
    const locale=sessionStorage.getItem(localeKey)||"fr";
    const expected=expectations[locale];
    require(expected,"Invalid smoke locale");
    const diag=()=>JSON.stringify({lang:document.documentElement.lang,theme:document.documentElement.dataset.appTheme,items:document.querySelectorAll(".workspace-item").length,count:el("workspace-count")?.textContent,status:el("workspace-status")?.textContent||status(),chapter:el("chapter-title")?.textContent,page:el("reader-page")?.textContent,text:el("chapter-text")?.textContent.slice(0,100)});
    if(location.pathname.endsWith("workspace.html")){
      const picker=await wait(()=>el("app-language"),"language picker");
      require(document.querySelectorAll("#app-language").length===1&&!picker.disabled,"Language picker unavailable or duplicated");
      if(picker.value!==locale){
        picker.value=locale;
        picker.dispatchEvent(new Event("change",{bubbles:true}));
        // The real settings handler persists the choice and reloads this page.
        await wait(()=>localStorage.getItem("lisbook-app-language")===locale,"language preference saved",diag);
        return;
      }
      require(document.documentElement.lang===locale,"Wrong workspace language: "+diag());
      require(localStorage.getItem("lisbook-app-language")===locale,"Language preference not persisted");
      const theme=await wait(()=>el("app-theme"),"theme picker");
      if(theme.value!==expected.theme){
        theme.value=expected.theme;
        theme.dispatchEvent(new Event("change",{bubbles:true}));
      }
      await wait(()=>document.documentElement.dataset.appTheme===expected.theme,"workspace appearance",diag);
      require(localStorage.getItem("lisbook-app-theme")===expected.theme,"Appearance preference not persisted");
      require(document.querySelector(".app-nav a")?.textContent.trim()===expected.home,"Wrong navigation language: "+diag());
      await wait(()=>document.querySelectorAll(".workspace-item").length===4&&el("workspace-count")?.textContent===expected.count,"workspace index "+locale,diag);
      // Preserve the original fixture identity while checking the compact display separately.
      const fixtureTitles={"audio.wav":"audio","video.webm":"video","sample.pdf":"sample","sample.epub":"sample"};
      const headings=[...document.querySelectorAll(".workspace-item h3")];
      require(items.every(item=>headings.some(h=>h.title===item.relative)),"Indexed fixture missing from workspace: "+diag());
      for(const item of items){
        const heading=headings.find(h=>h.title===item.relative);
        require(Object.hasOwn(fixtureTitles,item.relative)&&heading.textContent===fixtureTitles[item.relative],"Unexpected fixture display title: "+item.relative);
      }
      for(const [name,selector] of [["audio.wav","native-audio"],["video.webm","native-video"]]){
        const card=await wait(()=>[...document.querySelectorAll(".workspace-item")].find(x=>x.querySelector("h3")?.title===name),"card "+name);
        const button=[...card.querySelectorAll("button")].find(x=>x.dataset.action==="play");
        require(button&&!button.disabled,"Play action unavailable "+name);button.click();
        const media=el(selector);
        await wait(()=>media.readyState>=2&&Number.isFinite(media.duration),"decode "+name);
        await media.play();
        await wait(()=>media.currentTime>.2,"play "+name);
        if(selector==="native-video"){
          require(media.videoWidth===160&&media.videoHeight===120,"Decoded video dimensions");
          if(typeof media.getVideoPlaybackQuality==="function")await wait(()=>media.getVideoPlaybackQuality().totalVideoFrames>0,"decoded WebView2 frame");
          require(media.classList.contains("video-stage"),"Video uses shared design-system stage");
          const options=el("native-player").querySelector(".video-options");
          require(options&&!options.hidden,"Shared video options are visible");
          const rate=options.querySelector("select");rate.value="1.5";rate.dispatchEvent(new Event("change",{bubbles:true}));
          require(media.playbackRate===1.5,"WebView2 video speed applied");
          const transport=el("native-player").querySelector(".video-transport");
          require(transport&&!transport.hidden,"Shared video transport available");
          const mute=options.querySelector("[data-video-action=mute]");mute.click();require(media.muted,"Video mute");mute.click();require(!media.muted,"Video unmute");
        }
        media.pause();media.currentTime=1;
        await wait(()=>!media.seeking&&media.currentTime>=.9,"seek "+name);
        el("close-media").click();
        require(media.paused&&!media.hasAttribute("src")&&media.hidden,"Close releases active media");
        if(selector==="native-video"){
          require(media.playbackRate===1&&el("native-player").querySelector(".video-options").hidden,"Close resets video options");
          let saved=false;for(let n=0;n<40;n++){const indexed=(await invoke("library_items")).find(x=>x.id===id(name));if(indexed&&indexed.position>=.9&&indexed.position<1.2){saved=true;break;}await new Promise(r=>setTimeout(r,100));}
          require(saved,"Video position persisted to native library");
          const currentCard=await wait(()=>[...document.querySelectorAll(".workspace-item")].find(x=>x.querySelector("h3")?.title===name),"reopen video card");
          currentCard.querySelector("[data-action=play]").click();
          await wait(()=>media.readyState>=2&&!media.seeking&&media.paused&&media.currentTime>=.9&&media.currentTime<1.2,"restore native video position");
          el("close-media").click();
        }
      }
      sessionStorage.setItem("lisbook-smoke-phase","pdf");
      location.href="reader.html?id="+id("sample.pdf");
    }else if(location.pathname.endsWith("reader.html")){
      const phase=sessionStorage.getItem("lisbook-smoke-phase");
      require(document.documentElement.lang===locale,"Reader language not persisted: "+diag());
      require(document.documentElement.dataset.appTheme===expected.theme,"Reader appearance not persisted: "+diag());
      await wait(()=>status()===(phase==="pdf"?expected.pdf:expected.epub),"reader "+locale+" "+phase,diag);
      if(phase==="pdf"){
        const canvas=el("reader-canvas");
        require(canvas.width>0&&canvas.height>0&&canvas.getContext("2d").getImageData(0,0,canvas.width,canvas.height).data.some((v,i)=>i%4!==3&&v<100),"PDF canvas empty");
        sessionStorage.setItem("lisbook-smoke-phase","epub");
        location.href="reader.html?id="+id("sample.epub");
      }else if(phase==="epub"){
        const first=()=>el("chapter-title").textContent==="First chapter"&&el("chapter-text").textContent.includes("Local knowledge.");
        const second=()=>el("chapter-title").textContent==="Second chapter"&&el("chapter-text").textContent.includes("Read offline.");
        if(locale==="en"){
          // FR intentionally ended on chapter 2. Language/theme changes must
          // preserve its saved position, not reset the document to chapter 1.
          await wait(second,"EPUB resume after language change "+locale,diag);
          require(!el("chapter-text").textContent.includes("active content"),"EPUB active text leaked on resume");
          el("reader-prev").click();
          await wait(first,"EPUB previous chapter "+locale,diag);
        }else{
          await wait(first,"EPUB first chapter "+locale,diag);
        }
        require(!el("chapter-text").textContent.includes("active content"),"EPUB active text leaked");
        el("reader-next").click();
        await wait(()=>second()&&status()===expected.epub,"EPUB next chapter "+locale,diag);
        require(localStorage.getItem("lisbook-position-desktop-epub:"+id("sample.epub"))==="1","EPUB resume position not saved: "+diag());
        if(locale==="fr"){
          sessionStorage.setItem(localeKey,"en");
          sessionStorage.removeItem("lisbook-smoke-phase");
          location.href="workspace.html";
        }else{
          document.title="LISBOOK_SMOKE_PASS: FR/dark and EN/light; WAV, WebM, PDF canvas, EPUB chapters";
        }
      }else throw Error("Invalid reader phase");
    }else throw Error("Unexpected page");
  }
  function start(){setTimeout(()=>run().catch(e=>{document.title="LISBOOK_SMOKE_FAIL: "+String(e).slice(0,500);}),100);}
  if(document.readyState==="complete")start();else window.addEventListener("load",start,{once:true});
})();
