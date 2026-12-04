// Fixed upstream metadata only. Never proxy audio or arbitrary user-provided URLs.
const endpoint="https://librivox.org/api/feed/audiobooks/";
const text=(v,n)=>String(v??"").slice(0,n);
function audio(raw){
  try{const u=new URL(raw);if(u.protocol==="http:")u.protocol="https:";if(u.protocol!=="https:"||u.port||u.username||u.password||u.hash||!(u.hostname==="archive.org"||u.hostname.endsWith(".archive.org"))||!u.pathname.toLowerCase().endsWith(".mp3"))return null;return u.href;}catch{return null;}
}
export function requestURL(q){
  const u=new URL(endpoint);u.searchParams.set("format","json");u.searchParams.set("limit","20");
  if(q.id!==undefined){if(typeof q.id!=="string"||!/^[1-9]\d{0,9}$/.test(q.id))throw Error("Invalid ID");u.searchParams.set("id",q.id);u.searchParams.set("extended","1");u.searchParams.set("limit","1");}
  else{const field=q.field??"title",term=q.q??"",offset=q.offset??"0";if(!["title","author","genre"].includes(field)||typeof term!=="string"||term.length>100||typeof offset!=="string"||!/^\d{1,5}$/.test(offset)||Number(offset)>10000)throw Error("Invalid search");if(term.trim())u.searchParams.set(field,term.trim());u.searchParams.set("offset",offset);u.searchParams.set("sort_order","desc");}
  return u;
}
export function normalize(data,detail){
  if(!Array.isArray(data?.books))return {books:[]};
  return {books:data.books.slice(0,detail?1:20).filter(b=>/^[1-9]\d{0,9}$/.test(String(b?.id))).map(b=>({
    id:String(b.id),title:text(b.title,300),language:text(b.language,60),duration:text(b.totaltime,30),
    author:Array.isArray(b.authors)?b.authors.slice(0,10).map(a=>text((a?.first_name??"")+" "+(a?.last_name??""),120).trim()).join(", "):"",
    sections:detail&&Array.isArray(b.sections)?b.sections.slice(0,1000).map((s,i)=>({number:i+1,title:text(s?.title,200),url:audio(s?.listen_url)})).filter(s=>s.url):[]
  }))};
}
export default async function handler(req,res){
  res.setHeader("Content-Type","application/json; charset=utf-8");
  res.setHeader("X-Content-Type-Options","nosniff");
  if(req.method!=="GET"){res.setHeader("Allow","GET");return res.status(405).json({error:"Method not allowed"});}
  let url;try{url=requestURL(req.query??{});}catch{return res.status(400).json({error:"Invalid request"});}
  try{
    const response=await fetch(url,{redirect:"error",signal:AbortSignal.timeout(15000),headers:{Accept:"application/json","User-Agent":"Lisbook/1.0 catalogue"}});
    if(response.status===404){res.setHeader("Cache-Control","public, s-maxage=300");return res.status(200).json({books:[]});}
    if(!response.ok)throw Error("Upstream");
    const reader=response.body.getReader(),chunks=[];let length=0;
    try{while(true){const {done,value}=await reader.read();if(done)break;length+=value.byteLength;if(length>4*1024*1024){await reader.cancel();throw Error("Response too large");}chunks.push(value);}}finally{reader.releaseLock();}
    const data=normalize(JSON.parse(Buffer.concat(chunks).toString("utf8")),url.searchParams.has("id"));
    res.setHeader("Cache-Control","public, s-maxage=900, stale-while-revalidate=3600");
    return res.status(200).json(data);
  }catch{return res.status(502).json({error:"LibriVox temporarily unavailable"});}
}
