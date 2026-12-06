"use strict";
document.addEventListener("DOMContentLoaded",async()=>{
  const t=window.LisbookI18n.t;
  const shelf=document.getElementById("home-shelf"),recent=document.getElementById("home-recent"),empty=document.getElementById("home-empty");
  try{const books=(await window.LisbookLibrary.list()).sort((a,b)=>b.created-a.created);empty.hidden=books.length>0;
    const link=b=>{const a=document.createElement("a");a.href="player.html?book="+encodeURIComponent(b.id);return a;};
    for(const book of books.slice(0,12)){const article=document.createElement("article"),a=link(book),cover=document.createElement("div"),title=document.createElement("h3");cover.className="editorial-cover";cover.textContent=book.title;window.LisbookLibrary.localCover(cover,book);title.textContent=book.title;a.append(cover,title);article.append(a);shelf.append(article);}
    const activity=window.LisbookLibrary.activity(books),active=books.filter(b=>activity.get(b.id)?.position>0).sort((a,b)=>activity.get(b.id).updated-activity.get(a.id).updated);if(active.length){const b=active[0],p=document.createElement("p"),a=link(b);p.textContent=b.title+" · "+t("web.copy.resume_at",{position:window.LisbookLibrary.clock(activity.get(b.id).position)});a.className="action ui-button ui-button--primary";a.textContent=t("web.copy.resume");window.LisbookIcons.prepend(a,"play");recent.replaceChildren(p,a);}
  }catch{empty.textContent=t("web.copy.unavailable_library");}
  // Session-local resume only: no raw URL or audio payload is persisted.
  try{const online=JSON.parse(sessionStorage.getItem("lisbook.stream.session.v1")||"null");if(online&&typeof online.book==="string"&&/^[1-9]\d{0,9}$/.test(online.book)&&Number.isInteger(online.chapter)&&online.chapter>0&&online.chapter<=1000&&Number.isFinite(online.position)&&online.position>0){const card=document.createElement("div"),p=document.createElement("p"),a=document.createElement("a");card.className="continuation-online";p.textContent=String(online.title||t("web.copy.audiobook")).slice(0,300)+" · "+t("web.copy.chapter_number",{number:online.chapter})+" · "+window.LisbookLibrary.clock(online.position);a.href="online.html?resume="+encodeURIComponent(online.book);a.className="action secondary ui-button";a.textContent=t("web.copy.resume_online");window.LisbookIcons.prepend(a,"headphones");card.append(p,a);recent.append(card);}}catch{}
  try{const docs=(await window.LisbookLibrary.documents.list()).filter(d=>d.lastRead).sort((a,b)=>b.lastRead-a.lastRead);if(docs.length){const d=docs[0],p=document.createElement("p"),a=document.createElement("a");p.textContent=d.name+" · "+t(/\.pdf$/i.test(d.name)?"web.copy.page_number":"web.copy.section_number",{number:window.LisbookLibrary.documents.position(d.key)+1});a.href="reader.html?saved="+encodeURIComponent(d.key);a.className="action ui-button ui-button--primary";a.textContent=t("web.copy.resume");window.LisbookIcons.prepend(a,"book-open");document.getElementById("home-reading").replaceChildren(p,a);}}catch{}
});

// Decorative startup only once per session; never block user interaction.
document.addEventListener("DOMContentLoaded",()=>{
  const splash=document.getElementById("lisbook-startup");
  if(!splash||navigator.userAgent.includes("LisbookAndroid/")||matchMedia("(prefers-reduced-motion: reduce)").matches)return;
  try{if(sessionStorage.getItem("lisbook.brand.startup.v1"))return;sessionStorage.setItem("lisbook.brand.startup.v1","1");}catch{return;}
  splash.hidden=false;
  splash.addEventListener("animationend",event=>{if(event.target===splash)splash.hidden=true;});
  splash.addEventListener("animationcancel",event=>{if(event.target===splash)splash.hidden=true;});
});
