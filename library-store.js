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
