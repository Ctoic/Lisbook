import {createHash} from "node:crypto";
import {readJSON,requestURL,normalize} from "../api/librivox.mjs";
import {fetchChunk} from "../api/audio-chunk.mjs";
const raw=await readJSON(requestURL({id:"57"}));const book=normalize(raw,true).books[0];if(book?.id!=="57")throw Error("Book 57 unavailable");
const chapter=book.sections.find(c=>c.number===1);if(!chapter)throw Error("Chapter 1 unavailable");
let offset=0,total=0;const hash=createHash("sha256");
do{const r=await fetchChunk(chapter.url,offset);if(total&&r.total!==total)throw Error("Source changed");total=r.total;hash.update(r.data);offset+=r.data.length;console.log("Received",offset,"/",total);}while(offset<total);
if(!total||offset!==total)throw Error("Incomplete MP3");
console.log("LIVE AUDIO COMPLETE:",book.title,chapter.title,offset,"bytes SHA256",hash.digest("hex"));
