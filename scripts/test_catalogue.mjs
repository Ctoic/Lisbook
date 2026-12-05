import assert from "node:assert/strict";
import {requestURL,normalize,archiveId,archiveSections,coverURL,verifiedCatalogue,verifyAudio} from "../api/librivox.mjs";
const u=requestURL({field:"author",q:"Victor Hugo",offset:"20"});assert.equal(u.hostname,"librivox.org");assert.equal(u.searchParams.get("author"),"Victor Hugo");assert.equal(u.searchParams.get("limit"),"20");
assert.throws(()=>requestURL({field:"url",q:"bad"}));assert.throws(()=>requestURL({id:"../secret"}));assert.throws(()=>requestURL({offset:"10001"}));
const book={id:"123",title:"<script>test</script>",authors:[{first_name:"Victor",last_name:"Hugo"}],language:"French",sections:[{title:"Valid",listen_url:"http://archive.org/download/test/a.mp3"},{title:"Bad",listen_url:"https://archive.org.evil.example/a.mp3"},{title:"Bad",listen_url:"https://archive.org:8443/a.mp3"}]};
const data=normalize({books:[book]},true);assert.equal(data.books[0].sections.length,1);assert.equal(data.books[0].sections[0].url,"https://archive.org/download/test/a.mp3");assert.equal(data.books[0].author,"Victor Hugo");assert.equal(normalize({books:[book]},false).books[0].sections.length,0);
console.log("LibriVox request/response and URL restrictions passed");

assert.equal(archiveId("https://archive.org/details/valid_librivox"),"valid_librivox");assert.equal(archiveId("https://archive.org.evil.test/details/x"),null);
const archive={metadata:{identifier:"valid_librivox"},files:[{name:"chapter10_64kb.mp3"},{name:"chapter2_64kb.mp3"},{name:"chapter2_128kb.mp3"},{name:"../bad.mp3"},{name:"private_64kb.mp3",private:"true"}]};const tracks=archiveSections(archive,"valid_librivox");assert.equal(tracks.length,2);assert.ok(tracks[0].url.endsWith("chapter2_64kb.mp3"));assert.deepEqual(archiveSections(archive,"wrong"),[]);

assert.equal(requestURL({}).searchParams.get("coverart"),"1");assert.equal(coverURL("http://librivox.org/cover.jpg"),"https://librivox.org/cover.jpg");assert.equal(coverURL("https://archive.org.evil.test/cover.png"),null);assert.equal(normalize({books:[{id:"123",title:"Test",url_iarchive:"https://archive.org/details/example"}]},false).books[0].cover,"https://archive.org/services/img/example");

assert.equal(requestURL({}).searchParams.get("extended"),"1");
const filtered=await verifiedCatalogue({books:[book,{id:"124",title:"Empty",sections:[]},{id:"125",title:"Broken",sections:[{listen_url:"https://archive.org/dead.mp3"}]}]},async url=>url.endsWith("/a.mp3"));assert.deepEqual(filtered.books.map(b=>b.id),["123"]);assert.equal(filtered.hasNext,false);
assert.equal(await verifyAudio("https://archive.org/test.mp3",{fetcher:async()=>new Response(null,{status:404})}),false);assert.equal(await verifyAudio("https://archive.org/test.mp3",{fetcher:async()=>new Response(null,{status:200,headers:{"content-type":"text/html"}})}),false);assert.equal(await verifyAudio("https://archive.org/test.mp3",{fetcher:async()=>new Response(null,{status:200,headers:{"content-type":"audio/mpeg","content-length":"10"}})}),true);

import {parseQuery,fetchChunk} from "../api/audio-chunk.mjs";
assert.deepEqual(parseQuery({id:"57",chapter:"1",offset:"0"}),{id:"57",chapter:1,offset:0});
assert.throws(()=>parseQuery({id:"57",chapter:"1",offset:"0",url:"https://example.com"}));
assert.throws(()=>parseQuery({id:"57",chapter:"1",offset:"12"}));
const partial=await fetchChunk("https://archive.org/download/test/a.mp3",0,async()=>new Response(new Uint8Array([73,68,51,0]),{status:206,headers:{"Content-Range":"bytes 0-3/4","Content-Type":"audio/mpeg"}}));assert.equal(partial.total,4);assert.equal(partial.data.length,4);
await assert.rejects(fetchChunk("https://archive.org/download/test/a.mp3",0,async()=>new Response("bad",{status:200})));
await assert.rejects(fetchChunk("https://archive.org/download/test/a.mp3",0,async()=>new Response(null,{status:302,headers:{Location:"https://example.com/a.mp3"}})));
console.log("Scoped audio relay, range integrity and redirect policy passed");
