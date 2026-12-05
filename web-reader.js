"use strict";
// Read EPUB ZIP entries without extraction or active HTML. Bounded per-entry inflation.
window.LisbookWebReader=(()=>{
  const MAX=4*1024*1024,MAX_ARCHIVE=64*1024*1024;
  function xml(text){
    // EPUB 2 commonly declares a standard XHTML/NCX DTD. Strip only a
    // recognized inert declaration before parsing; never load a DTD or expand
    // custom entities, including internal subsets and arbitrary SYSTEM URLs.
    const known=new Set([
      "<!DOCTYPE html>",
      '<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Strict//EN" "http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd">',
      '<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Transitional//EN" "http://www.w3.org/TR/xhtml1/DTD/xhtml1-transitional.dtd">',
      '<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Frameset//EN" "http://www.w3.org/TR/xhtml1/DTD/xhtml1-frameset.dtd">',
      '<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">',
      '<!DOCTYPE ncx PUBLIC "-//NISO//DTD ncx 2005-1//EN" "http://www.daisy.org/z3986/2005/ncx-2005-1.dtd">'
    ]);
    const declaration=/^(\uFEFF?\s*(?:<\?xml\s[^?]*\?>\s*)?)(<!DOCTYPE[^>]*>)/.exec(text);
    if(declaration&&known.has(declaration[2].replace(/'/g,'"').replace(/\s+/g," ")))text=declaration[1]+text.slice(declaration[0].length);
    if(/<!DOCTYPE|<!ENTITY/i.test(text))throw Error("Déclaration XML non autorisée.");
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
  // Preserve RC22 canonical text exactly; map source boundaries through whitespace normalization.
  function canonical(raw,points){
    for(const [rx,replacement] of [[/[ \t]+\n/g,"\n"],[/\n[ \t]+/g,"\n"],[/\n{3,}/g,"\n\n"],[/^\s+|\s+$/g,""]]){
      const edits=[];raw=raw.replace(rx,(match,offset)=>{edits.push({offset,length:match.length,newLength:replacement.length});return replacement;});
      const sorted=[...points].sort((a,b)=>a.at-b.at);let j=0,delta=0;
      for(const point of sorted){const original=point.at;while(j<edits.length&&edits[j].offset+edits[j].length<=original){delta+=edits[j].newLength-edits[j].length;j++;}const e=edits[j];point.at=original+delta;if(e&&original>=e.offset)point.at=e.offset+delta+Math.min(original-e.offset,e.newLength);}
    }return raw;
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
    function target(base,href,current){
      if(typeof href!=="string"||href.length>1024)return null;try{const [file,fragment=""]=href.split("#",2),path=file?normalize(base,file):current,i=chapters.indexOf(path);if(i<0)return null;const anchor=decodeURIComponent(fragment);if(anchor.length>200||/[\u0000-\u001f]/.test(anchor))return null;return {index:i,anchor};}catch{return null;}
    }
    const directory=path=>path.includes("/")?path.slice(0,path.lastIndexOf("/")):"";
    return {count:chapters.length,async cover(){try{const id=tags(pack,"meta").find(n=>n.getAttribute("name")==="cover")?.getAttribute("content");const item=tags(pack,"item").find(n=>(n.getAttribute("properties")||"").split(/\s+/).includes("cover-image"))||tags(pack,"item").find(n=>id&&n.getAttribute("id")===id);if(!item)return null;const type=item.getAttribute("media-type");if(!["image/jpeg","image/png","image/webp"].includes(type))return null;const bytes=await entry(normalize(dir,item.getAttribute("href")),true);if(bytes.length>2097152)return null;const blob=new Blob([bytes],{type});const bitmap=await createImageBitmap(blob);const safe=bitmap.width*bitmap.height<=16000000;bitmap.close();return safe?blob:null;}catch{return null;}},async toc(){
      const nav=tags(pack,"item").find(n=>(n.getAttribute("properties")||"").split(/\s+/).includes("nav"));
      if(nav){try{const navPath=normalize(dir,nav.getAttribute("href")),navDir=directory(navPath),d=xml(await entry(navPath));const root=tags(d,"nav").find(n=>[...n.attributes].some(a=>a.localName==="type"&&a.value.split(/\s+/).includes("toc")))||tags(d,"nav")[0];const out=[];if(root)for(const link of tags(root,"a").slice(0,1000)){const t=target(navDir,link.getAttribute("href"),navPath);if(!t)continue;let depth=0;for(let n=link.parentElement;n&&n!==root;n=n.parentElement)if(n.localName==="ol")depth++;out.push({...t,depth:Math.max(0,depth-1),title:link.textContent.trim().slice(0,200)||"Section "+(t.index+1)});}if(out.length)return out;}catch{}}
      // EPUB 2 NCX, including nested navigation points.
      const spine=tags(pack,"spine")[0],ncx=tags(pack,"item").find(n=>n.getAttribute("id")===spine?.getAttribute("toc")||n.getAttribute("media-type")==="application/x-dtbncx+xml");
      if(ncx)try{const path=normalize(dir,ncx.getAttribute("href")),d=xml(await entry(path)),out=[];for(const p of tags(d,"navPoint").slice(0,1000)){const children=[...p.children],label=children.find(n=>n.localName==="navLabel"),src=children.find(n=>n.localName==="content")?.getAttribute("src"),t=target(directory(path),src,path);if(!t)continue;let depth=0;for(let n=p.parentElement;n;n=n.parentElement)if(n.localName==="navPoint")depth++;out.push({...t,depth,title:label?.textContent.trim().slice(0,200)||"Section "+(t.index+1)});}if(out.length)return out;}catch{}
      const out=[];for(let i=0;i<chapters.length;i++){let title="Section "+(i+1);if(i<100)try{const d=xml(await entry(chapters[i]));title=(tags(d,"h1")[0]||tags(d,"h2")[0])?.textContent.trim().slice(0,200)||title;}catch{}out.push({index:i,title});}return out;
    },async chapter(i,{includeImages=true}={}){
      const d=xml(await entry(chapters[i])),body=tags(d,"body")[0];if(!body)throw Error("Missing chapter body.");
      const title=(tags(body,"h1")[0]||tags(body,"h2")[0])?.textContent||"Chapter "+(i+1);
      for(const svg of tags(body,"svg")){for(const raster of tags(svg,"image").slice(0,12)){const href=raster.getAttribute("href")||raster.getAttributeNS("http://www.w3.org/1999/xlink","href");if(!href)continue;const img=d.createElementNS("http://www.w3.org/1999/xhtml","img");img.setAttribute("src",href);img.setAttribute("alt","Illustration");svg.parentNode?.insertBefore(img,svg);}svg.remove();}
      for(const name of ["script","style","math","iframe","object","noscript"])for(const n of tags(body,name))n.remove();
      const blocks=new Set(["p","div","section","article","h1","h2","h3","h4","h5","h6","li","blockquote","pre","tr","dt","dd"]);
      const chunks=[],points=[],ranges=[],anchors=[],imageRefs=[],stack=[[body,true]];let length=0,visited=0;const append=s=>{chunks.push(s);length+=s.length;},point=()=>{const p={at:length};points.push(p);return p;};
      const kinds={em:"em",i:"em",strong:"strong",b:"strong",code:"code",pre:"code",blockquote:"blockquote",h2:"heading",h3:"heading",h4:"heading",h5:"heading",li:"list",td:"cell",th:"strong",sup:"sup",sub:"sub",a:"link"};
      const open=new Map(),chapterDir=directory(chapters[i]);
      while(stack.length){const [n,enter]=stack.pop();if(++visited>200000)throw Error("Chapter structure exceeds reader limit.");if(n.nodeType===Node.TEXT_NODE){if(enter)append(n.nodeValue.replace(/\s+/g," "));continue;}if(n.nodeType!==Node.ELEMENT_NODE)continue;const tag=n.localName;if(tag==="br"){if(enter)append("\n");continue;}
        if(!enter){const r=open.get(n);if(r){r.end=point();open.delete(n);}if(blocks.has(tag))append("\n\n");continue;}
        if(blocks.has(tag))append("\n\n");
        if(points.length<6000){const id=n.getAttribute("id")||n.getAttribute("name");if(id&&id.length<=200&&anchors.length<1000)anchors.push({id,point:point()});
          if(tag==="img"&&imageRefs.length<12)imageRefs.push({node:n,point:point()});
          if(kinds[tag]&&ranges.length<1500){const link=tag==="a"?target(chapterDir,n.getAttribute("href"),chapters[i]):null;if(tag!=="a"||link){const r={kind:kinds[tag],start:point(),link};ranges.push(r);open.set(n,r);}}}
        stack.push([n,false]);for(let k=n.childNodes.length-1;k>=0;k--)stack.push([n.childNodes[k],true]);
      }
      const text=canonical(chunks.join(""),points),styles=ranges.filter(r=>r.end&&r.end.at>r.start.at).map(r=>({start:r.start.at,end:r.end.at,kind:r.kind,link:r.link}));
      const images=[];let imageBytes=0;
      if(includeImages)for(const {node:n,point:p} of imageRefs){try{const path=normalize(chapterDir,n.getAttribute("src")||""),meta=entries.get(path);if(!meta||meta.size>4*1024*1024||imageBytes+meta.size>8*1024*1024)continue;const data=await entry(path,true);let type="";if(data[0]===137&&data[1]===80&&data[2]===78&&data[3]===71)type="image/png";else if(data[0]===255&&data[1]===216&&data[2]===255)type="image/jpeg";else if(String.fromCharCode(...data.slice(0,4))==="RIFF"&&String.fromCharCode(...data.slice(8,12))==="WEBP")type="image/webp";if(!type)continue;
        const blob=new Blob([data],{type});const bitmap=await createImageBitmap(blob);const safe=bitmap.width>0&&bitmap.height>0&&bitmap.width*bitmap.height<=16000000;bitmap.close();if(!safe)continue;imageBytes+=data.length;images.push({blob,at:p.at,alt:(n.getAttribute("alt")||"").slice(0,200)});
      }catch{}}
      return {title:title.slice(0,200),text,styles,images,anchors:anchors.map(a=>({id:a.id,at:a.point.at}))};
    }};
  }
  return {openEpub};
})();
