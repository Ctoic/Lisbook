"use strict";
document.addEventListener("DOMContentLoaded",async()=>{
  const shelf=document.getElementById("home-shelf"),recent=document.getElementById("home-recent"),empty=document.getElementById("home-empty");
  try{const books=(await window.LisbookLibrary.list()).sort((a,b)=>b.created-a.created);empty.hidden=books.length>0;
    const link=b=>{const a=document.createElement("a");a.href="player.html?book="+encodeURIComponent(b.id);return a;};
    for(const book of books.slice(0,12)){const article=document.createElement("article"),a=link(book),cover=document.createElement("div"),title=document.createElement("h3");cover.className="editorial-cover";cover.textContent=book.title;window.LisbookLibrary.localCover(cover,book);title.textContent=book.title;a.append(cover,title);article.append(a);shelf.append(article);}
    if(books.length){const b=books[0],p=document.createElement("p"),a=link(b);p.textContent=b.title+" · Dernier ajout enregistré";a.className="action secondary";a.textContent="Ouvrir le lecteur";recent.replaceChildren(p,a);}
  }catch{empty.textContent="Bibliothèque locale indisponible.";}
});
