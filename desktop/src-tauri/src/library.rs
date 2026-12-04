use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};
use sha2::{Digest,Sha256};
use std::{fs, io::{Read, Write, Seek, SeekFrom}, path::{Path, PathBuf}, time::UNIX_EPOCH};
type Result<T> = std::result::Result<T, Box<dyn std::error::Error>>;
const FOLDERS: &[&str] = &["Audiobooks","Ebooks","Courses","Videos","Documents","Inbox",".lisbook"];
const MAX_ITEMS: usize = 100_000;
const MAX_BACKUP: u64 = 16 * 1024 * 1024;
#[derive(Clone)]
pub struct Library { db: PathBuf, writes:std::sync::Arc<std::sync::Mutex<()>> }
#[derive(Serialize)]
pub struct Root { pub id:i64, pub path:String, pub mode:String, pub online:bool }
#[derive(Serialize)]
pub struct Item { pub id:i64, pub root_id:i64, pub relative:String, pub kind:String, pub bytes:i64, pub available:bool, pub favorite:bool, pub collection:String, pub note:String, pub position:f64 }
#[derive(Serialize, Deserialize)]
struct Annotation { root:String, relative:String, favorite:bool, collection:String, note:String, position:f64 }
#[derive(Serialize, Deserialize)]
struct Backup { version:u32, sha256:String, items:Vec<Annotation> }
fn linked(m:&fs::Metadata)->bool {
    if m.file_type().is_symlink(){return true;}
    #[cfg(windows)] { use std::os::windows::fs::MetadataExt; if m.file_attributes() & 0x400 != 0 {return true;} }
    false
}
fn root_path(p:&Path)->Result<PathBuf>{
    let m=fs::symlink_metadata(p)?;
    if !m.is_dir()||linked(&m){return Err("Choose a regular folder, not a link".into());}
    Ok(fs::canonicalize(p)?)
}
fn inside(base:&Path,rel:&str)->Result<PathBuf>{
    if rel.is_empty()||rel.contains('\\')||rel.contains(':')||rel.contains('\0')||rel.split('/').any(|s|s.is_empty()||s=="."||s==".."){return Err("Invalid relative path".into());}
    let mut p=base.to_path_buf();
    for part in rel.split('/'){p.push(part);if linked(&fs::symlink_metadata(&p)?){return Err("Linked paths are not supported".into());}if !fs::canonicalize(&p)?.starts_with(base){return Err("Path outside library".into());}}
    Ok(p)
}
fn kind(p:&Path)->Option<(&'static str,&'static str)>{
    match p.extension()?.to_str()?.to_ascii_lowercase().as_str(){
        "mp3"=>Some(("audio","audio/mpeg")),"wav"=>Some(("audio","audio/wav")),"m4a"|"m4b"=>Some(("audio","audio/mp4")),"ogg"|"opus"=>Some(("audio","audio/ogg")),"flac"=>Some(("audio","audio/flac")),"aac"=>Some(("audio","audio/aac")),
        "mp4"|"m4v"=>Some(("video","video/mp4")),"webm"=>Some(("video","video/webm")),"mkv"=>Some(("video","video/x-matroska")),
        "pdf"=>Some(("pdf","application/pdf")),"epub"=>Some(("epub","application/epub+zip")),_=>None
    }
}
fn digest_hex(data:&[u8])->String{Sha256::digest(data).iter().map(|b|format!("{b:02x}")).collect()}
fn modified(m:&fs::Metadata)->i64{m.modified().ok().and_then(|v|v.duration_since(UNIX_EPOCH).ok()).map(|v|v.as_millis().min(i64::MAX as u128) as i64).unwrap_or(0)}
fn initialize(base:&Path)->Result<()>{
    for name in FOLDERS {let p=base.join(name);match fs::symlink_metadata(&p){Ok(m) if !m.is_dir()||linked(&m)=>return Err("Existing folder name conflicts with library layout".into()),Ok(_)=>{},Err(e) if e.kind()==std::io::ErrorKind::NotFound=>{},Err(e)=>return Err(e.into())}}
    for name in FOLDERS{match fs::create_dir(base.join(name)){Ok(())=>{},Err(e) if e.kind()==std::io::ErrorKind::AlreadyExists=>{},Err(e)=>return Err(e.into())}inside(base,name)?;}
    Ok(())
}
fn path_text(p:&Path)->Result<String>{Ok(p.to_str().ok_or("Non-Unicode path is not supported")?.to_owned())}
impl Library {
    pub fn new(db:PathBuf)->Result<Self>{
        fs::create_dir_all(db.parent().ok_or("Invalid database location")?)?;
        let s=Self{db,writes:std::sync::Arc::new(std::sync::Mutex::new(()))};let c=s.connect()?;
        c.execute_batch("CREATE TABLE IF NOT EXISTS roots(id INTEGER PRIMARY KEY,path TEXT UNIQUE NOT NULL,mode TEXT NOT NULL CHECK(mode IN ('managed','referenced')));
        CREATE TABLE IF NOT EXISTS items(id INTEGER PRIMARY KEY,root_id INTEGER NOT NULL REFERENCES roots(id),relative TEXT NOT NULL,kind TEXT NOT NULL,bytes INTEGER NOT NULL,mtime INTEGER NOT NULL,available INTEGER NOT NULL DEFAULT 1,favorite INTEGER NOT NULL DEFAULT 0,collection TEXT NOT NULL DEFAULT '',note TEXT NOT NULL DEFAULT '',position REAL NOT NULL DEFAULT 0, UNIQUE(root_id,relative)); PRAGMA user_version=1;")?;
        Ok(s)
    }
    fn connect(&self)->Result<Connection>{let c=Connection::open(&self.db)?;c.busy_timeout(std::time::Duration::from_secs(10))?;c.execute_batch("PRAGMA foreign_keys=ON;")?;Ok(c)}
    pub fn add_root(&self,p:&Path,mode:&str)->Result<i64>{
        let _lock=self.writes.lock().map_err(|_|"Library busy")?;
        if !["managed","referenced"].contains(&mode){return Err("Invalid storage mode".into());}
        let base=root_path(p)?;let path=path_text(&base)?;let c=self.connect()?;
        let existing:Option<(i64,String)>=c.query_row("SELECT id,mode FROM roots WHERE path=?1",[&path],|r|Ok((r.get(0)?,r.get(1)?))).optional()?;
        if let Some((id,old))=existing {if old!=mode{return Err("Folder already registered in a different mode".into());}return Ok(id);}
        if mode=="managed"{initialize(&base)?;}
        c.execute("INSERT INTO roots(path,mode) VALUES(?1,?2)",params![path,mode])?;
        Ok(c.last_insert_rowid())
    }
    pub fn roots(&self)->Result<Vec<Root>>{
        let c=self.connect()?;let mut stmt=c.prepare("SELECT id,path,mode FROM roots ORDER BY id")?;
        let rows=stmt.query_map([],|r|{let path:String=r.get(1)?;Ok(Root{id:r.get(0)?,online:root_path(Path::new(&path)).ok().is_some_and(|p|p==Path::new(&path)),path,mode:r.get(2)?})})?;
        Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
    }
    fn get_root(&self,id:i64)->Result<(PathBuf,String)>{
        let c=self.connect()?;let (path,mode):(String,String)=c.query_row("SELECT path,mode FROM roots WHERE id=?1",[id],|r|Ok((r.get(0)?,r.get(1)?)))?;
        let stored=PathBuf::from(path);let base=root_path(&stored)?;if base!=stored{return Err("Library path changed; no access granted".into());}Ok((base,mode))
    }
    pub fn scan(&self,id:i64)->Result<usize>{
        let _lock=self.writes.lock().map_err(|_|"Library busy")?;
        let (base,_)=self.get_root(id)?;let mut dirs=vec![base.clone()];let mut records=Vec::new();let mut visited=0;
        while let Some(dir)=dirs.pop(){
            for entry in fs::read_dir(dir)?{
                let entry=entry?;visited+=1;if visited>MAX_ITEMS{return Err("Scan limit reached; previous index preserved".into());}
                if entry.file_name()==".lisbook"{continue;}
                let p=entry.path();let m=fs::symlink_metadata(&p)?;if linked(&m){continue;}
                let rel=path_text(p.strip_prefix(&base)?)?.replace('\\',"/");inside(&base,&rel)?;
                if m.is_dir(){dirs.push(p);}else if m.is_file(){if let Some((k,_))=kind(&p){records.push((rel,k,m.len() as i64,modified(&m)));}}
            }
        }
        // No database mutation until a complete successful scan.
        let mut c=self.connect()?;let tx=c.transaction()?;
        tx.execute_batch("CREATE TEMP TABLE scanned_paths(relative TEXT PRIMARY KEY);")?;
        for (rel,k,bytes,mtime) in &records {
            tx.execute("INSERT INTO scanned_paths VALUES(?1)",[rel])?;
            tx.execute("INSERT INTO items(root_id,relative,kind,bytes,mtime) VALUES(?1,?2,?3,?4,?5) ON CONFLICT(root_id,relative) DO UPDATE SET kind=excluded.kind,bytes=excluded.bytes,mtime=excluded.mtime,available=1 WHERE items.available=0 OR items.kind<>excluded.kind OR items.bytes<>excluded.bytes OR items.mtime<>excluded.mtime",params![id,rel,k,bytes,mtime])?;
        }
        tx.execute("UPDATE items SET available=0 WHERE root_id=?1 AND available=1 AND NOT EXISTS(SELECT 1 FROM scanned_paths WHERE relative=items.relative)",[id])?;
        tx.commit()?;Ok(records.len())
    }
    /// Copy a single explicitly selected file into the managed Inbox.
    /// Stage, verify by streaming digest, then publish with no-overwrite hard link.
    /// FAT/exFAT or other unsupported filesystems fail safely, preserving the source.
    pub fn import_file(&self,id:i64,source:&Path)->Result<String>{
        let _lock=self.writes.lock().map_err(|_|"Library busy")?;
        let (base,mode)=self.get_root(id)?;
        if mode!="managed"{return Err("Import requires a managed library".into());}
        let inbox=inside(&base,"Inbox")?;
        let m=fs::symlink_metadata(source)?;
        if !m.is_file()||linked(&m)||kind(source).is_none(){return Err("Choose a supported regular media file".into());}
        let name=source.file_name().ok_or("Invalid filename")?;
        let destination=inbox.join(name);
        if destination.exists(){return Err("A file with this name already exists in Inbox".into());}
        let stage=inside(&base,".lisbook")?.join(format!("import-{}-{}.part",std::process::id(),std::time::SystemTime::now().duration_since(UNIX_EPOCH)?.as_nanos()));
        let mut output=fs::OpenOptions::new().write(true).create_new(true).open(&stage)?;
        let result=(||->Result<String>{
            let mut input=fs::File::open(source)?;let mut buf=vec![0u8;1024*1024];let mut hash=Sha256::new();let mut copied=0u64;
            loop{let n=input.read(&mut buf)?;if n==0{break;}output.write_all(&buf[..n])?;hash.update(&buf[..n]);copied+=n as u64;}
            output.sync_all()?;let after=input.metadata()?;
            if copied!=m.len()||after.len()!=m.len()||modified(&after)!=modified(&m){return Err("Source changed during import".into());}
            let mut verify=fs::File::open(&stage)?;let mut verified=Sha256::new();
            loop{let n=verify.read(&mut buf)?;if n==0{break;}verified.update(&buf[..n]);}
            if hash.finalize()!=verified.finalize(){return Err("Copy checksum mismatch".into());}
            fs::hard_link(&stage,&destination)?;
            path_text(Path::new(name))
        })();
        drop(output);let _=fs::remove_file(&stage);result
    }
    pub fn document_path(&self,id:i64)->Result<PathBuf>{
        let c=self.connect()?;let (root,rel):(i64,String)=c.query_row("SELECT root_id,relative FROM items WHERE id=?1 AND available=1 AND kind IN ('pdf','epub')",[id],|r|Ok((r.get(0)?,r.get(1)?)))?;
        let (base,_)=self.get_root(root)?;let p=inside(&base,&rel)?;
        if !p.is_file()||!matches!(kind(&p),Some(("pdf"|"epub",_))){return Err("Document unavailable".into());}
        Ok(p)
    }
    pub fn items(&self)->Result<Vec<Item>>{
        let c=self.connect()?;let mut stmt=c.prepare("SELECT id,root_id,relative,kind,bytes,available,favorite,collection,note,position FROM items ORDER BY relative COLLATE NOCASE")?;
        let rows=stmt.query_map([],|r|Ok(Item{id:r.get(0)?,root_id:r.get(1)?,relative:r.get(2)?,kind:r.get(3)?,bytes:r.get(4)?,available:r.get(5)?,favorite:r.get(6)?,collection:r.get(7)?,note:r.get(8)?,position:r.get(9)?}))?;
        Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
    }
    pub fn annotate(&self,id:i64,favorite:bool,collection:&str,note:&str)->Result<()>{
        if collection.chars().count()>80||note.chars().count()>8000{return Err("Metadata too long".into());}
        if self.connect()?.execute("UPDATE items SET favorite=?2,collection=?3,note=?4 WHERE id=?1",params![id,favorite,collection,note])?!=1{return Err("Unknown item".into());}Ok(())
    }
    pub fn progress(&self,id:i64,position:f64)->Result<()>{
        if !position.is_finite()||!(0.0..=1e9).contains(&position){return Err("Invalid position".into());}
        if self.connect()?.execute("UPDATE items SET position=?2 WHERE id=?1 AND kind IN ('audio','video')",params![id,position])?!=1{return Err("Unknown media".into());}Ok(())
    }
    fn resolved_media(&self,id:i64)->Result<(fs::File,&'static str)>{
        let c=self.connect()?;let (root,rel):(i64,String)=c.query_row("SELECT root_id,relative FROM items WHERE id=?1 AND available=1",[id],|r|Ok((r.get(0)?,r.get(1)?)))?;
        let (base,_)=self.get_root(root)?;let p=inside(&base,&rel)?;
        let (k,mime)=kind(&p).ok_or("Unsupported file")?;if !["audio","video"].contains(&k){return Err("Not playable media".into());}
        let file=fs::File::open(p)?;if !file.metadata()?.is_file(){return Err("Not a regular file".into());}Ok((file,mime))
    }
    pub fn media(&self,id:i64,range:Option<&str>,head:bool)->Result<Media>{
        let (mut file,mime)=self.resolved_media(id)?;let total=file.metadata()?.len();
        let (start,end,partial)=bounds(total,range)?;
        if head{return Ok(Media{data:vec![],mime,total,start,end,partial});}
        file.seek(SeekFrom::Start(start))?;let mut data=Vec::with_capacity((end-start+1) as usize);
        file.take(end-start+1).read_to_end(&mut data)?;
        if data.len() as u64!=end-start+1{return Err("File changed during read".into());}
        Ok(Media{data,mime,total,start,end,partial})
    }
    pub fn export(&self,p:&Path)->Result<usize>{
        let c=self.connect()?;let mut stmt=c.prepare("SELECT roots.path,items.relative,favorite,collection,note,position FROM items JOIN roots ON roots.id=items.root_id WHERE favorite=1 OR collection<>'' OR note<>'' OR position<>0")?;
        let rows=stmt.query_map([],|r|Ok(Annotation{root:r.get(0)?,relative:r.get(1)?,favorite:r.get(2)?,collection:r.get(3)?,note:r.get(4)?,position:r.get(5)?}))?;
        let items=rows.collect::<rusqlite::Result<Vec<_>>>()?;let count=items.len();
        let sha256=digest_hex(&serde_json::to_vec(&items)?);
        let bytes=serde_json::to_vec_pretty(&Backup{version:2,sha256,items})?;
        if bytes.len() as u64>MAX_BACKUP{return Err("Backup exceeds size limit".into());}
        let mut file=fs::OpenOptions::new().write(true).create_new(true).open(p)?;
        file.write_all(&bytes)?;file.sync_all()?;Ok(count)
    }
    pub fn restore(&self,p:&Path)->Result<usize>{
        let mut bytes=Vec::new();fs::File::open(p)?.take(MAX_BACKUP+1).read_to_end(&mut bytes)?;
        if bytes.len() as u64>MAX_BACKUP{return Err("Backup exceeds size limit".into());}
        let backup:Backup=serde_json::from_slice(&bytes)?;if backup.version!=2||backup.sha256!=digest_hex(&serde_json::to_vec(&backup.items)?){return Err("Unsupported or damaged backup".into());}
        let mut c=self.connect()?;let tx=c.transaction()?;let mut count=0;
        for a in backup.items{
            if a.collection.chars().count()>80||a.note.chars().count()>8000||!a.position.is_finite()||!(0.0..=1e9).contains(&a.position){return Err("Invalid backup metadata".into());}
            // Match already registered/indexed records only. Never authorize new roots or write media.
            count+=tx.execute("UPDATE items SET favorite=?3,collection=?4,note=?5,position=?6 WHERE root_id=(SELECT id FROM roots WHERE path=?1) AND relative=?2",params![a.root,a.relative,a.favorite,a.collection,a.note,a.position])?;
        }
        tx.commit()?;Ok(count)
    }
}
pub struct Media {pub data:Vec<u8>,pub mime:&'static str,pub total:u64,pub start:u64,pub end:u64,pub partial:bool}
fn bounds(total:u64,range:Option<&str>)->Result<(u64,u64,bool)>{
    const CHUNK:u64=2*1024*1024;
    if total==0{return Err("Empty file".into());}
    let (start,end)=match range {
        Some(r)=>{let (a,b)=r.strip_prefix("bytes=").ok_or("Invalid range")?.split_once('-').ok_or("Invalid range")?;
            if a.is_empty(){let n:u64=b.parse()?;if n==0{return Err("Invalid suffix".into());}(total.saturating_sub(n),total-1)}
            else{let start:u64=a.parse()?;let end=if b.is_empty(){total-1}else{b.parse::<u64>()?.min(total-1)};(start,end)}},
        None=>(0,total-1)
    };
    if start>=total||end<start{return Err("Range unavailable".into());}
    let end=end.min(start.saturating_add(CHUNK-1));Ok((start,end,range.is_some()||end!=total-1))
}
#[cfg(test)]
mod tests{
    use super::*;
    #[test]fn range_is_bounded(){assert_eq!(bounds(5_000_000,Some("bytes=100-")).unwrap(),(100,2_097_251,true));assert_eq!(bounds(10,Some("bytes=-3")).unwrap(),(7,9,true));assert!(bounds(10,Some("bytes=10-")).is_err());assert!(bounds(10,Some("bytes=0-1,4-5")).is_err());}
    #[test]fn index_metadata_restore(){
        let temp=std::env::temp_dir().join(format!("lisbook-test-{}-{}",std::process::id(),std::time::SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos()));
        fs::create_dir(&temp).unwrap();let base=temp.join("library");fs::create_dir(&base).unwrap();
        let lib=Library::new(temp.join("index.db")).unwrap();let id=lib.add_root(&base,"managed").unwrap();
        assert_eq!(lib.add_root(&base,"managed").unwrap(),id);
        let p=base.join("Audiobooks/Chapter 1.wav");fs::write(&p,b"fixture").unwrap();
        assert_eq!(lib.scan(id).unwrap(),1);let item=lib.items().unwrap().remove(0);
        lib.annotate(item.id,true,"Science","note").unwrap();lib.progress(item.id,12.0).unwrap();
        let backup=temp.join("backup.json");assert_eq!(lib.export(&backup).unwrap(),1);assert!(lib.export(&backup).is_err());
        lib.annotate(item.id,false,"","").unwrap();assert_eq!(lib.restore(&backup).unwrap(),1);
        assert!(lib.items().unwrap()[0].favorite);assert_eq!(lib.media(item.id,Some("bytes=0-2"),false).unwrap().data,b"fix");
        fs::remove_file(p).unwrap();lib.scan(id).unwrap();assert!(!lib.items().unwrap()[0].available);
        assert!(lib.items().unwrap()[0].favorite);assert!(lib.media(item.id,None,false).is_err());
        let source=temp.join("import.pdf");fs::write(&source,b"synthetic").unwrap();assert_eq!(lib.import_file(id,&source).unwrap(),"import.pdf");assert!(lib.import_file(id,&source).is_err());assert_eq!(fs::read(&source).unwrap(),b"synthetic");assert_eq!(fs::read(base.join("Inbox/import.pdf")).unwrap(),b"synthetic");lib.scan(id).unwrap();let doc=lib.items().unwrap().into_iter().find(|i|i.kind=="pdf").unwrap();assert!(lib.document_path(doc.id).unwrap().ends_with("Inbox/import.pdf"));
        fs::remove_dir_all(temp).unwrap();
    }
}
