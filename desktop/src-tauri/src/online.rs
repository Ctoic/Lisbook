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
fn release_metadata()->R<Value>{
 let u=Url::parse(RELEASE_API).unwrap();let (status,_,body)=one(&u,256*1024,20,false)?;
 if status==404{return Ok(Value::Null)}
 if status!=200{return Err(format!("Release HTTP {status}"))}
 serde_json::from_slice(&body).map_err(|_|"Invalid release response".into())
}
// Stable outranks all release candidates with the same base version.
fn candidate_version(s:&str)->Option<([u32;3],u32)>{
 let (base,rc)=match s.split_once("-rc."){Some((b,n))=>{if n.is_empty()||n.len()>9||n.starts_with('0')||!n.bytes().all(|c|c.is_ascii_digit()){return None}(b,n.parse().ok()?)},None=>(s,u32::MAX)};
 Some((stable_version(base)?,rc))
}
fn beta_tag(raw:&Value)->Option<&str>{
 if raw["draft"].as_bool()!=Some(false){return None}
 let tag=raw["tag_name"].as_str()?;
 let (_,rc)=candidate_version(tag.strip_prefix('v')?)?;
 if raw["prerelease"].as_bool()!=Some(rc!=u32::MAX){return None}Some(tag)
}
fn beta_select(raw:&Value)->Option<&Value>{
 raw.as_array()?.iter().take(30).filter_map(|r|Some((candidate_version(beta_tag(r)?.strip_prefix('v')?)?,r))).max_by_key(|(version,_)|*version).map(|(_,r)|r)
}
fn beta_metadata()->R<Value>{
 let u=Url::parse("https://api.github.com/repos/YakeDev/Lisbook/releases?per_page=30").unwrap();
 let (status,_,body)=one(&u,1024*1024,20,false)?;
 if status==404{return Ok(Value::Null)}
 if status!=200{return Err(format!("Release HTTP {status}"))}
 let raw:Value=serde_json::from_slice(&body).map_err(|_|"Invalid release response")?;Ok(beta_select(&raw).cloned().unwrap_or(Value::Null))
}
pub fn beta_release()->R<Value>{
 let current=env!("CARGO_PKG_VERSION");let raw=beta_metadata()?;let selected=Some(&raw);let tag=selected.and_then(beta_tag);
 let available=tag.and_then(|t|candidate_version(&t[1..])).zip(candidate_version(current)).is_some_and(|(a,b)|a>b);
 // A beta still needs the independently signed manifest and matching platform signer.
 let installer=manifest_key().is_some()&&windows_asset_for(&raw,true).is_some();
 Ok(json!({"current":current,"latest":tag,"available":available,"installer":installer,"prerelease":selected.is_some_and(|r|r["prerelease"].as_bool()==Some(true))}))
}
pub fn stable_release()->R<Value>{
 let current=env!("CARGO_PKG_VERSION");let raw=release_metadata()?;let tag=release_tag(&raw);Ok(json!({"current":current,"latest":tag,"available":tag.is_some_and(|s|newer_stable(s,current)),"installer":manifest_key().is_some()&&windows_asset(&raw).is_some()}))
}
#[cfg(test)]
mod update_tests{
 use super::*;
 #[test] fn beta_channel(){
  assert!(candidate_version("1.0.0-rc.34")>candidate_version("1.0.0-rc.33"));
  assert!(candidate_version("1.0.0")>candidate_version("1.0.0-rc.999"));
  assert!(candidate_version("1.0.0-rc.01").is_none());
  let versions=json!([{"draft":false,"prerelease":true,"tag_name":"v1.0.0-rc.9"},{"draft":true,"prerelease":true,"tag_name":"v9.0.0-rc.1"},{"draft":false,"prerelease":true,"tag_name":"v1.0.0-rc.34"},{"draft":false,"prerelease":false,"tag_name":"v1.0.0-rc.99"}]);
  assert_eq!(beta_select(&versions).and_then(beta_tag),Some("v1.0.0-rc.34"));
  assert!(beta_select(&versions).and_then(windows_asset).is_none());
 }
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

