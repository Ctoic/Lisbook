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
  function coverURL(raw){try{const u=new URL(raw);return u.protocol==="https:"&&!u.port&&!u.username&&!u.password&&!u.hash&&["archive.org","librivox.org"].some(h=>u.hostname===h||u.hostname.endsWith("."+h))?u.href:null;}catch{return null;}}
  const validCover=b=>b instanceof Blob&&b.size>0&&b.size<=2097152&&["image/jpeg","image/png","image/webp"].includes(b.type);
  async function downloadCover(raw){const url=coverURL(raw);if(!url)return null;try{
    const r=await fetch(url,{signal:AbortSignal.timeout(5000),credentials:"omit",referrerPolicy:"no-referrer",cache:"no-store"});const type=(r.headers.get("content-type")||"").split(";")[0];if(!r.ok||!coverURL(r.url)||!r.body||!["image/jpeg","image/png","image/webp"].includes(type)||Number(r.headers.get("content-length"))>2097152)return null;
    const reader=r.body.getReader(),chunks=[];let bytes=0;try{for(;;){const {done,value}=await reader.read();if(done)break;bytes+=value.byteLength;if(bytes>2097152){await reader.cancel();return null;}chunks.push(value);}}finally{reader.releaseLock();}
    const b=new Blob(chunks,{type});return validCover(b)?b:null;
  }catch{return null;}}
  function localCover(element,book){if(!validCover(book.coverBlob))return;const img=document.createElement("img"),url=URL.createObjectURL(book.coverBlob);img.alt="";img.addEventListener("load",()=>{element.replaceChildren(img);URL.revokeObjectURL(url);},{once:true});img.addEventListener("error",()=>URL.revokeObjectURL(url),{once:true});img.src=url;}
  function activity(books){const map=new Map();let entries=[];try{const h=JSON.parse(localStorage.getItem("lisbook.audio.progress.v1")||"null");if(h?.enabled!==false&&Array.isArray(h?.entries))entries=h.entries.filter(e=>e&&typeof e.key==="string"&&Number.isFinite(e.updated)&&Number.isFinite(e.position));}catch{}const byKey=new Map(entries.map(e=>[e.key,e]));for(const b of books){let recent;for(const file of b.files||[]){const entry=byKey.get(JSON.stringify([file.name,file.size,file.lastModified]));if(entry&&(!recent||entry.updated>recent.updated))recent=entry;}if(recent)map.set(b.id,recent);}return map;}
  const clock=seconds=>{const n=Math.max(0,Math.floor(seconds));return Math.floor(n/60)+":"+String(n%60).padStart(2,"0");};
  let documentsDb;
  function documentsOpen(){if(!documentsDb)documentsDb=new Promise((resolve,reject)=>{const r=indexedDB.open("lisbook.documents",1);r.onupgradeneeded=()=>r.result.createObjectStore("documents",{keyPath:"key"});r.onsuccess=()=>{r.result.onversionchange=()=>{r.result.close();documentsDb=null;};resolve(r.result);};r.onerror=()=>reject(r.error);r.onblocked=()=>reject(Error("Bibliothèque occupée"));}).catch(e=>{documentsDb=null;throw e;});return documentsDb;}
  async function documentsRun(mode,work){const db=await documentsOpen();return new Promise((resolve,reject)=>{const tx=db.transaction("documents",mode),s=tx.objectStore("documents");let value;tx.oncomplete=()=>resolve(value);tx.onerror=()=>reject(tx.error);tx.onabort=()=>reject(tx.error||Error("Transaction interrompue"));try{work(s,v=>value=v);}catch(e){tx.abort();reject(e);}});}
  const documents=Object.freeze({list:()=>documentsRun("readonly",(s,done)=>{s.getAll().onsuccess=e=>done(e.target.result);}),get:key=>documentsRun("readonly",(s,done)=>{s.get(key).onsuccess=e=>done(e.target.result);}),change:(key,patch)=>documentsRun("readwrite",(s,done)=>{s.get(key).onsuccess=e=>{const d=e.target.result;if(!d){if(patch.opened===true)return;tx.abort();return;}if(Object.hasOwn(patch,"favorite"))d.favorite=!!patch.favorite;if(Object.hasOwn(patch,"collection"))d.collection=String(patch.collection).trim().slice(0,80);if(patch.opened===true)d.lastRead=Date.now();if(validCover(patch.coverBlob))d.coverBlob=patch.coverBlob;s.put(d);done(d);};}),position:key=>{try{return Math.max(0,Number(localStorage.getItem("lisbook-position-"+key))||0);}catch{return 0;}}});
  // Android owns its embedded reader's appearance; Web/Windows own theirs.
  const nativeShell=navigator.userAgent.includes("LisbookAndroid/"),appearanceKey="lisbook-app-theme",appearanceDefault="system";
  let nativeTheme=null;
  const systemAppearance=matchMedia("(prefers-color-scheme: light)");
  const normalizeAppearance=value=>["dark","light","system"].includes(value)?value:appearanceDefault;
  let appearance=appearanceDefault;
  try{appearance=normalizeAppearance(localStorage.getItem(appearanceKey));}catch{}
  function applyAppearance(value){
    appearance=normalizeAppearance(value);
    document.documentElement.dataset.appTheme=nativeTheme||(appearance==="system"?(systemAppearance.matches?"light":"dark"):appearance);
    const picker=document.getElementById("app-theme");if(picker)picker.value=appearance;
  }
  if(nativeShell)window.LisbookAppearance=Object.freeze({setNativeTheme:value=>{if(value==="light"||value==="dark"){nativeTheme=value;applyAppearance(appearance);}}});
  applyAppearance(appearance);
  systemAppearance.addEventListener("change",()=>{if(appearance==="system")applyAppearance(appearance);});
  window.addEventListener("storage",event=>{if(event.key===appearanceKey||event.key===null){let value;try{value=localStorage.getItem(appearanceKey);}catch{}applyAppearance(value);}});
  document.addEventListener("DOMContentLoaded",()=>{
    const picker=document.getElementById("app-theme");if(!picker)return;
    picker.value=appearance;
    picker.addEventListener("change",()=>{applyAppearance(picker.value);try{localStorage.setItem(appearanceKey,appearance);}catch{document.getElementById("appearance-status").textContent=window.LisbookI18n?.t("settings.save_error")||"Préférence non enregistrée."; }});
  });
  window.LisbookLibrary=Object.freeze({
    documents,
    activity,clock,
    async setCollection(id,value){const db=await open();return new Promise((resolve,reject)=>{const tx=db.transaction("books","readwrite"),store=tx.objectStore("books"),req=store.get(id);req.onsuccess=()=>{if(req.result){req.result.collection=String(value).trim().slice(0,80);store.put(req.result);}};tx.oncomplete=()=>resolve();tx.onerror=()=>reject(tx.error);tx.onabort=()=>reject(tx.error||Error("Collection non enregistrée"));});},
    coverURL,downloadCover,localCover,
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
            store.put({id,title:String(book.title).slice(0,300),author:String(book.author||"").slice(0,300),collection:old?.collection??"LibriVox",source:"LibriVox / Internet Archive",chapterNumbers:items.map(x=>x.number),files:items.map(x=>x.file),bytes,favorite:old?.favorite||false,created:old?.created||Date.now(),coverBlob:validCover(book.coverBlob)?book.coverBlob:validCover(old?.coverBlob)?old.coverBlob:null});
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
