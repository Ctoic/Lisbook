import assert from "node:assert/strict";
import {requestURL,normalize} from "../api/librivox.mjs";
const u=requestURL({field:"author",q:"Victor Hugo",offset:"20"});assert.equal(u.hostname,"librivox.org");assert.equal(u.searchParams.get("author"),"Victor Hugo");assert.equal(u.searchParams.get("limit"),"20");
assert.throws(()=>requestURL({field:"url",q:"bad"}));assert.throws(()=>requestURL({id:"../secret"}));assert.throws(()=>requestURL({offset:"10001"}));
const book={id:"123",title:"<script>test</script>",authors:[{first_name:"Victor",last_name:"Hugo"}],language:"French",sections:[{title:"Valid",listen_url:"http://archive.org/download/test/a.mp3"},{title:"Bad",listen_url:"https://archive.org.evil.example/a.mp3"},{title:"Bad",listen_url:"https://archive.org:8443/a.mp3"}]};
const data=normalize({books:[book]},true);assert.equal(data.books[0].sections.length,1);assert.equal(data.books[0].sections[0].url,"https://archive.org/download/test/a.mp3");assert.equal(data.books[0].author,"Victor Hugo");assert.equal(normalize({books:[book]},false).books[0].sections.length,0);
console.log("LibriVox request/response and URL restrictions passed");
