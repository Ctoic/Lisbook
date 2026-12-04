"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const el=id=>document.getElementById(id),results=el("online-results"),status=el("online-status"),audio=el("online-audio");
  if(window.__TAURI__?.core||navigator.userAgent.includes("LisbookAndroid/")){status.textContent="Use the native Discover screen on Android, or open Lisbook Web in your browser. The desktop catalogue is not connected yet.";el("online-go").disabled=true;return;}
  let books=[],offset=0,busy=false,field="title",q="",detail=false,last=0,chapterPage=0;
  const node=(tag,t,cls)=>{const n=document.createElement(tag);n.textContent=t;if(cls)n.className=cls;return n;};
  const btn=(t,f)=>{const n=node("button",t);n.addEventListener("click",f);return n;};
  function validated(raw){try{const u=new URL(raw);return u.protocol==="https:"&&!u.port&&!u.username&&!u.password&&!u.hash&&(u.hostname==="archive.org"||u.hostname.endsWith(".archive.org"))&&u.pathname.toLowerCase().endsWith(".mp3")?u.href:null;}catch{return null;}}
  function control(){el("online-search-panel").hidden=detail;el("online-pager").hidden=detail;el("online-go").disabled=busy;el("online-prev").disabled=busy||detail||offset===0;el("online-next").disabled=busy||detail||books.length!==20;}
  async function request(params){
    if(busy)return null;busy=true;control();status.textContent="Connecting to LibriVox…";
    try{const delay=Math.max(0,3500-(Date.now()-last));if(delay)await new Promise(r=>setTimeout(r,delay));last=Date.now();const res=await fetch("api/librivox?"+new URLSearchParams(params),{signal:AbortSignal.timeout(20000)});if(!res.ok)throw Error("Unavailable");const data=await res.json();if(!Array.isArray(data.books))throw Error("Invalid response");return data.books;}catch{status.textContent="Catalogue unavailable. Your local library still works offline.";return null;}finally{busy=false;control();}
  }
  function render(){
    detail=false;results.replaceChildren();const lang=el("online-language").value;
    const shown=books.filter(b=>!lang||b.language===lang);
    for(const b of shown){const card=node("article","","online-book");const cover=node("div",(b.title||"LB").slice(0,2).toUpperCase(),"online-cover");cover.setAttribute("aria-hidden","true");const info=node("div","","online-info");info.append(node("h2",b.title),node("p",b.author||"Unknown author","muted"),node("p",b.language+" · "+b.duration,"micro"),btn("View chapters",()=>open(b)));card.append(cover,info);results.append(card);}
    status.textContent=shown.length+" results on page "+(offset/20+1)+(shown.length?"":" · Try a different search or page.");control();
  }
  async function browse(){const list=await request({field,q,offset:String(offset)});if(list){books=list;render();}}
  async function open(book){
    const list=await request({id:book.id});if(!list)return;const full=list[0];if(!full){status.textContent="Book unavailable";return;}
    detail=true;chapterPage=0;showChapters(full);}
  function showChapters(full){
    results.replaceChildren(btn("Back to results",()=>{render();window.scrollTo(0,0);}),node("h2",full.title),node("p",full.author,"muted"));
    const sections=(Array.isArray(full.sections)?full.sections:[]).filter(c=>validated(c.url));let count=0;
    for(const c of sections.slice(chapterPage*12,(chapterPage+1)*12)){const url=validated(c.url);if(!url)continue;count++;const card=node("article","","online-chapter");card.append(node("h3",c.number+". "+c.title));const actions=node("div","","actions");actions.append(btn("Listen",()=>{el("online-player").hidden=false;el("online-track").textContent=full.title+" · "+c.title;audio.src=url;audio.play().catch(()=>{status.textContent="Press Play or use the MP3 source link.";});}));const link=node("a","Open MP3 source","action secondary");link.href=url;link.target="_blank";link.rel="noopener noreferrer";actions.append(link);card.append(actions);results.append(card);}
    if(sections.length>12){const pager=node("div","","actions");const prev=btn("Previous chapters",()=>{chapterPage--;showChapters(full);window.scrollTo(0,0);});prev.disabled=chapterPage===0;const next=btn("More chapters",()=>{chapterPage++;showChapters(full);window.scrollTo(0,0);});next.disabled=(chapterPage+1)*12>=sections.length;pager.append(prev,next);results.append(pager);}status.textContent=sections.length+" MP3 chapters";control();window.scrollTo(0,0);
  }
  el("online-go").addEventListener("click",()=>{offset=0;q=el("online-query").value.trim();field=el("online-field").value;browse();});
  el("online-query").addEventListener("keydown",e=>{if(e.key==="Enter")el("online-go").click();});
  el("online-language").addEventListener("change",()=>{if(!busy&&!detail&&books.length)render();});
  el("online-prev").addEventListener("click",()=>{offset=Math.max(0,offset-20);browse();});
  el("online-next").addEventListener("click",()=>{offset+=20;browse();});
  if(navigator.onLine)browse();else status.textContent="You are offline. Connect to browse free audiobooks, or open My library.";
  el("online-close").addEventListener("click",()=>{audio.pause();audio.removeAttribute("src");audio.load();el("online-player").hidden=true;});
});
