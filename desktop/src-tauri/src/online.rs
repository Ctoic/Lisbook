//! Bounded Windows system HTTPS transport, without shell or arbitrary command execution.
use serde_json::{Value,json};
use tauri::Url;
use std::{io::Read,process::{Command,Stdio}};
type R<T>=Result<T,String>;
const MAX_AUDIO:usize=100*1024*1024;
fn audio_url(raw:&str)->Option<Url>{
 let mut u=Url::parse(raw).ok()?;if u.scheme()=="http"{u.set_scheme("https").ok()?;}let h=u.host_str()?;
 let path=u.path();let shard=path.trim_start_matches('/').split_once("/items/").is_some_and(|(n,_)|!n.is_empty()&&n.bytes().all(|b|b.is_ascii_digit()));
 if u.scheme()!="https"||u.port().is_some()||!u.username().is_empty()||u.password().is_some()||u.fragment().is_some()||u.query().is_some()||!(h=="archive.org"||h.ends_with(".archive.org"))||!path.to_ascii_lowercase().ends_with(".mp3")||!(path.starts_with("/download/")||path.starts_with("/items/")||shard){return None}Some(u)
}
fn id_ok(id:&str)->bool{!id.is_empty()&&id.len()<=10&&!id.starts_with('0')&&id.bytes().all(|c|c.is_ascii_digit())}
fn txt(v:&Value,n:usize)->String{v.as_str().unwrap_or("").chars().take(n).collect()}
fn one(u:&Url,limit:usize,timeout:u64,range:bool)->R<(u16,String,Vec<u8>)>{
 let p=std::env::var_os("SystemRoot").ok_or("Windows system directory missing")?;let p=std::path::PathBuf::from(p).join("System32").join("curl.exe");if !p.is_file(){return Err("Windows system curl.exe unavailable".into())}
 let mut c=Command::new(p);
 c.args(["--disable","--globoff","--silent","--show-error","--proto","=https","--connect-timeout","15","--max-time",&timeout.to_string(),"--max-filesize",&limit.to_string(),"--user-agent","Lisbook/1.0","--header","Accept-Encoding: identity","--output","-","--write-out","\n%{http_code}\n%{redirect_url}"]);
 if range{c.args(["--range","0-2"]);}c.arg("--").arg(u.as_str()).stdin(Stdio::null()).stdout(Stdio::piped()).stderr(Stdio::null());
 #[cfg(windows)]{use std::os::windows::process::CommandExt;c.creation_flags(0x08000000);}
 let mut child=c.spawn().map_err(|_|"HTTPS transport unavailable")?;let mut out=Vec::new();let read=child.stdout.take().ok_or("Missing transport output")?.take((limit+8193) as u64).read_to_end(&mut out);
 if read.is_err()||out.len()>limit+8192{let _=child.kill();let _=child.wait();return Err("Response exceeds limit".into())}
 if !child.wait().map_err(|_|"Transport failure")?.success(){return Err("HTTPS transfer failed or timed out".into())}
 let end=out.iter().rposition(|b|*b==b'\n').ok_or("Invalid transport status")?;let start=out[..end].iter().rposition(|b|*b==b'\n').ok_or("Invalid transport status")?;
 let code=std::str::from_utf8(&out[start+1..end]).map_err(|_|"Invalid status")?.parse::<u16>().map_err(|_|"Invalid status")?;let redirect=String::from_utf8(out[end+1..].to_vec()).map_err(|_|"Invalid redirect")?;out.truncate(start);if out.len()>limit{return Err("Response exceeds limit".into())}Ok((code,redirect,out))
}
fn get_audio(raw:&str,limit:usize,timeout:u64,range:bool)->R<Vec<u8>>{
 let mut u=audio_url(raw).ok_or("Unsupported MP3 source")?;
 for _ in 0..5{let (code,next,body)=one(&u,limit,timeout,range)?;if (300..400).contains(&code){u=audio_url(&next).ok_or("Unsafe audio redirect")?;continue}if code==200||range&&code==206{return Ok(body)}return Err(format!("Audio HTTP {code}"))}Err("Too many redirects".into())
}
fn mp3(b:&[u8])->bool{b.starts_with(b"ID3")||b.len()>=2&&b[0]==255&&(b[1]&224)==224}
fn tracks(b:&Value)->Vec<Value>{b["sections"].as_array().into_iter().flatten().take(1000).enumerate().filter_map(|(i,s)|Some(json!({"number":i+1,"title":txt(&s["title"],200),"url":audio_url(s["listen_url"].as_str()?)?.as_str()}))).collect()}
fn normalize(b:&Value,detail:bool)->Option<Value>{
 let id=b["id"].as_str().map(str::to_owned).or_else(||b["id"].as_u64().map(|n|n.to_string()))?;if !id_ok(&id){return None}
 let authors=b["authors"].as_array().into_iter().flatten().take(10).map(|a|format!("{} {}",txt(&a["first_name"],120),txt(&a["last_name"],120))).collect::<Vec<_>>().join(", ");
 let cover=b["coverart_thumbnail"].as_str().filter(|s|!s.is_empty()).or_else(||b["coverart_jpg"].as_str()).unwrap_or("").replace("http://","https://");
 Some(json!({"id":id,"title":txt(&b["title"],300),"author":authors,"language":txt(&b["language"],60),"duration":txt(&b["totaltime"],30),"cover":cover,"sections":if detail{tracks(b)}else{vec![]}}))
}
pub fn catalogue(field:String,q:String,offset:u32,id:Option<String>)->R<Value>{
 if !["title","author","genre"].contains(&field.as_str())||q.chars().count()>100||offset>10000||id.as_ref().is_some_and(|x|!id_ok(x)){return Err("Invalid catalogue request".into())}
 let mut u=Url::parse("https://librivox.org/api/feed/audiobooks/").unwrap();
 {let mut p=u.query_pairs_mut();p.append_pair("format","json").append_pair("coverart","1").append_pair("extended","1");if let Some(ref id)=id{p.append_pair("id",id).append_pair("limit","1");}else{p.append_pair("limit","20").append_pair("offset",&offset.to_string()).append_pair("sort_order","asc");if !q.trim().is_empty(){p.append_pair(&field,q.trim());}}}
 let (code,_,body)=one(&u,4*1024*1024,35,false)?;if code!=200{return Err(format!("Catalogue HTTP {code}"))}let raw:Value=serde_json::from_slice(&body).map_err(|_|"Invalid catalogue response")?;let list=raw["books"].as_array().cloned().unwrap_or_default();let has_next=list.len()>=20;
 if let Some(ref wanted)=id{return Ok(json!({"books":list.iter().take(1).filter_map(|b|normalize(b,true)).filter(|b|b["id"].as_str()==Some(wanted.as_str())).collect::<Vec<_>>(),"hasNext":false}))}
 // List only records with a valid source reference. Live availability checked at playback/download.
 Ok(json!({"books":list.iter().take(20).filter(|b|!tracks(b).is_empty()).filter_map(|b|normalize(b,false)).collect::<Vec<_>>(),"hasNext":has_next}))
}
pub fn chapter(id:String,number:u32)->R<Vec<u8>>{
 if !id_ok(&id)||number==0||number>1000{return Err("Invalid chapter".into())}
 let full=catalogue("title".into(),String::new(),0,Some(id))?;
 let url=full["books"][0]["sections"].as_array().and_then(|s|s.iter().find(|t|t["number"].as_u64()==Some(number as u64))).and_then(|t|t["url"].as_str()).ok_or("Chapter unavailable")?;
 let data=get_audio(url,MAX_AUDIO,180,false)?;if !mp3(&data){return Err("Invalid MP3 payload".into())}Ok(data)
}
#[cfg(test)]mod tests{use super::*;#[test]fn source_policy(){assert!(audio_url("https://archive.org/download/test/a.mp3").is_some());assert!(audio_url("https://ia800001.us.archive.org/1/items/test/a.mp3").is_some());assert!(audio_url("https://archive.org.evil.test/download/test/a.mp3").is_none());assert!(audio_url("https://archive.org/download/test/a.mp3?secret=x").is_none());assert!(mp3(b"ID3"));assert!(!mp3(b"<html>"));assert!(chapter("../secret".into(),1).is_err());}}

