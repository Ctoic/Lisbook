// Fixed upstream metadata only. Never proxy audio or arbitrary user-provided URLs.
const endpoint="https://librivox.org/api/feed/audiobooks/";
const text=(v,n)=>String(v??"").slice(0,n);
export function audio(raw){
  try{const u=new URL(raw);if(u.protocol==="http:")u.protocol="https:";if(u.protocol!=="https:"||u.port||u.username||u.password||u.hash||!(u.hostname==="archive.org"||u.hostname.endsWith(".archive.org"))||!u.pathname.toLowerCase().endsWith(".mp3"))return null;return u.href;}catch{return null;}
}
function official(raw,id){
  try{const u=new URL(raw);if(u.protocol==="https:"&&u.hostname==="librivox.org"&&!u.port&&!u.username&&!u.password)return u.href;}catch{}
  return "https://librivox.org/rss/"+encodeURIComponent(id);
}
export function archiveId(raw){
  try{const u=new URL(raw);if(!["http:","https:"].includes(u.protocol)||!["archive.org","www.archive.org"].includes(u.hostname)||u.port||u.username||u.password)return null;
    const m=u.pathname.match(/^\/(?:details|download)\/([A-Za-z0-9_.-]{1,180})\/?$/);return m&&m[1]!=="."&&m[1]!==".."?m[1]:null;
  }catch{return null;}
}
export function archiveSections(data,id){
  if(!Array.isArray(data?.files)||data.metadata?.identifier!==id)return [];
  if(data.metadata?.access_restricted_item==="true"||data.metadata?.access_restricted_item===true)return [];
  const candidates=data.files.filter(f=>typeof f.name==="string"&&/\.mp3$/i.test(f.name)&&!/[\\/\u0000-\u001f]/.test(f.name)&&f.private!=="true"&&f.private!==true);
  // Prefer one bitrate of LibriVox recordings; never duplicate derivative tracks.
  const originals=candidates.filter(f=>f.source==="original");
  const low=candidates.filter(f=>/64kb\.mp3$/i.test(f.name)||f.format==="64Kbps MP3");
  const chosen=low.length?low:originals.length?originals:candidates.filter(f=>!/(?:128kb|64kb)\.mp3$/i.test(f.name));
  return chosen.slice().sort((a,b)=>a.name.localeCompare(b.name,"en",{numeric:true})).slice(0,1000).map((f,i)=>({number:i+1,title:text(f.title||f.name.replace(/\.mp3$/i,""),200),url:"https://archive.org/download/"+encodeURIComponent(id)+"/"+encodeURIComponent(f.name)}));
}
export async function readJSON(url){
  const response=await fetch(url,{redirect:"error",signal:AbortSignal.timeout(12000),headers:{Accept:"application/json","User-Agent":"Lisbook/1.0 catalogue"}});
  if(response.status===404)return null;
  if(!response.ok)throw Error("Upstream");
  const reader=response.body.getReader(),chunks=[];let length=0;
  try{while(true){const {done,value}=await reader.read();if(done)break;length+=value.byteLength;if(length>4*1024*1024){await reader.cancel();throw Error("Response too large");}chunks.push(value);}}finally{reader.releaseLock();}
  return JSON.parse(Buffer.concat(chunks).toString("utf8"));
}
export function coverURL(raw){
  try{const u=new URL(raw);if(u.protocol==="http:")u.protocol="https:";if(u.protocol!=="https:"||u.port||u.username||u.password||u.hash||!(["archive.org","librivox.org"].some(h=>u.hostname===h||u.hostname.endsWith("."+h))))return null;return u.href;}catch{return null;}
}
export function requestURL(q){
  const u=new URL(endpoint);u.searchParams.set("format","json");u.searchParams.set("coverart","1");u.searchParams.set("limit","20");
  if(q.id!==undefined){if(typeof q.id!=="string"||!/^[1-9]\d{0,9}$/.test(q.id))throw Error("Invalid ID");u.searchParams.set("id",q.id);u.searchParams.set("extended","1");u.searchParams.set("limit","1");}
  else{u.searchParams.set("extended","1");const field=q.field??"title",term=q.q??"",offset=q.offset??"0";if(!["title","author","genre"].includes(field)||typeof term!=="string"||term.length>100||typeof offset!=="string"||!/^\d{1,5}$/.test(offset)||Number(offset)>10000)throw Error("Invalid search");if(term.trim())u.searchParams.set(field,term.trim());u.searchParams.set("offset",offset);u.searchParams.set("sort_order","asc");}
  return u;
}
export function normalize(data,detail){
  if(!Array.isArray(data?.books))return {books:[]};
  return {books:data.books.slice(0,detail?1:20).filter(b=>/^[1-9]\d{0,9}$/.test(String(b?.id))).map(b=>({
    id:String(b.id),cover:coverURL(b.coverart_thumbnail)||coverURL(b.coverart_jpg)||(archiveId(b.url_iarchive)?"https://archive.org/services/img/"+encodeURIComponent(archiveId(b.url_iarchive)):null),official:official(b.url_librivox,b.id),title:text(b.title,300),language:text(b.language,60),duration:text(b.totaltime,30),
    author:Array.isArray(b.authors)?b.authors.slice(0,10).map(a=>text((a?.first_name??"")+" "+(a?.last_name??""),120).trim()).join(", "):"",
    sections:detail&&Array.isArray(b.sections)?b.sections.slice(0,1000).map((s,i)=>({number:i+1,title:text(s?.title,200),url:audio(s?.listen_url)})).filter(s=>s.url):[]
  }))};
}
export async function verifyAudio(raw,{fetcher=fetch,signal=AbortSignal.timeout(4500)}={}){
  let url=audio(raw);if(!url)return false;
  try{for(let hop=0;hop<4;hop++){const r=await fetcher(url,{method:"HEAD",redirect:"manual",signal,headers:{"User-Agent":"Lisbook/1.0 catalogue"}});
    if(r.status>=300&&r.status<400){const loc=r.headers.get("location");if(!loc)return false;url=audio(new URL(loc,url).href);if(!url)return false;continue;}
    const type=(r.headers.get("content-type")||"").toLowerCase();return (r.status===200||r.status===206)&&r.headers.get("content-length")!=="0"&&(!type||type.startsWith("audio/")||type.startsWith("application/octet-stream"));
  }}catch{}return false;
}
export async function verifiedCatalogue(raw,probe=verifyAudio){
  const data=normalize(raw,false);
  const source=new Map((Array.isArray(raw?.books)?raw.books:[]).slice(0,20).map(b=>[String(b?.id),b]));
  let cursor=0;const accepted=new Set(),signal=AbortSignal.timeout(12000);
  await Promise.all(Array.from({length:Math.min(6,data.books.length)},async()=>{while(cursor<data.books.length&&!signal.aborted){const b=data.books[cursor++],tracks=normalize({books:[source.get(b.id)]},true).books[0]?.sections||[];for(const t of tracks.slice(0,2)){if(signal.aborted)break;if(await probe(t.url,{signal:AbortSignal.any([signal,AbortSignal.timeout(4500)])})){accepted.add(b.id);break;}}}}));
  return {books:data.books.filter(b=>accepted.has(b.id)),hasNext:Array.isArray(raw?.books)&&raw.books.length===20};
}
export default async function handler(req,res){
  res.setHeader("Content-Type","application/json; charset=utf-8");
  res.setHeader("X-Content-Type-Options","nosniff");
  if(req.method!=="GET"){res.setHeader("Allow","GET");return res.status(405).json({error:"Method not allowed"});}
  let url;try{url=requestURL(req.query??{});}catch{return res.status(400).json({error:"Invalid request"});}
  try{
    const raw=await readJSON(url);
    const data=url.searchParams.has("id")?normalize(raw,true):await verifiedCatalogue(raw);
    if(url.searchParams.has("id")&&data.books[0]&&!data.books[0].sections.length){
      const source=raw?.books?.find(b=>String(b.id)===data.books[0].id);
      const id=archiveId(source?.url_iarchive);
      if(id){
        try{data.books[0].sections=archiveSections(await readJSON("https://archive.org/metadata/"+encodeURIComponent(id)),id);}
        catch{data.books[0].audioStatus="provider-unavailable";}
      }
      if(!data.books[0].audioStatus)data.books[0].audioStatus=data.books[0].sections.length?"archive-fallback":"not-available";
    }
    res.setHeader("Cache-Control",!data.books.length||data.books[0]?.audioStatus==="not-available"||data.books[0]?.audioStatus==="provider-unavailable"?"public, s-maxage=60":"public, s-maxage=900, stale-while-revalidate=3600");
    return res.status(200).json(data);
  }catch{return res.status(502).json({error:"LibriVox temporarily unavailable"});}
}
