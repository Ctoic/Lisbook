//! Bounded, read-only document access. EPUB is rendered as plain text, never HTML.
use serde::Serialize;
use std::{collections::HashMap,fs::File,io::{Read,Seek},path::Path};
use zip::ZipArchive;
type Result<T>=std::result::Result<T,Box<dyn std::error::Error>>;
const MAX_PDF:u64=32*1024*1024;
const MAX_EPUB:u64=64*1024*1024;
const MAX_XML:u64=4*1024*1024;
const MAX_CHAPTERS:usize=1000;
#[derive(Serialize)]
pub struct Chapter{pub title:String,pub text:String}
fn xml(s:&str)->Result<roxmltree::Document<'_>>{
    // Accept standard XHTML/NCX declarations only by removing them from
    // the prologue. The actual parser always has DTD processing disabled.
    let mut s=s.trim_start_matches('\u{feff}').trim_start();
    let mut rest=s;
    if rest.starts_with("<?xml "){if let Some(end)=rest.find("?>"){rest=rest[end+2..].trim_start();}}
    if rest.starts_with("<!DOCTYPE"){
        if let Some(end)=rest.find('>'){
            let decl=rest[..=end].replace('\'',"\"").split_whitespace().collect::<Vec<_>>().join(" ");
            let known=[
                "<!DOCTYPE html>",
                r#"<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Strict//EN" "http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd">"#,
                r#"<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Transitional//EN" "http://www.w3.org/TR/xhtml1/DTD/xhtml1-transitional.dtd">"#,
                r#"<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Frameset//EN" "http://www.w3.org/TR/xhtml1/DTD/xhtml1-frameset.dtd">"#,
                r#"<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">"#,
                r#"<!DOCTYPE ncx PUBLIC "-//NISO//DTD ncx 2005-1//EN" "http://www.daisy.org/z3986/2005/ncx-2005-1.dtd">"#,
            ];
            if known.contains(&decl.as_str()){s=rest[end+1..].trim_start();}
        }
    }
    if s.contains("<!DOCTYPE")||s.contains("<!ENTITY"){return Err("Unsupported XML declaration".into());}
    Ok(roxmltree::Document::parse_with_options(s,roxmltree::ParsingOptions{allow_dtd:false,nodes_limit:200_000,..Default::default()})?)
}
fn normalize(base:&str,href:&str)->Result<String>{
    let href=href.split('#').next().unwrap_or("");
    if href.is_empty()||href.starts_with('/')||href.contains('\\')||href.contains(':')||href.contains('?')||href.contains('%')||href.contains('\0'){return Err("Unsupported EPUB internal reference".into());}
    let mut parts:Vec<&str>=base.split('/').filter(|s|!s.is_empty()).collect();
    for part in href.split('/'){match part{""|"."=>{},".."=>{parts.pop().ok_or("Reference escapes archive")?;},_=>parts.push(part)}}
    if parts.is_empty(){return Err("Empty archive reference".into());}Ok(parts.join("/"))
}
fn read_entry<R:Read+Seek>(z:&mut ZipArchive<R>,name:&str)->Result<String>{
    let mut entry=z.by_name(name)?;
    if entry.is_dir()||entry.size()>MAX_XML{return Err("EPUB entry exceeds reader limit".into());}
    let mut bytes=Vec::new();entry.by_ref().take(MAX_XML+1).read_to_end(&mut bytes)?;
    if bytes.len() as u64>MAX_XML||bytes.len() as u64!=entry.size(){return Err("Invalid EPUB entry size".into());}
    Ok(String::from_utf8(bytes)?)
}
fn archive(path:&Path)->Result<ZipArchive<File>>{
    let f=File::open(path)?;if f.metadata()?.len()>MAX_EPUB{return Err("EPUB exceeds integrated reader size limit".into());}
    let z=ZipArchive::new(f)?;if z.len()>10_000{return Err("EPUB contains too many entries".into());}Ok(z)
}
fn spine<R:Read+Seek>(z:&mut ZipArchive<R>)->Result<Vec<String>>{
    let container=read_entry(z,"META-INF/container.xml")?;let c=xml(&container)?;
    let opf=c.descendants().find(|n|n.has_tag_name("rootfile")).and_then(|n|n.attribute("full-path")).ok_or("Missing EPUB package")?;
    let opf=normalize("",opf)?;
    let dir=opf.rsplit_once('/').map(|(d,_)|d).unwrap_or("");
    let package=read_entry(z,&opf)?;let d=xml(&package)?;
    let mut manifest=HashMap::new();
    for n in d.descendants().filter(|n|n.has_tag_name("item")){
        if let (Some(id),Some(href),Some(mt))=(n.attribute("id"),n.attribute("href"),n.attribute("media-type")){
            if mt=="application/xhtml+xml"||mt=="text/html"{manifest.insert(id,href);}
        }
    }
    let mut paths=Vec::new();
    for n in d.descendants().filter(|n|n.has_tag_name("itemref")){
        if n.attribute("linear")==Some("no"){continue;}
        if let Some(href)=n.attribute("idref").and_then(|id|manifest.get(id)){
            paths.push(normalize(dir,href)?);
            if paths.len()>MAX_CHAPTERS{return Err("Too many EPUB chapters".into());}
        }
    }
    if paths.is_empty(){return Err("No supported text chapters".into());}Ok(paths)
}
pub fn pdf(path:&Path)->Result<Vec<u8>>{
    let mut file=File::open(path)?;if file.metadata()?.len()>MAX_PDF{return Err("PDF exceeds 32 MiB; use the default viewer".into());}
    let mut bytes=Vec::new();file.by_ref().take(MAX_PDF+1).read_to_end(&mut bytes)?;
    if bytes.len() as u64>MAX_PDF||!bytes.starts_with(b"%PDF-"){return Err("Invalid or oversized PDF".into());}Ok(bytes)
}
pub fn epub_bytes(path:&Path)->Result<Vec<u8>>{
    let _checked=archive(path)?;let mut file=File::open(path)?;let mut bytes=Vec::new();file.by_ref().take(MAX_EPUB+1).read_to_end(&mut bytes)?;
    if bytes.len() as u64>MAX_EPUB{return Err("EPUB exceeds limit".into());}Ok(bytes)
}
pub fn count(path:&Path)->Result<usize>{let mut z=archive(path)?;Ok(spine(&mut z)?.len())}
pub fn chapter(path:&Path,index:usize)->Result<Chapter>{
    let mut z=archive(path)?;let chapters=spine(&mut z)?;let name=chapters.get(index).ok_or("Unknown EPUB chapter")?;
    let content=read_entry(&mut z,name)?;let d=xml(&content)?;
    let body=d.descendants().find(|n|n.has_tag_name("body")).ok_or("Missing chapter body")?;
    let title=body.descendants().find(|n|n.has_tag_name("h1")||n.has_tag_name("h2")).and_then(|n|n.text()).unwrap_or(name).chars().take(200).collect();
    let mut text=String::new();
    let blocks=["p","div","section","article","h1","h2","h3","h4","h5","h6","li","blockquote","pre","tr","dt","dd"];
    let mut stack=vec![(body,true)];
    while let Some((node,enter))=stack.pop(){
        if ["script","style","svg","math","iframe","object","head","noscript"].contains(&node.tag_name().name()){continue;}
        if enter&&node.is_element(){stack.push((node,false));for child in node.children().rev(){stack.push((child,true));}}
        if node.is_element()&&blocks.contains(&node.tag_name().name()){text.push_str("\n\n");}
        else if enter&&node.has_tag_name("br"){text.push('\n');}
        else if enter&&node.is_text(){if let Some(t)=node.text(){let mut space=false;for ch in t.chars(){if ch.is_whitespace(){if !space{text.push(' ');space=true;}}else{text.push(ch);space=false;}}}}
        if text.len()>MAX_XML as usize{return Err("Chapter exceeds text limit".into());}
    }
    let mut formatted=String::new();let mut breaks=0usize;
    for line in text.lines(){let s=line.trim();if s.is_empty(){breaks+=1;continue;}if !formatted.is_empty(){formatted.push('\n');if breaks>0{formatted.push('\n');}}formatted.push_str(s);breaks=0;}
    let text=formatted;
    Ok(Chapter{title,text})
}
#[cfg(test)]
mod tests{
    use super::*;
    #[test]fn path_containment(){assert_eq!(normalize("OEBPS/text","../chapter.xhtml").unwrap(),"OEBPS/chapter.xhtml");assert!(normalize("","../escape").is_err());assert!(normalize("","%2e%2e/chapter.xhtml").is_err());assert!(normalize("","https://example.org/a").is_err());}
    #[test]fn standard_xhtml_doctype(){
        let doc=xml(r#"<?xml version="1.0"?><!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd"><html><body><p>Read offline.</p></body></html>"#).unwrap();
        assert_eq!(doc.descendants().find(|n|n.has_tag_name("p")).unwrap().text(),Some("Read offline."));
        assert!(xml("<!DOCTYPE html SYSTEM 'https://example.org/external.dtd'><html/>").is_err());
        assert!(xml("<!DOCTYPE html [<!ENTITY bomb 'bad'>]><html>&bomb;</html>").is_err());
    }
    #[test]fn rejects_dtd(){assert!(xml("<!DOCTYPE a [<!ENTITY e SYSTEM 'file:///secret'>]><a>&e;</a>").is_err());}
    #[test]fn epub_spine_order(){
        use std::io::{Cursor,Write};
        let mut cursor=Cursor::new(Vec::new());
        {
            let mut z=zip::ZipWriter::new(&mut cursor);
            let opts=zip::write::SimpleFileOptions::default().compression_method(zip::CompressionMethod::Stored);
            for (name,data) in [("META-INF/container.xml","<container><rootfiles><rootfile full-path='OPS/book.opf'/></rootfiles></container>"),("OPS/book.opf","<package><manifest><item id='a' href='a.xhtml' media-type='application/xhtml+xml'/><item id='b' href='b.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='b'/><itemref idref='a'/></spine></package>")]{
                z.start_file(name,opts).unwrap();z.write_all(data.as_bytes()).unwrap();
            }z.finish().unwrap();
        }
        cursor.set_position(0);let mut z=ZipArchive::new(cursor).unwrap();assert_eq!(spine(&mut z).unwrap(),vec!["OPS/b.xhtml","OPS/a.xhtml"]);
    }
}