const RELEASE_API:&str="https://api.github.com/repos/YakeDev/Lisbook/releases/latest";
pub const RELEASE_PAGE:&str="https://github.com/YakeDev/Lisbook/releases";
fn stable_version(s:&str)->Option<[u32;3]>{
 let mut out=[0u32;3];let mut parts=s.split('.');
 for v in &mut out{let p=parts.next()?;if p.is_empty()||p.len()>9||!p.bytes().all(|c|c.is_ascii_digit())||(p.len()>1&&p.starts_with('0')){return None}*v=p.parse().ok()?;}
 if parts.next().is_some(){return None}Some(out)
}
fn newer_stable(tag:&str,current:&str)->bool{
 let Some(latest)=tag.strip_prefix('v').and_then(stable_version) else{return false};
 let (base,rc)=current.split_once("-rc.").map_or((current,false),|(base,n)|(base,!n.is_empty()&&n.len()<=9&&!n.starts_with('0')&&n.bytes().all(|c|c.is_ascii_digit())));
 if current.contains("-rc.")&&!rc{return false}
 stable_version(base).is_some_and(|installed|latest>installed||(latest==installed&&rc))
}
fn release_tag(raw:&Value)->Option<&str>{
 if raw["draft"].as_bool()!=Some(false)||raw["prerelease"].as_bool()!=Some(false){return None}
 let tag=raw["tag_name"].as_str()?;stable_version(tag.strip_prefix('v')?)?;Some(tag)
}
pub fn stable_release()->R<Value>{
 let current=env!("CARGO_PKG_VERSION");
 let u=Url::parse(RELEASE_API).unwrap();let (status,_,body)=one(&u,256*1024,20,false)?;
 if status==404{return Ok(json!({"current":current,"latest":null,"available":false}))}
 if status!=200{return Err(format!("Release HTTP {status}"))}
 let raw:Value=serde_json::from_slice(&body).map_err(|_|"Invalid release response")?;
 let tag=release_tag(&raw);Ok(json!({"current":current,"latest":tag,"available":tag.is_some_and(|s|newer_stable(s,current))}))
}
#[cfg(test)]
mod update_tests{
 use super::*;
 #[test] fn stable_channel(){
  assert!(newer_stable("v1.0.0","1.0.0-rc.33"));
  assert!(newer_stable("v1.10.0","1.9.9"));
  assert!(!newer_stable("v1.0.0","1.0.0"));
  assert!(!newer_stable("v0.9.9","1.0.0"));
  assert!(!newer_stable("v2.0.0-rc.1","1.0.0"));
  assert!(!newer_stable("v01.0.0","1.0.0"));
  assert_eq!(release_tag(&json!({"draft":false,"prerelease":false,"tag_name":"v1.0.0"})),Some("v1.0.0"));
  assert_eq!(release_tag(&json!({"draft":true,"prerelease":false,"tag_name":"v1.0.0"})),None);
 }
}
