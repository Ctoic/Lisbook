"use strict";
const fs=require("node:fs"),path=require("node:path"),zlib=require("node:zlib");
const source=fs.readFileSync(path.resolve(__dirname,"../branding/headphones-v1/lisbook-symbol.svg"),"utf8");
const d=source.match(/<path d="([^"]+)"/)[1],bars=[...source.matchAll(/<rect x="(\d+)" y="(\d+)" width="(\d+)" height="(\d+)" rx="(\d+)"/g)].map(m=>m.slice(1).map(Number));
function outline(d){
 const t=d.match(/[MCSHVZ]|-?\d+(?:\.\d+)?/g);let i=0,x=0,y=0,last=null,p=[];const n=()=>Number(t[i++]),add=(a,b)=>{p.push([a,b]);x=a;y=b;};
 function cubic(a,b,c,e,f,g){const ox=x,oy=y;for(let j=1;j<=24;j++){const v=j/24,u=1-v;add(u*u*u*ox+3*u*u*v*a+3*u*v*v*c+v*v*v*f,u*u*u*oy+3*u*u*v*b+3*u*v*v*e+v*v*v*g);}last=[c,e];}
 while(i<t.length){const k=t[i++];if(k==="M"){add(n(),n());last=null;}else if(k==="H"){add(n(),y);last=null;}else if(k==="V"){add(x,n());last=null;}else if(k==="C"){cubic(n(),n(),n(),n(),n(),n());}else if(k==="S"){const a=last?2*x-last[0]:x,b=last?2*y-last[1]:y;cubic(a,b,n(),n(),n(),n());}else if(k==="Z"){add(p[0][0],p[0][1]);last=null;}else throw Error("Unsupported SVG path: "+k);}
 return p;
}
const poly=outline(d);
function insideBar(x,y,b){const [bx,by,w,h,r]=b;const dx=Math.max(Math.abs(x-bx-w/2)-w/2+r,0),dy=Math.max(Math.abs(y-by-h/2)-h/2+r,0);return dx*dx+dy*dy<=r*r;}
function crc32(b){let c=0xffffffff;for(const x of b){c^=x;for(let i=0;i<8;i++)c=(c>>>1)^((c&1)?0xedb88320:0);}return(c^0xffffffff)>>>0;}
function chunk(name,data){const type=Buffer.from(name),len=Buffer.alloc(4),crc=Buffer.alloc(4);len.writeUInt32BE(data.length);crc.writeUInt32BE(crc32(Buffer.concat([type,data])));return Buffer.concat([len,type,data,crc]);}
function icon(n){
 if(!Number.isInteger(n)||n<16||n>1024)throw Error("Invalid icon size");
 const h=Buffer.alloc(13);h.writeUInt32BE(n);h.writeUInt32BE(n,4);h[8]=8;h[9]=6;
 const stride=n*4+1,raw=Buffer.alloc(stride*n),scale=n*.69/323,samples=3,bg=[5,8,5],fg=[158,236,31];
 // Scanline crossings per subsample row, avoiding a polygon test per pixel.
 for(let y=0;y<n;y++){const hits=new Uint8Array(n);for(let sy=0;sy<samples;sy++){const py=(y+(sy+.5)/samples-n/2)/scale+130.5,cross=[];for(let j=1;j<poly.length;j++){const [a,b]=poly[j-1],[c,e]=poly[j];if((b>py)!==(e>py))cross.push(a+(py-b)*(c-a)/(e-b));}cross.sort((a,b)=>a-b);for(let x=0;x<n;x++)for(let sx=0;sx<samples;sx++){const px=(x+(sx+.5)/samples-n/2)/scale+236.5;let yes=false;for(let j=0;j<cross.length;j+=2)if(px>=cross[j]&&px<cross[j+1]){yes=true;break;}if(yes||bars.some(b=>insideBar(px,py,b)))hits[x]++;}}
 for(let x=0;x<n;x++){const a=hits[x]/(samples*samples),i=y*stride+1+x*4;raw.set([...bg.map((v,k)=>Math.round(v+(fg[k]-v)*a)),255],i);}}
 return Buffer.concat([Buffer.from([137,80,78,71,13,10,26,10]),chunk("IHDR",h),chunk("IDAT",zlib.deflateSync(raw)),chunk("IEND",Buffer.alloc(0))]);
}
module.exports={icon};
if(require.main===module){const [size,target]=process.argv.slice(2);fs.writeFileSync(target,icon(Number(size)));}
