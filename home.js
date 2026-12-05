"use strict";
document.addEventListener("DOMContentLoaded",async()=>{
  const shelf=document.getElementById("home-shelf"),recent=document.getElementById("home-recent"),empty=document.getElementById("home-empty");
  try{const books=(await window.LisbookLibrary.list()).sort((a,b)=>b.created-a.created);empty.hidden=books.length>0;
    const link=b=>{const a=document.createElement("a");a.href="player.html?book="+encodeURIComponent(b.id);return a;};
    for(const book of books.slice(0,12)){const article=document.createElement("article"),a=link(book),cover=document.createElement("div"),title=document.createElement("h3");cover.className="editorial-cover";cover.textContent=book.title;window.LisbookLibrary.localCover(cover,book);title.textContent=book.title;a.append(cover,title);article.append(a);shelf.append(article);}
    const activity=window.LisbookLibrary.activity(books),active=books.filter(b=>activity.get(b.id)?.position>0).sort((a,b)=>activity.get(b.id).updated-activity.get(a.id).updated);if(active.length){const b=active[0],p=document.createElement("p"),a=link(b);p.textContent=b.title+" · Reprendre à "+window.LisbookLibrary.clock(activity.get(b.id).position);a.className="action";a.textContent="Reprendre";recent.replaceChildren(p,a);}
  }catch{empty.textContent="Bibliothèque locale indisponible.";}
  try{const docs=(await window.LisbookLibrary.documents.list()).filter(d=>d.lastRead).sort((a,b)=>b.lastRead-a.lastRead);if(docs.length){const d=docs[0],p=document.createElement("p"),a=document.createElement("a");p.textContent=d.name+" · "+(/\.pdf$/i.test(d.name)?"Page ":"Section ")+(window.LisbookLibrary.documents.position(d.key)+1);a.href="reader.html?saved="+encodeURIComponent(d.key);a.className="action";a.textContent="Reprendre";document.getElementById("home-reading").replaceChildren(p,a);}}catch{}
});
