// Only public chapters identified by LibriVox ID and chapter number; no client-supplied URL.
import {audio,requestURL,normalize,readJSON,archiveId,archiveSections} from "./librivox.mjs";
const SIZE=1048576,MAX=100*SIZE,cache=new Map();
export function parseQuery(q){if(Object.keys(q).some(k=>!["id","chapter","offset"].includes(k))||typeof q.id!=="string"||!/^[1-9]\d{0,9}$/.test(q.id)||typeof q.chapter!=="string"||!/^[1-9]\d{0,3}$/.test(q.chapter)||Number(q.chapter)>1000||typeof q.offset!=="string"||!/^\d{1,9}$/.test(q.offset)||Number(q.offset)>=MAX||Number(q.offset)%SIZE!==0)throw Error("Invalid request");return {id:q.id,chapter:Number(q.chapter),offset:Number(q.offset)};}
function sourceUrl(raw){const v=audio(raw);if(!v)return null;const u=new URL(v);return !u.search&&/^\/(?:download\/|(?:\d+\/)?items\/)/.test(u.pathname)?v:null;}
async function source(id,chapter){
 const now=Date.now();let item=cache.get(id);if(!item||item.until<now){
  const raw=await readJSON(requestURL({id})),full=normalize(raw,true).books[0];if(!full||full.id!==id)throw Error("Unknown book");
  if(!full.sections.length){const aid=archiveId(raw?.books?.[0]?.url_iarchive);if(aid)full.sections=archiveSections(await readJSON("https://archive.org/metadata/"+encodeURIComponent(aid)),aid);}
  item={until:now+300000,sections:full.sections};if(cache.size>=32)cache.delete(cache.keys().next().value);cache.set(id,item);}
 const url=sourceUrl(item.sections.find(t=>t.number===chapter)?.url);if(!url)throw Error("Unknown chapter");return url;
}
export async function fetchChunk(raw,offset,fetcher=fetch){
 let url=sourceUrl(raw);if(!url)throw Error("Invalid source");const signal=AbortSignal.timeout(25000);
 for(let hop=0;hop<5;hop++){
  const r=await fetcher(url,{redirect:"manual",signal,headers:{Range:"bytes="+offset+"-"+(offset+SIZE-1),"Accept-Encoding":"identity","User-Agent":"Lisbook/1.0 public audio"}});
  if(r.status>=300&&r.status<400){await r.body?.cancel();const loc=r.headers.get("location");url=loc?sourceUrl(new URL(loc,url).href):null;if(!url)throw Error("Unsafe redirect");continue;}
  const m=/^bytes (\d+)-(\d+)\/(\d+)$/.exec(r.headers.get("content-range")||""),type=(r.headers.get("content-type")||"").toLowerCase();
  if(r.status!==206||!m||Number(m[1])!==offset||Number(m[3])>MAX||Number(m[3])<=offset||Number(m[2])!==Math.min(offset+SIZE-1,Number(m[3])-1)||!r.body||!(type.startsWith("audio/")||type.startsWith("application/octet-stream"))){await r.body?.cancel();throw Error("Invalid audio range");}
  const expected=Number(m[2])-offset+1,reader=r.body.getReader(),parts=[];let bytes=0;try{while(true){const {done,value}=await reader.read();if(done)break;bytes+=value.length;if(bytes>expected){await reader.cancel();throw Error("Range exceeds limit");}parts.push(value);}}finally{reader.releaseLock();}
  if(bytes!==expected)throw Error("Incomplete range");const data=Buffer.concat(parts);if(offset===0&&!(data.subarray(0,3).toString()==="ID3"||data[0]===255&&(data[1]&224)===224))throw Error("Invalid MP3");return {data,total:Number(m[3]),end:Number(m[2])};
 }throw Error("Too many redirects");
}
export default async function handler(req,res){
 res.setHeader("X-Content-Type-Options","nosniff");res.setHeader("Cache-Control","no-store");if(req.method!=="GET"){res.setHeader("Allow","GET");return res.status(405).json({error:"Method not allowed"});}
 let q;try{q=parseQuery(req.query||{});}catch{return res.status(400).json({error:"Invalid chapter range"});}
 try{const r=await fetchChunk(await source(q.id,q.chapter),q.offset);res.setHeader("Content-Type","audio/mpeg");res.setHeader("Content-Range","bytes "+q.offset+"-"+r.end+"/"+r.total);res.setHeader("Content-Length",String(r.data.length));return res.status(206).send(r.data);}catch{return res.status(502).json({error:"Public audio unavailable"});}
}
