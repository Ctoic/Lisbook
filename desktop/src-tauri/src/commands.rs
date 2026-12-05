use crate::library::{Item,Library,Root};
use tauri::{AppHandle,Manager};
type Cmd<T>=std::result::Result<T,String>;
fn err(e:impl std::fmt::Display)->String{e.to_string()}
async fn work<T:Send+'static>(app:AppHandle,f:impl FnOnce(Library)->Cmd<T>+Send+'static)->Cmd<T>{
    let lib=app.state::<Library>().inner().clone();
    tauri::async_runtime::spawn_blocking(move||f(lib)).await.map_err(err)?
}
#[tauri::command]
pub async fn choose_root(app:AppHandle,mode:String)->Cmd<Option<i64>>{
    if !["managed","referenced"].contains(&mode.as_str()){return Err("Invalid mode".into());}
    work(app,move|lib|{
        let Some(path)=rfd::FileDialog::new().set_title("Choose a Lisbook library folder").pick_folder()else{return Ok(None);};
        lib.add_root(&path,&mode).map(Some).map_err(err)
    }).await
}
#[tauri::command] pub async fn library_roots(app:AppHandle)->Cmd<Vec<Root>>{work(app,|lib|lib.roots().map_err(err)).await}
#[tauri::command] pub async fn library_scan(app:AppHandle,id:i64)->Cmd<usize>{work(app,move|lib|lib.scan(id).map_err(err)).await}
#[tauri::command] pub async fn library_items(app:AppHandle)->Cmd<Vec<Item>>{work(app,|lib|lib.items().map_err(err)).await}
#[tauri::command] pub async fn save_annotation(app:AppHandle,id:i64,favorite:bool,collection:String,note:String)->Cmd<()>{work(app,move|lib|lib.annotate(id,favorite,&collection,&note).map_err(err)).await}
#[tauri::command] pub async fn save_progress(app:AppHandle,id:i64,position:f64)->Cmd<()>{work(app,move|lib|lib.progress(id,position).map_err(err)).await}
#[tauri::command] pub async fn export_metadata(app:AppHandle)->Cmd<Option<usize>>{work(app,|lib|{
    let Some(p)=rfd::FileDialog::new().set_title("Export Lisbook notes and progress").set_file_name("lisbook-metadata.json").add_filter("JSON",&["json"]).save_file()else{return Ok(None);};
    lib.export(&p).map(Some).map_err(err)
}).await}
#[tauri::command] pub async fn restore_metadata(app:AppHandle)->Cmd<Option<usize>>{work(app,|lib|{
    let Some(p)=rfd::FileDialog::new().set_title("Restore metadata for existing indexed files").add_filter("JSON",&["json"]).pick_file()else{return Ok(None);};
    lib.restore(&p).map(Some).map_err(err)
}).await}

#[tauri::command] pub async fn import_media(app:AppHandle,id:i64)->Cmd<Option<String>>{work(app,move|lib|{
    let Some(p)=rfd::FileDialog::new().set_title("Copy media into the managed Inbox").add_filter("Media",&["mp3","wav","m4a","m4b","ogg","flac","aac","opus","mp4","m4v","webm","mkv","pdf","epub"]).pick_file()else{return Ok(None);};
    let name=lib.import_file(id,&p).map_err(err)?;
    Ok(Some(name))
}).await}
#[tauri::command] pub async fn open_document(app:AppHandle,id:i64)->Cmd<()>{work(app,move|lib|{
    let path=lib.document_path(id).map_err(err)?;
    open::that(path).map_err(err)
}).await}

#[tauri::command] pub async fn read_pdf(app:AppHandle,id:i64)->Cmd<tauri::ipc::Response>{work(app,move|lib|{
    let p=lib.document_path(id).map_err(err)?;
    if !p.extension().and_then(|x|x.to_str()).is_some_and(|e|e.eq_ignore_ascii_case("pdf")){return Err("Not a PDF".into());}
    crate::reader::pdf(&p).map(tauri::ipc::Response::new).map_err(err)
}).await}
#[tauri::command] pub async fn epub_count(app:AppHandle,id:i64)->Cmd<usize>{work(app,move|lib|{
    let p=lib.document_path(id).map_err(err)?;
    if !p.extension().and_then(|x|x.to_str()).is_some_and(|e|e.eq_ignore_ascii_case("epub")){return Err("Not an EPUB".into());}
    crate::reader::count(&p).map_err(err)
}).await}
#[tauri::command] pub async fn epub_chapter(app:AppHandle,id:i64,index:usize)->Cmd<crate::reader::Chapter>{work(app,move|lib|{
    let p=lib.document_path(id).map_err(err)?;
    if !p.extension().and_then(|x|x.to_str()).is_some_and(|e|e.eq_ignore_ascii_case("epub")){return Err("Not an EPUB".into());}
    crate::reader::chapter(&p,index).map_err(err)
}).await}

#[tauri::command] pub async fn online_catalogue(field:String,q:String,offset:u32,id:Option<String>)->Cmd<serde_json::Value>{tauri::async_runtime::spawn_blocking(move||crate::online::catalogue(field,q,offset,id)).await.map_err(err)?}
#[tauri::command] pub async fn online_chapter(id:String,number:u32)->Cmd<tauri::ipc::Response>{tauri::async_runtime::spawn_blocking(move||crate::online::chapter(id,number).map(tauri::ipc::Response::new)).await.map_err(err)?}

#[tauri::command] pub async fn read_epub(app:AppHandle,id:i64)->Cmd<tauri::ipc::Response>{work(app,move|lib|{let p=lib.document_path(id).map_err(err)?;if !p.extension().and_then(|x|x.to_str()).is_some_and(|e|e.eq_ignore_ascii_case("epub")){return Err("Not an EPUB".into());}crate::reader::epub_bytes(&p).map(tauri::ipc::Response::new).map_err(err)}).await}

#[tauri::command] pub async fn check_updates(beta:Option<bool>)->Cmd<serde_json::Value>{tauri::async_runtime::spawn_blocking(move||if beta.unwrap_or(false){crate::online::beta_release()}else{crate::online::stable_release()}).await.map_err(err)?}
#[tauri::command] pub fn installed_version()->String{env!("CARGO_PKG_VERSION").into()}
#[tauri::command] pub async fn open_releases()->Cmd<()>{tauri::async_runtime::spawn_blocking(||open::that(crate::online::RELEASE_PAGE).map_err(err)).await.map_err(err)?}

#[tauri::command] pub async fn install_update(app:AppHandle,beta:Option<bool>,expected_tag:String)->Cmd<()>{
 use std::sync::atomic::{AtomicBool,Ordering};
 static INSTALLING:AtomicBool=AtomicBool::new(false);
 if INSTALLING.swap(true,Ordering::AcqRel){return Err("Update already in progress".into())}
 let result=tauri::async_runtime::spawn_blocking(move||crate::online::install_release(beta.unwrap_or(false),&expected_tag)).await.map_err(err).and_then(|r|r);
 if let Err(e)=result{INSTALLING.store(false,Ordering::Release);return Err(e)}
 app.exit(0);Ok(())
}