const MAX_INSTALLER:usize=200*1024*1024;
const WINDOWS_ASSET:&str="Lisbook-windows-x64-setup.exe";
struct WindowsAsset{tag:String,url:Url,size:usize,digest:String}
fn windows_asset(raw:&Value)->Option<WindowsAsset>{windows_asset_for(raw,false)}
fn windows_asset_for(raw:&Value,beta:bool)->Option<WindowsAsset>{
 let tag=if beta{beta_tag(raw)?}else{release_tag(raw)?};let mut found=None;
 let expected=format!("{RELEASE_PAGE}/download/{tag}/{WINDOWS_ASSET}");
 for a in raw["assets"].as_array()?{
  if a["name"].as_str()!=Some(WINDOWS_ASSET){continue}
  if found.is_some()||a["state"].as_str()!=Some("uploaded")||a["browser_download_url"].as_str()!=Some(expected.as_str()){return None}
  let size=usize::try_from(a["size"].as_u64()?).ok()?;if size==0||size>MAX_INSTALLER{return None}
  let digest=a["digest"].as_str()?.strip_prefix("sha256:")?;
  if digest.len()!=64||!digest.bytes().all(|b|b.is_ascii_digit()||(b'a'..=b'f').contains(&b)){return None}
  found=Some(WindowsAsset{tag:tag.into(),url:Url::parse(&expected).ok()?,size,digest:digest.into()});
 }found
}
fn release_mirror(u:&Url)->bool{u.scheme()=="https"&&u.host_str()==Some("release-assets.githubusercontent.com")&&u.port().is_none()&&u.username().is_empty()&&u.password().is_none()&&u.fragment().is_none()}
fn installer_bytes(a:&WindowsAsset)->R<Vec<u8>>{
 use sha2::{Digest,Sha256};
 let mut u=a.url.clone();
 for _ in 0..4{
  let (status,next,bytes)=one(&u,a.size,300,false)?;
  if (300..400).contains(&status){u=u.join(&next).map_err(|_|"Invalid redirect")?;if !release_mirror(&u){return Err("Unsafe release redirect".into())}continue}
  if status!=200||bytes.len()!=a.size||!bytes.starts_with(b"MZ"){return Err("Invalid installer response".into())}
  let digest=Sha256::digest(&bytes).iter().map(|b|format!("{b:02x}")).collect::<String>();
  if digest!=a.digest{return Err("Installer SHA-256 mismatch".into())}return Ok(bytes)
 }Err("Too many redirects".into())
}
// Use the Windows trust provider, never a certificate value supplied by release metadata.
// Exact signer equality is intentionally conservative: certificate rotation needs a manual trusted upgrade.
#[cfg(windows)]
fn authenticode(current:&std::path::Path,candidate:Option<(&std::path::Path,&str)>)->R<()>{
 use std::os::windows::process::CommandExt;
 let root=std::env::var_os("SystemRoot").ok_or("Windows directory missing")?;
 let ps=std::path::PathBuf::from(root).join("System32").join("WindowsPowerShell").join("v1.0").join("powershell.exe");
 let script=r#"$ErrorActionPreference='Stop'; $a=Get-AuthenticodeSignature -LiteralPath $env:LISBOOK_CURRENT; if($a.Status -ne 'Valid' -or !$a.SignerCertificate){exit 2}; if($env:LISBOOK_CANDIDATE){$b=Get-AuthenticodeSignature -LiteralPath $env:LISBOOK_CANDIDATE; if($b.Status -ne 'Valid' -or !$b.SignerCertificate){exit 3}; $sha=[Security.Cryptography.SHA256]::Create(); if([Convert]::ToBase64String($sha.ComputeHash($a.SignerCertificate.RawData)) -ne [Convert]::ToBase64String($sha.ComputeHash($b.SignerCertificate.RawData))){exit 4}; $v=[Diagnostics.FileVersionInfo]::GetVersionInfo($env:LISBOOK_CANDIDATE).FileVersion; if($v.Trim() -ne $env:LISBOOK_EXPECTED_VERSION){exit 5}}; exit 0"#;
 let mut cmd=Command::new(ps);cmd.args(["-NoLogo","-NoProfile","-NonInteractive","-Command",script]).env("LISBOOK_CURRENT",current).env_remove("LISBOOK_CANDIDATE").env_remove("LISBOOK_EXPECTED_VERSION").stdin(Stdio::null()).stdout(Stdio::null()).stderr(Stdio::null()).creation_flags(0x08000000);
 if let Some((p,v))=candidate{cmd.env("LISBOOK_CANDIDATE",p).env("LISBOOK_EXPECTED_VERSION",v);}
 if !cmd.status().map_err(|_|"Windows signature verification unavailable")?.success(){return Err("Signature or version incompatible. Use the official release and verify its publisher.".into())}Ok(())
}
#[cfg(windows)]
pub fn install_release(beta:bool,expected:&str)->R<()>{
 use std::io::Write;
 let raw=if beta{beta_metadata()?}else{release_metadata()?};let a=windows_asset_for(&raw,beta).ok_or("No verified installer metadata")?;
 let newer=if beta{candidate_version(&a.tag[1..]).zip(candidate_version(env!("CARGO_PKG_VERSION"))).is_some_and(|(a,b)|a>b)}else{newer_stable(&a.tag,env!("CARGO_PKG_VERSION"))};
 if !newer||a.tag!=expected{return Err("Release changed or is not newer; check again".into())}
 let current=std::env::current_exe().map_err(|_|"Installed executable unavailable")?;
 authenticode(&current,None)?;
 verify_release_manifest(&a)?;
 let bytes=installer_bytes(&a)?;
 let nonce=std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_err(|_|"Clock unavailable")?.as_nanos();
 let dir=std::env::temp_dir().join(format!("lisbook-update-{}-{nonce}",std::process::id()));
 std::fs::create_dir(&dir).map_err(|_|"Cannot reserve update directory")?;
 let path=dir.join(WINDOWS_ASSET);
 let result=(||->R<()>{let mut file=std::fs::OpenOptions::new().write(true).create_new(true).open(&path).map_err(|_|"Cannot create installer")?;file.write_all(&bytes).map_err(|_|"Insufficient storage or write failure")?;file.sync_all().map_err(|_|"Cannot flush installer")?;drop(file);
  authenticode(&current,Some((&path,&a.tag[1..])))?;
  // Explicitly invoked by the confirmed settings action; no command shell.
  Command::new(&path).current_dir(&dir).spawn().map_err(|_|"Cannot start installer")?;Ok(())
 })();
 if result.is_err(){let _=std::fs::remove_file(&path);let _=std::fs::remove_dir(&dir);}result
}
#[cfg(not(windows))]
pub fn install_release(_beta:bool,_expected:&str)->R<()>{Err("Windows only".into())}
#[cfg(test)]
mod installer_tests{
 use super::*;
 #[test]fn asset_policy(){
  let url=format!("{RELEASE_PAGE}/download/v1.0.0/{WINDOWS_ASSET}");
  let mut j=json!({"draft":false,"prerelease":false,"tag_name":"v1.0.0","assets":[{"name":WINDOWS_ASSET,"state":"uploaded","size":1024,"digest":format!("sha256:{}","a".repeat(64)),"browser_download_url":url}]});
  assert!(windows_asset(&j).is_some());j["assets"][0]["browser_download_url"]=json!("https://evil.example/update.exe");assert!(windows_asset(&j).is_none());
  j["tag_name"]=json!("v1.0.0-rc.35");j["prerelease"]=json!(true);
  j["assets"][0]["browser_download_url"]=json!(format!("{RELEASE_PAGE}/download/v1.0.0-rc.35/{WINDOWS_ASSET}"));
  assert!(windows_asset(&j).is_none()&&windows_asset_for(&j,true).is_some());
  assert!(!release_mirror(&Url::parse("https://release-assets.githubusercontent.com.evil.example/a").unwrap()));
 }
}

