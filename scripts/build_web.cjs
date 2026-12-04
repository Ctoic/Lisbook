"use strict";
const fs=require("node:fs"),path=require("node:path"),zlib=require("node:zlib"),crypto=require("node:crypto");
const root=path.resolve(__dirname,".."),out=path.join(root,"web-dist");
const names=["index.html","workspace.html","library.html","explore.html","player.html","reader.html","faq.html","about.html","contact.html","profile.html","scan.html","gd.html","pbd.html","fs.html","adventures.html","rdpd.html","pages/login.html","pages/signup.html","phase1.css","workspace.js","offline.js","library.js","library-store.js","explore.js","player.js","reader.js","web-reader.js","data/books.json","service-worker.js","manifest.webmanifest","online.html","online.js"];
function put(name,bytes){const dst=path.join(out,name);fs.mkdirSync(path.dirname(dst),{recursive:true});fs.writeFileSync(dst,bytes);}
if(fs.existsSync(out))fs.rmSync(out,{recursive:true});fs.mkdirSync(out);
for(const name of names)put(name,fs.readFileSync(path.join(root,name)));
for(const [src,dst] of [["build/pdf.mjs","vendor/pdf.mjs"],["build/pdf.worker.mjs","vendor/pdf.worker.mjs"],["LICENSE","vendor/PDFJS-LICENSE.txt"]])put(dst,fs.readFileSync(path.join(root,"desktop/node_modules/pdfjs-dist",src)));
function crc32(b){let c=0xffffffff;for(const x of b){c^=x;for(let i=0;i<8;i++)c=(c>>>1)^((c&1)?0xedb88320:0);}return (c^0xffffffff)>>>0;}
function chunk(name,data){const type=Buffer.from(name),len=Buffer.alloc(4),crc=Buffer.alloc(4);len.writeUInt32BE(data.length);crc.writeUInt32BE(crc32(Buffer.concat([type,data])));return Buffer.concat([len,type,data,crc]);}
function icon(n){const h=Buffer.alloc(13);h.writeUInt32BE(n);h.writeUInt32BE(n,4);h[8]=8;h[9]=2;const stride=n*3+1,raw=Buffer.alloc(stride*n);for(let y=0;y<n;y++)for(let x=0;x<n;x++){const i=y*stride+1+x*3;const book=x>n*.22&&x<n*.78&&y>n*.24&&y<n*.76,spine=Math.abs(x-n*.5)<n*.025,line=book&&y>n*.35&&y<n*.66&&Math.floor(y/(n*.1))%2===0&&((x>n*.28&&x<n*.43)||(x>n*.57&&x<n*.72));const c=book&&!spine&&!line?[143,209,79]:[16,21,19];raw.set(c,i);}return Buffer.concat([Buffer.from([137,80,78,71,13,10,26,10]),chunk("IHDR",h),chunk("IDAT",zlib.deflateSync(raw)),chunk("IEND",Buffer.alloc(0))]);}
for(const n of [192,512])put("icons/icon-"+n+".png",icon(n));
const hash=crypto.createHash("sha256");for(const name of names)hash.update(fs.readFileSync(path.join(out,name)));hash.update(fs.readFileSync(path.join(out,"vendor/pdf.mjs")));hash.update(fs.readFileSync(path.join(out,"vendor/pdf.worker.mjs")));const version=hash.digest("hex").slice(0,16);
const sw=fs.readFileSync(path.join(out,"service-worker.js"),"utf8").replace("lisbook-shell-v2","lisbook-shell-"+version);put("service-worker.js",sw);
console.log("Web build ready: "+version+"; only allowlisted public assets");
