"use strict";
(() => {
  let pending;
  function open() {
    if (!pending) pending = new Promise((resolve,reject) => {
      const request = indexedDB.open("lisbook.library",1);
      request.onupgradeneeded = () => request.result.createObjectStore("books",{keyPath:"id"});
      request.onsuccess = () => {
        const db=request.result;
        db.onversionchange=()=>{db.close();pending=null;};
        resolve(db);
      };
      request.onerror=()=>reject(request.error);
      request.onblocked=()=>reject(new Error("Library database is blocked by another tab."));
    }).catch(error=>{pending=null;throw error;});
    return pending;
  }
  async function run(mode, operation) {
    const db=await open();
    return new Promise((resolve,reject)=>{
      const tx=db.transaction("books",mode);
      let result;
      tx.oncomplete=()=>resolve(result);
      tx.onerror=()=>reject(tx.error);
      tx.onabort=()=>reject(tx.error || new Error("Library transaction aborted."));
      try {
        const request=operation(tx.objectStore("books"));
        request.onsuccess=()=>{result=request.result;};
      } catch(error){tx.abort();reject(error);}
    });
  }
  const validAudio = file => file.type.startsWith("audio/") || /\.(mp3|m4a|m4b|ogg|wav|flac|aac|opus)$/i.test(file.name);
  window.LisbookLibrary=Object.freeze({
    list:()=>run("readonly",store=>store.getAll()),
    get:id=>run("readonly",store=>store.get(id)),
    add:book=>run("readwrite",store=>store.add(book)),
    remove:id=>run("readwrite",store=>store.delete(id)),
    async saveChapter(book,number,file){
      if(!/^[1-9]\d{0,9}$/.test(String(book.id))||!Number.isInteger(number)||number<1||number>1000||!validAudio(file)||file.size===0||file.size>104857600)throw Error("Invalid chapter");
      const db=await open(),id="librivox-"+book.id;
      return new Promise((resolve,reject)=>{
        const tx=db.transaction("books","readwrite"),store=tx.objectStore("books"),request=store.get(id);let failure;
        tx.oncomplete=()=>resolve(id);tx.onerror=()=>reject(failure||tx.error);tx.onabort=()=>reject(failure||tx.error||Error("Save aborted"));
        request.onsuccess=()=>{
          try{
            const old=request.result;
            const items=(old?.files||[]).map((f,i)=>({number:old.chapterNumbers[i],file:f})).filter(x=>x.number!==number);
            items.push({number,file});items.sort((a,b)=>a.number-b.number);
            const bytes=items.reduce((sum,x)=>sum+x.file.size,0);
            if(bytes>500000000)throw Error("Book exceeds 500 MB local storage limit");
            store.put({id,title:String(book.title).slice(0,300),author:String(book.author||"").slice(0,300),collection:"LibriVox",source:"LibriVox / Internet Archive",chapterNumbers:items.map(x=>x.number),files:items.map(x=>x.file),bytes,favorite:old?.favorite||false,created:old?.created||Date.now()});
          }catch(e){failure=e;tx.abort();}
        };
      });
    },
    async favorite(id){
      const db=await open();
      return new Promise((resolve,reject)=>{
        const tx=db.transaction("books","readwrite"),store=tx.objectStore("books"),request=store.get(id);
        request.onsuccess=()=>{if(request.result){request.result.favorite=!request.result.favorite;store.put(request.result);}};
        tx.oncomplete=()=>resolve();tx.onerror=()=>reject(tx.error);tx.onabort=()=>reject(tx.error || new Error("Library transaction aborted."));
      });
    },
    validAudio
  });
})();
