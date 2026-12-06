"use strict";
const fs=require("node:fs"),path=require("node:path"),zlib=require("node:zlib"),crypto=require("node:crypto");
const root=path.resolve(__dirname,".."),out=path.join(root,"web-dist");
const names=["index.html","workspace.html","library.html","explore.html","player.html","reader.html","faq.html","about.html","contact.html","profile.html","scan.html","gd.html","pbd.html","fs.html","adventures.html","rdpd.html","pages/login.html","pages/signup.html","phase1.css","reader-atomic.css","branding/headphones-v1/lisbook-symbol.svg","i18n-catalogue.js","i18n.js","lisbook-icons.js","lucide-LICENSE.txt","LICENSE","home.js","workspace.js","offline.js","library.js","library-store.js","explore.js","player.js","reader.js","web-reader.js","data/books.json","service-worker.js","manifest.webmanifest","online.html","online.js"];
function put(name,bytes){const dst=path.join(out,name);fs.mkdirSync(path.dirname(dst),{recursive:true});fs.writeFileSync(dst,bytes);}
if(fs.existsSync(out))fs.rmSync(out,{recursive:true});fs.mkdirSync(out);
for(const name of names)put(name,fs.readFileSync(path.join(root,name)));
for(const [src,dst] of [["build/pdf.mjs","vendor/pdf.mjs"],["build/pdf.worker.mjs","vendor/pdf.worker.mjs"],["LICENSE","vendor/PDFJS-LICENSE.txt"]])put(dst,fs.readFileSync(path.join(root,"desktop/node_modules/pdfjs-dist",src)));
const {icon}=require("./brand_icon.cjs");
for(const n of [192,512])put("icons/icon-"+n+".png",icon(n));
const hash=crypto.createHash("sha256");for(const name of names)hash.update(fs.readFileSync(path.join(out,name)));hash.update(fs.readFileSync(path.join(out,"icons/icon-192.png")));hash.update(fs.readFileSync(path.join(out,"icons/icon-512.png")));hash.update(fs.readFileSync(path.join(out,"vendor/pdf.mjs")));hash.update(fs.readFileSync(path.join(out,"vendor/pdf.worker.mjs")));const version=hash.digest("hex").slice(0,16);
const sw=fs.readFileSync(path.join(out,"service-worker.js"),"utf8").replace(/const CACHE="lisbook-shell-[^"]+";/,'const CACHE="lisbook-shell-'+version+'";');if(!sw.includes('const CACHE="lisbook-shell-'+version+'";'))throw Error("Offline cache identity was not updated");put("service-worker.js",sw);
console.log("Web build ready: "+version+"; only allowlisted public assets");
