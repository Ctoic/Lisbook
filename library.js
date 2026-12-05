"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const el=id=>document.getElementById(id), store=window.LisbookLibrary;
  const title=el("book-title"),author=el("book-author"),collection=el("book-collection"),files=el("book-files"),add=el("add-book"),message=el("library-message"),search=el("library-search"),filter=el("library-filter"),grid=el("library-books"),empty=el("library-empty"),count=el("library-count"),usage=el("library-storage");
  let books=[],busy=false,available=true,refreshGeneration=0;
  if(new URLSearchParams(location.search).get("filter")==="favorites")filter.value="favorites";
  const mode=(list)=>{grid.classList.toggle("list-view",list);el("library-grid").setAttribute("aria-pressed",String(!list));el("library-list").setAttribute("aria-pressed",String(list));try{localStorage.setItem("lisbook-library-view",list?"list":"grid");}catch{}};let list=false;try{list=localStorage.getItem("lisbook-library-view")==="list";}catch{}mode(list);el("library-grid").addEventListener("click",()=>mode(false));el("library-list").addEventListener("click",()=>mode(true));
  const toggle=el("toggle-import"),panel=el("import-panel");
  toggle.addEventListener("click",()=>{panel.hidden=!panel.hidden;toggle.setAttribute("aria-expanded",String(!panel.hidden));toggle.textContent=panel.hidden?"+ Add audiobook":"Close import";if(!panel.hidden)title.focus();});
  function sync(){add.disabled=busy||!available||!title.value.trim()||!files.files.length;}
  function say(text){message.textContent=text;}
  function node(tag,text,cls){const n=document.createElement(tag);n.textContent=text;if(cls)n.className=cls;return n;}
  function button(text,handler){const b=node("button",text);b.type="button";b.disabled=busy;b.addEventListener("click",handler);return b;}
  function render(){
    const q=search.value.trim().toLowerCase();
    const shown=books.filter(b=>(filter.value!=="favorites"||b.favorite)&&[b.title,b.author,b.collection].join(" ").toLowerCase().includes(q)).sort((a,b)=>b.created-a.created);
    grid.replaceChildren();empty.hidden=shown.length>0;count.textContent=shown.length+" of "+books.length+" books";
    const total=books.reduce((s,b)=>s+b.bytes,0);usage.textContent=(total/1000000).toFixed(2)+" MB stored in this library.";
    for(const book of shown){
      const card=node("article","","library-card");
      const mark=node("div",book.title,"book-motif");mark.setAttribute("aria-hidden","true");store.localCover(mark,book);card.append(mark);
      card.append(node("h3",book.title),node("p",book.author||"Unknown author","muted"),node("p",(book.collection||"Uncategorized")+" · "+book.files.length+" track(s)"+(book.source?" · Downloaded":""),"micro"));
      const actions=node("div","","library-card-actions"),link=node("a","Open player ↗","action");
      link.href="player.html?book="+encodeURIComponent(book.id);actions.append(link);
      const fav=button(book.favorite?"★ Favorite":"☆ Favorite",()=>mutate(()=>store.favorite(book.id),"Favorite updated."));
      fav.setAttribute("aria-pressed",String(book.favorite));
      actions.append(fav,button("Delete",()=>{if(confirm("Delete the local copy of "+book.title+"? Your original files are not affected."))mutate(()=>store.remove(book.id),"Book removed from library.");}));
      card.append(actions);grid.append(card);
    }
  }
  async function refresh(){
    const current=++refreshGeneration;
    try{const data=await store.list();if(current!==refreshGeneration)return;books=data;available=true;render();}
    catch{if(current!==refreshGeneration)return;available=false;say("Local library storage is unavailable. Temporary playback remains available.");count.textContent="Library unavailable";}
    sync();
  }
  async function mutate(op,success){
    if(busy)return;
    busy=true;sync();render();
    try{await op();say(success);}catch(error){say(error && error.name==="QuotaExceededError"?"Not enough browser storage. Free space or use temporary playback.":"Unable to save the change. No successful change was confirmed.");}
    finally{busy=false;await refresh();}
  }
  title.addEventListener("input",sync);files.addEventListener("change",sync);search.addEventListener("input",render);filter.addEventListener("change",render);
  add.addEventListener("click",async()=>{
    const chosen=[...files.files],name=title.value.trim();
    if(!name||!chosen.length||busy)return;
    if(chosen.some(file=>!store.validAudio(file)||file.size===0)){say("Choose non-empty supported audio files only.");return;}
    const bytes=chosen.reduce((s,file)=>s+file.size,0);
    if(bytes>500000000){say("This book exceeds the 500 MB local import limit. Use temporary playback.");return;}
    const book={id:crypto.randomUUID?crypto.randomUUID():Date.now().toString(36)+"-"+Math.random().toString(36).slice(2),title:name,author:author.value.trim(),collection:collection.value.trim(),files:chosen,bytes,favorite:false,created:Date.now()};
    await mutate(async()=>{await store.add(book);title.value=author.value=collection.value=files.value="";},"Book saved on this device.");
  });
  refresh();
});
