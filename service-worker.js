"use strict";
const CACHE="lisbook-shell-v14";
const names=["index.html","workspace.html","library.html","explore.html","player.html","faq.html","about.html","contact.html","profile.html","scan.html","gd.html","pbd.html","fs.html","adventures.html","rdpd.html","pages/login.html","pages/signup.html","phase1.css","reader-atomic.css","branding/headphones-v1/lisbook-symbol.svg","i18n-catalogue.js","i18n.js","lisbook-icons.js","lucide-LICENSE.txt","LICENSE","home.js","workspace.js","offline.js","library.js","library-store.js","explore.js","player.js","data/books.json","reader.html","reader.js","web-reader.js","manifest.webmanifest","icons/icon-192.png","icons/icon-512.png","vendor/pdf.mjs","vendor/pdf.worker.mjs","vendor/PDFJS-LICENSE.txt","online.html","online.js"];
const urls=new Set(names.map(p=>new URL(p,self.registration.scope).href));
const home=new URL("index.html",self.registration.scope).href;
self.addEventListener("install",event=>event.waitUntil((async()=>{const cache=await caches.open(CACHE);await cache.addAll([...urls]);})()));
self.addEventListener("message",event=>{
  if(event.data?.type!=="LISBOOK_ACTIVATE_UPDATE"||!event.source)return;
  event.waitUntil((async()=>{
    const clients=(await self.clients.matchAll({type:"window",includeUncontrolled:true})).filter(c=>c.url.startsWith(self.registration.scope));
    if(clients.some(c=>c.id!==event.source.id)){event.source.postMessage({type:"LISBOOK_UPDATE_OTHER_TABS"});return;}
    await self.skipWaiting();
  })());
});
self.addEventListener("activate",event=>event.waitUntil((async()=>{for(const name of await caches.keys())if(name.startsWith("lisbook-shell-")&&name!==CACHE)await caches.delete(name);await self.clients.claim();})()));
self.addEventListener("fetch",event=>{
  if(event.request.method!=="GET")return;
  const url=new URL(event.request.url);url.search="";url.hash="";
  const key=url.href===self.registration.scope?home:url.href;
  if(!urls.has(key))return;
  // Only immutable application resources are cached. Never cache user media.
  event.respondWith((async()=>{
    const cached=await caches.match(key,{cacheName:CACHE});if(cached)return cached;
    try{const response=await fetch(event.request);if(response.ok)return response;}catch{}
    return Response.error();
  })());
});
