"use strict";
document.addEventListener("DOMContentLoaded",()=>{
  const el=id=>document.getElementById(id), store=window.LisbookLibrary;
  const title=el("book-title"),author=el("book-author"),collection=el("book-collection"),files=el("book-files"),add=el("add-book"),message=el("library-message"),search=el("library-search"),filter=el("library-filter"),grid=el("library-books"),empty=el("library-empty"),count=el("library-count"),usage=el("library-storage");
  let books=[],documents=[],busy=false,available=true,refreshGeneration=0;
  const initialFilter=new URLSearchParams(location.search).get("filter");if([...filter.options].some(o=>o.value===initialFilter))filter.value=initialFilter;const collectionFilter=el("library-collection"),sort=el("library-sort"),format=el("library-format");
  const mode=(list)=>{grid.classList.toggle("list-view",list);el("library-grid").setAttribute("aria-pressed",String(!list));el("library-list").setAttribute("aria-pressed",String(list));try{localStorage.setItem("lisbook-library-view",list?"list":"grid");}catch{}};let list=false;try{list=localStorage.getItem("lisbook-library-view")==="list";}catch{}mode(list);el("library-grid").addEventListener("click",()=>mode(false));el("library-list").addEventListener("click",()=>mode(true));
  const toggle=el("toggle-import"),panel=el("import-panel");
  function setImportOpen(open){
    panel.hidden=!open;
    toggle.setAttribute("aria-expanded",String(open));
    toggle.querySelector(".ui-label").textContent=open?"Fermer":"Importer un audio";
    window.LisbookIcons.set(toggle.querySelector("[data-lucide]"),open?"x":"headphones");
    (open?title:toggle).focus();
  }
  toggle.addEventListener("click",()=>setImportOpen(panel.hidden));
  panel.addEventListener("keydown",event=>{
    if(event.key==="Escape"){event.preventDefault();setImportOpen(false);}
  });
  function sync(){add.disabled=busy||!available||!title.value.trim()||!files.files.length;}
  function say(text){message.textContent=text;}
  function closeMenus(except=null,restoreFocus=false){
    for(const menu of grid.querySelectorAll(".library-card-menu[open]")){
      if(menu===except)continue;
      menu.open=false;
      if(restoreFocus)menu.querySelector("summary")?.focus({preventScroll:true});
    }
  }
  grid.addEventListener("click",event=>{
    const menu=event.target.closest(".library-card-menu");
    if(!menu)return;
    if(event.target.closest("summary"))closeMenus(menu);
    if(event.target.closest(".library-menu-items button")){
      menu.open=false;
      menu.querySelector("summary")?.focus({preventScroll:true});
    }
  },true);
  document.addEventListener("click",event=>{
    if(!event.target.closest(".library-card-menu"))closeMenus();
  });
  grid.addEventListener("keydown",event=>{
    if(event.key==="Escape"&&event.target.closest(".library-card-menu[open]")){
      event.preventDefault();event.stopPropagation();closeMenus(null,true);
    }
  });
  let activeDialog=null;
  function libraryDialog(title,{value=null,confirmLabel="Enregistrer"}={}){
    if(activeDialog)return Promise.resolve(null);
    return new Promise(resolve=>{
      const dialog=document.createElement("dialog");activeDialog=dialog;dialog.className="lisbook-reader-dialog";dialog.setAttribute("aria-label",title);
      const heading=node("h2",title);dialog.append(heading);
      let input=null,result=null;if(value!==null){input=document.createElement("input");input.type="text";input.className="ui-field";input.value=String(value);input.maxLength=80;input.setAttribute("aria-label","Collection");dialog.append(input);}
      const actions=node("div","","actions ui-actions"),cancel=node("button","Annuler","ui-button"),ok=node("button",confirmLabel,"action ui-button ui-button--primary");cancel.type=ok.type="button";if(confirmLabel==="Supprimer")ok.classList.add("ui-button--danger");
      cancel.addEventListener("click",()=>dialog.close());ok.addEventListener("click",()=>{result=input?input.value:true;dialog.close();});
      actions.append(cancel,ok);dialog.append(actions);const trigger=document.activeElement;document.body.append(dialog);
      dialog.addEventListener("close",()=>{dialog.remove();activeDialog=null;if(trigger?.isConnected)trigger.focus();resolve(result);},{once:true});
      dialog.showModal();(input||cancel).focus();
    });
  }
  function node(tag,text,cls){const n=document.createElement(tag);n.textContent=text;if(cls)n.className=cls;return n;}
  function button(text,handler){const b=node("button",text,"ui-button");b.type="button";b.disabled=busy;b.addEventListener("click",handler);return b;}
  const thumbs=new Map();let thumbnailWork=Promise.resolve();function documentArt(mark,d){if(d.coverBlob){store.localCover(mark,d);return;}if(!/\.epub$/i.test(d.name)||!d.file)return;if(!thumbs.has(d.key)){const job=thumbnailWork.then(async()=>{try{const book=await window.LisbookWebReader.openEpub(d.file);const coverBlob=await book.cover();if(coverBlob)await store.documents.change(d.key,{coverBlob});return coverBlob;}catch{return null;}});thumbs.set(d.key,job);thumbnailWork=job.catch(()=>{});}thumbs.get(d.key).then(coverBlob=>{if(coverBlob&&mark.isConnected)store.localCover(mark,{coverBlob});});}
  function displayTitle(name){return name.replace(/\.(epub|pdf)$/i,"").replace(/\s*\([^)]*(?:z-library|z-lib|1lib)[^)]*\)/gi,"").replace(/_/g," ").trim()||name;}
  function render(){
    const q=search.value.trim().toLowerCase();
    const activity=store.activity(books);const active=collectionFilter.value;collectionFilter.replaceChildren(new Option("Toutes",""));for(const value of [...new Set([...books,...documents].map(b=>b.collection).filter(Boolean))].sort((a,b)=>a.localeCompare(b)))collectionFilter.add(new Option(value,value));collectionFilter.value=[...collectionFilter.options].some(o=>o.value===active)?active:"";const shown=books.filter(b=>(format.value==="all"||format.value==="audio")&&(filter.value!=="favorites"||b.favorite)&&(filter.value!=="downloaded"||b.source)&&(filter.value!=="imported"||!b.source)&&(filter.value!=="recent"||activity.get(b.id)?.position>0)&&(!collectionFilter.value||b.collection===collectionFilter.value)&&[b.title,b.author,b.collection].join(" ").toLowerCase().includes(q)).sort((a,b)=>sort.value==="title"?a.title.localeCompare(b.title):sort.value==="author"?String(a.author||"").localeCompare(String(b.author||"")):sort.value==="added"?b.created-a.created:(activity.get(b.id)?.updated||b.created)-(activity.get(a.id)?.updated||a.created));
    const docs=documents.filter(d=>{const kind=/\.pdf$/i.test(d.name)?"pdf":"epub";return (format.value==="all"||format.value===kind)&&(!collectionFilter.value||d.collection===collectionFilter.value)&&(filter.value!=="favorites"||d.favorite)&&filter.value!=="downloaded"&&(filter.value!=="recent"||d.lastRead)&&[d.name,d.collection].join(" ").toLowerCase().includes(q);}).sort((a,b)=>sort.value==="title"||sort.value==="author"?a.name.localeCompare(b.name):sort.value==="added"?b.updated-a.updated:(b.lastRead||b.updated)-(a.lastRead||a.updated));grid.replaceChildren();empty.hidden=shown.length+docs.length>0;count.textContent=(shown.length+docs.length)+" / "+(books.length+documents.length)+" éléments";
    const total=books.reduce((s,b)=>s+b.bytes,0)+documents.reduce((s,d)=>s+(d.file?.size||0),0);usage.textContent=(total/1000000).toFixed(2)+" Mo sur cet appareil.";
    for(const book of shown){
      const card=node("article","","library-card");
      const mark=node("div",book.title,"book-motif");mark.setAttribute("aria-hidden","true");store.localCover(mark,book);card.append(mark);
      card.append(node("h3",book.title),node("p",book.author||"Auteur inconnu","muted"),node("p",(book.collection||"Sans collection")+" · "+book.files.length+" chapitre(s)"+(book.source?" · Hors ligne":""),"micro"));
      const progress=activity.get(book.id);card.append(node("p",progress?.position>0?"Reprendre à "+store.clock(progress.position):"","resume-label"));const actions=node("div","","library-card-actions ui-actions"),link=node("a",progress?.position>0?"Reprendre":"Écouter","action ui-button");
      link.href="player.html?book="+encodeURIComponent(book.id);actions.append(link);
      const fav=button(book.favorite?"♥":"♡",()=>mutate(()=>store.favorite(book.id),"Favori mis à jour."));fav.className="ui-icon-button";fav.setAttribute("aria-label",book.favorite?"Retirer des favoris":"Ajouter aux favoris");fav.title=fav.getAttribute("aria-label");window.LisbookIcons.set(fav,"heart",fav.title);
      fav.setAttribute("aria-pressed",String(book.favorite));
      const more=document.createElement("details");more.className="library-card-menu";const menu=node("summary","⋯","ui-icon-button");window.LisbookIcons.set(menu,"ellipsis-vertical","Options : "+book.title);const menuItems=node("div","","library-menu-items");more.append(menu,menuItems);menuItems.append(button("Modifier la collection",async()=>{const value=await libraryDialog("Collection (vide pour retirer)",{value:book.collection||""});if(value!==null)mutate(()=>store.setCollection(book.id,value),"Collection mise à jour.");}),button("Supprimer la copie",async()=>{if(await libraryDialog("Supprimer la copie locale de "+book.title+" ? Les fichiers originaux ne seront pas modifiés.",{confirmLabel:"Supprimer"}))mutate(()=>store.remove(book.id),"Livre retiré.");}));actions.append(fav,more);
      card.append(actions);grid.append(card);
    }
    for(const d of docs){const card=node("article","","library-card document-card"),kind=/\.pdf$/i.test(d.name)?"PDF":"EPUB",mark=node("div",kind,"book-motif");mark.setAttribute("aria-hidden","true");documentArt(mark,d);card.append(mark,node("h3",displayTitle(d.name)),node("p",kind+" · "+(d.collection||"Sans collection"),"micro"));card.querySelector("h3").title=d.name;card.setAttribute("aria-label",d.name);card.append(node("p",d.lastRead?"Reprendre · "+(kind==="PDF"?"Page ":"Section ")+(store.documents.position(d.key)+1):"","resume-label"));const actions=node("div","","library-card-actions ui-actions"),link=node("a",d.lastRead?"Reprendre":"Lire","action ui-button");link.href="reader.html?saved="+encodeURIComponent(d.key);const fav=button(d.favorite?"♥":"♡",()=>mutate(()=>store.documents.change(d.key,{favorite:!d.favorite}),"Favori mis à jour."));fav.className="ui-icon-button";fav.setAttribute("aria-label",d.favorite?"Retirer des favoris":"Ajouter aux favoris");fav.setAttribute("aria-pressed",String(!!d.favorite));window.LisbookIcons.set(fav,"heart",fav.getAttribute("aria-label"));const more=document.createElement("details");more.className="library-card-menu";const menu=node("summary","⋯","ui-icon-button");window.LisbookIcons.set(menu,"ellipsis-vertical","Options : "+d.name);const menuItems=node("div","","library-menu-items");more.append(menu,menuItems);menuItems.append(button("Modifier la collection",async()=>{const value=await libraryDialog("Collection (vide pour retirer)",{value:d.collection||""});if(value!==null)mutate(()=>store.documents.change(d.key,{collection:value}),"Collection mise à jour.");}));actions.append(link,fav,more);card.append(actions);grid.append(card);}
  }
  async function refresh(){
    const current=++refreshGeneration;
    try{const data=await Promise.allSettled([store.list(),store.documents.list()]);if(current!==refreshGeneration)return;if(data.every(x=>x.status==="rejected"))throw Error("Stockage indisponible");books=data[0].status==="fulfilled"?data[0].value:[];documents=data[1].status==="fulfilled"?data[1].value:[];if(data.some(x=>x.status==="rejected"))say("Une partie de la bibliothèque est indisponible.");available=true;render();}
    catch{if(current!==refreshGeneration)return;available=false;say("La bibliothèque locale est indisponible. La lecture temporaire reste disponible.");count.textContent="Bibliothèque indisponible";}
    sync();
  }
  async function mutate(op,success){
    if(busy)return;
    busy=true;sync();render();
    try{await op();say(success);}catch(error){say(error && error.name==="QuotaExceededError"?"Espace de stockage insuffisant. Libérez de l’espace ou utilisez le lecteur temporaire.":"Impossible d’enregistrer la modification.");}
    finally{busy=false;await refresh();}
  }
  title.addEventListener("input",sync);files.addEventListener("change",sync);search.addEventListener("input",render);filter.addEventListener("change",render);collectionFilter.addEventListener("change",render);sort.addEventListener("change",render);format.addEventListener("change",render);
  add.addEventListener("click",async()=>{
    const chosen=[...files.files],name=title.value.trim();
    if(!name||!chosen.length||busy)return;
    if(chosen.some(file=>!store.validAudio(file)||file.size===0)){say("Sélectionnez uniquement des fichiers audio compatibles et non vides.");return;}
    const bytes=chosen.reduce((s,file)=>s+file.size,0);
    if(bytes>500000000){say("Ce livre dépasse la limite de 500 Mo. Utilisez le lecteur temporaire.");return;}
    const book={id:crypto.randomUUID?crypto.randomUUID():Date.now().toString(36)+"-"+Math.random().toString(36).slice(2),title:name,author:author.value.trim(),collection:collection.value.trim(),files:chosen,bytes,favorite:false,created:Date.now()};
    await mutate(async()=>{await store.add(book);title.value=author.value=collection.value=files.value="";},"Livre enregistré sur cet appareil.");
  });
  refresh();
});
