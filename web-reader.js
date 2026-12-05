"use strict";
// Read EPUB ZIP entries without extraction or active HTML. Bounded per-entry inflation.
window.LisbookWebReader=(()=>{
  const MAX=4*1024*1024,MAX_ARCHIVE=64*1024*1024;
  function xml(text){
    if(/<!DOCTYPE|<!ENTITY/i.test(text))throw Error("DTD is not supported.");
    const d=new DOMParser().parseFromString(text,"application/xml");
    if(d.getElementsByTagName("parsererror").length)throw Error("Malformed EPUB XML.");
    return d;
  }
  const tags=(d,name)=>[...d.getElementsByTagNameNS("*",name)];
  function normalize(base,href){
    href=href.split("#")[0];
    if(!href||/^[\/]|[\\:%?\0]/.test(href))throw Error("Unsupported internal reference.");
    const parts=base.split("/").filter(Boolean);
    for(const p of href.split("/")){if(!p||p===".")continue;if(p===".."){if(!parts.length)throw Error("Reference escapes archive.");parts.pop();}else parts.push(p);}
    return parts.join("/");
  }
  async function openEpub(file){
    if(file.size>MAX_ARCHIVE)throw Error("EPUB exceeds 64 MiB.");
    const buffer=await file.arrayBuffer(),view=new DataView(buffer),bytes=new Uint8Array(buffer),decoder=new TextDecoder("utf-8",{fatal:true});
    const u16=p=>view.getUint16(p,true),u32=p=>view.getUint32(p,true);
    let end=-1;
    for(let i=bytes.length-22;i>=Math.max(0,bytes.length-65557);i--)if(u32(i)===0x06054b50&&i+22+u16(i+20)===bytes.length){end=i;break;}
    if(end<0||u16(end+4)||u16(end+6)||u16(end+8)!==u16(end+10))throw Error("Unsupported ZIP layout.");
    const count=u16(end+10),length=u32(end+12),offset=u32(end+16);
    if(count>10000||offset+length>end)throw Error("Archive directory exceeds limits.");
    const entries=new Map();let p=offset;
    for(let i=0;i<count;i++){
      if(p+46>offset+length||u32(p)!==0x02014b50)throw Error("Invalid ZIP entry.");
      const flags=u16(p+8),method=u16(p+10),compressed=u32(p+20),size=u32(p+24),n=u16(p+28),extra=u16(p+30),comment=u16(p+32),local=u32(p+42);
      if(p+46+n+extra+comment>offset+length)throw Error("Truncated ZIP directory.");
      const name=decoder.decode(bytes.subarray(p+46,p+46+n));
      if(entries.has(name))throw Error("Duplicate ZIP entry.");
      entries.set(name,{flags,method,compressed,size,local});p+=46+n+extra+comment;
    }
    async function entry(name,binary=false){
      const e=entries.get(name);
      if(!e||e.flags&1||e.size>MAX||e.compressed>MAX+65536||e.local+30>offset||u32(e.local)!==0x04034b50)throw Error("Unsupported or oversized EPUB entry.");
      const start=e.local+30+u16(e.local+26)+u16(e.local+28);
      if(start+e.compressed>offset)throw Error("Invalid ZIP data range.");
      const data=bytes.subarray(start,start+e.compressed);
      if(e.method===0){if(data.length!==e.size)throw Error("Invalid stored entry.");return binary?data:decoder.decode(data);}
      if(e.method!==8||typeof DecompressionStream!=="function")throw Error("Compression unsupported by this browser.");
      const reader=new Blob([data]).stream().pipeThrough(new DecompressionStream("deflate-raw")).getReader();
      let total=0;const chunks=[];
      try{for(;;){const {done,value}=await reader.read();if(done)break;total+=value.length;if(total>MAX||total>e.size){await reader.cancel();throw Error("Inflated entry exceeds limit.");}chunks.push(value);}}finally{reader.releaseLock();}
      if(total!==e.size)throw Error("Invalid uncompressed size.");
      const dataOut=new Uint8Array(await new Blob(chunks).arrayBuffer());return binary?dataOut:decoder.decode(dataOut);
    }
    const container=xml(await entry("META-INF/container.xml"));
    const opf=normalize("",tags(container,"rootfile")[0]?.getAttribute("full-path")||"");
    const pack=xml(await entry(opf)),dir=opf.includes("/")?opf.slice(0,opf.lastIndexOf("/")):"";
    const manifest=new Map(tags(pack,"item").filter(n=>["application/xhtml+xml","text/html"].includes(n.getAttribute("media-type"))).map(n=>[n.getAttribute("id"),n.getAttribute("href")]));
    const chapters=tags(pack,"itemref").filter(n=>n.getAttribute("linear")!=="no"&&manifest.has(n.getAttribute("idref"))).map(n=>normalize(dir,manifest.get(n.getAttribute("idref"))));
    if(!chapters.length||chapters.length>1000)throw Error("Unsupported chapter count.");
    return {count:chapters.length,async toc(){
      const nav=tags(pack,"item").find(n=>(n.getAttribute("properties")||"").split(/\s+/).includes("nav"));
      if(nav){try{const navPath=normalize(dir,nav.getAttribute("href")),navDir=navPath.includes("/")?navPath.slice(0,navPath.lastIndexOf("/")):"",d=xml(await entry(navPath));const root=tags(d,"nav").find(n=>[...n.attributes].some(a=>a.localName==="type"&&a.value.split(/\s+/).includes("toc")))||tags(d,"nav")[0];const out=[];if(root)for(const link of tags(root,"a").slice(0,1000)){try{const i=chapters.indexOf(normalize(navDir,link.getAttribute("href")));if(i>=0)out.push({index:i,title:link.textContent.trim().slice(0,200)||"Section "+(i+1)});}catch{}}if(out.length)return out;}catch{}}
      const out=[];for(let i=0;i<chapters.length;i++){let title="Section "+(i+1);if(i<100)try{const d=xml(await entry(chapters[i]));title=(tags(d,"h1")[0]||tags(d,"h2")[0])?.textContent.trim().slice(0,200)||title;}catch{}out.push({index:i,title});}return out;
    },async chapter(i){
      const d=xml(await entry(chapters[i])),body=tags(d,"body")[0];if(!body)throw Error("Missing chapter body.");
      const title=(tags(body,"h1")[0]||tags(body,"h2")[0])?.textContent||"Chapter "+(i+1);
      for(const name of ["script","style","svg","math","iframe","object","noscript"])for(const n of tags(body,name))n.remove();
      const blocks=new Set(["p","div","section","article","h1","h2","h3","h4","h5","h6","li","blockquote","pre","tr","dt","dd"]);
      const chunks=[],stack=[[body,true]];while(stack.length){const [n,enter]=stack.pop();if(n.nodeType===Node.TEXT_NODE){if(enter)chunks.push(n.nodeValue.replace(/\s+/g," "));continue;}if(n.nodeType!==Node.ELEMENT_NODE)continue;const tag=n.localName;if(tag==="br"){if(enter)chunks.push("\n");continue;}if(blocks.has(tag))chunks.push("\n\n");if(enter){stack.push([n,false]);for(let i=n.childNodes.length-1;i>=0;i--)stack.push([n.childNodes[i],true]);}}
      const text=chunks.join("").replace(/[ \t]+\n/g,"\n").replace(/\n[ \t]+/g,"\n").replace(/\n{3,}/g,"\n\n").trim();
      const styles=[];for(const [tag,kind] of [["em","em"],["i","em"],["strong","strong"],["b","strong"],["code","code"],["blockquote","blockquote"],["h2","heading"],["h3","heading"],["h4","heading"]])for(const n of tags(body,tag).slice(0,100)){const quote=n.textContent.replace(/\s+/g," ").trim();if(!quote||quote.length>5000)continue;const at=text.indexOf(quote);if(at>=0&&text.indexOf(quote,at+1)<0)styles.push({start:at,end:at+quote.length,kind});}
      const images=[],chapterDir=chapters[i].includes("/")?chapters[i].slice(0,chapters[i].lastIndexOf("/")):"";let imageBytes=0;
      for(const n of tags(body,"img").slice(0,12)){try{const path=normalize(chapterDir,n.getAttribute("src")||""),meta=entries.get(path);if(!meta||meta.size>2*1024*1024||imageBytes+meta.size>8*1024*1024)continue;const data=await entry(path,true);let type="";if(data[0]===137&&data[1]===80&&data[2]===78&&data[3]===71)type="image/png";else if(data[0]===255&&data[1]===216&&data[2]===255)type="image/jpeg";else if(String.fromCharCode(...data.slice(0,4))==="RIFF"&&String.fromCharCode(...data.slice(8,12))==="WEBP")type="image/webp";if(!type)continue;imageBytes+=data.length;images.push({blob:new Blob([data],{type}),alt:(n.getAttribute("alt")||"").slice(0,200)});}catch{}}
      return {title:title.slice(0,200),text,styles,images};
    }};
  }
  return {openEpub};
})();