const MANIFEST_KEY_HEX:&str=include_str!("../../../security/update-root.hex");
fn decode_hex(s:&str)->Option<Vec<u8>>{
 if s.len()%2!=0||!s.bytes().all(|b|b.is_ascii_hexdigit()){return None}
 (0..s.len()).step_by(2).map(|i|u8::from_str_radix(&s[i..i+2],16).ok()).collect()
}
fn manifest_key()->Option<Vec<u8>>{let k=decode_hex(MANIFEST_KEY_HEX.trim())?;if k.len()!=32||k.iter().all(|b|*b==0){return None}Some(k)}
fn verify_ed25519(key:&[u8],body:&[u8],sig:&[u8])->R<()>{
 let pk=ed25519_compact::PublicKey::from_slice(key).map_err(|_|"Invalid release public key")?;
 let signature=ed25519_compact::Signature::from_slice(sig).map_err(|_|"Invalid manifest signature")?;
 pk.verify(body,&signature).map_err(|_|"Manifest signature refused".into())
}
fn small_release_asset(tag:&str,name:&str,max:usize)->R<Vec<u8>>{
 if !["release-manifest.json","release-manifest.sig"].contains(&name)||candidate_version(tag.strip_prefix('v').unwrap_or("")).is_none(){return Err("Invalid metadata path".into())}
 let mut url=Url::parse(&format!("{RELEASE_PAGE}/download/{tag}/{name}")).map_err(|_|"Invalid release URL")?;
 for _ in 0..4{let(code,next,body)=one(&url,max,20,false)?;
  if (300..400).contains(&code){url=url.join(&next).map_err(|_|"Invalid redirect")?;if !release_mirror(&url){return Err("Unsafe metadata redirect".into())}continue}
  if code==200&&!body.is_empty(){return Ok(body)}return Err("Release metadata unavailable".into())
 }Err("Too many metadata redirects".into())
}
fn manifest_matches(body:&[u8],a:&WindowsAsset)->R<()>{
 let m:Value=serde_json::from_slice(body).map_err(|_|"Invalid signed manifest")?;
 let source=m["source_commit"].as_str().unwrap_or("");
 let item=&m["assets"][WINDOWS_ASSET];
 if m["schema"].as_u64()!=Some(1)||m["repository"].as_str()!=Some("YakeDev/Lisbook")||m["channel"].as_str()!=Some(if a.tag.contains("-rc."){"beta"}else{"stable"})||m["version"].as_str()!=Some(&a.tag[1..])||source.len()!=40||!source.bytes().all(|b|b.is_ascii_digit()||(b'a'..=b'f').contains(&b))||item["sha256"].as_str()!=Some(a.digest.as_str())||item["size"].as_u64()!=Some(a.size as u64){return Err("Manifest artifact identity mismatch".into())}Ok(())
}
fn verify_release_manifest(a:&WindowsAsset)->R<()>{
 let key=manifest_key().ok_or("Production update key not configured")?;
 let body=small_release_asset(&a.tag,"release-manifest.json",16384)?;
 let sig=small_release_asset(&a.tag,"release-manifest.sig",64)?;
 verify_ed25519(&key,&body,&sig)?;manifest_matches(&body,a)
}
#[cfg(test)]
mod manifest_client_tests{
 use super::*;
 #[test]fn rfc8032_vector(){
  let pk=decode_hex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a").unwrap();
  let mut sig=decode_hex("e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b").unwrap();
  assert!(verify_ed25519(&pk,b"",&sig).is_ok());assert!(verify_ed25519(&pk,b"tampered",&sig).is_err());sig[0]^=1;assert!(verify_ed25519(&pk,b"",&sig).is_err());
 }
 #[test]fn artifact_binding(){
  let a=WindowsAsset{tag:"v1.0.0".into(),url:Url::parse(RELEASE_PAGE).unwrap(),size:100,digest:"a".repeat(64)};
  let mut m=json!({"schema":1,"repository":"YakeDev/Lisbook","channel":"stable","version":"1.0.0","source_commit":"b".repeat(40),"assets":{(WINDOWS_ASSET):{"sha256":a.digest.clone(),"size":100}}});
  assert!(manifest_matches(&serde_json::to_vec(&m).unwrap(),&a).is_ok());let beta=WindowsAsset{tag:"v1.0.0-rc.35".into(),url:a.url.clone(),size:a.size,digest:a.digest.clone()};m["version"]=json!("1.0.0-rc.35");assert!(manifest_matches(&serde_json::to_vec(&m).unwrap(),&beta).is_err());m["channel"]=json!("beta");assert!(manifest_matches(&serde_json::to_vec(&m).unwrap(),&beta).is_ok());m["version"]=json!("1.0.0");m["channel"]=json!("stable");m["assets"][WINDOWS_ASSET]["size"]=json!(101);assert!(manifest_matches(&serde_json::to_vec(&m).unwrap(),&a).is_err());
 }
}
