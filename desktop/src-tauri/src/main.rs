#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
mod library;
mod commands;
mod reader;
mod online;
use tauri::{WebviewUrl, WebviewWindowBuilder, Manager};
use tauri::http::{Request,Response,StatusCode};
fn media_response(lib:&library::Library,request:Request<Vec<u8>>)->Response<Vec<u8>>{
    let failure=||Response::builder().status(StatusCode::NOT_FOUND).body(Vec::new()).unwrap();
    if request.method()!=tauri::http::Method::GET && request.method()!=tauri::http::Method::HEAD{return failure();}
    let Ok(id)=request.uri().path().trim_start_matches('/').parse::<i64>()else{return failure();};
    if id<=0{return failure();}
    let range=request.headers().get("range").and_then(|r|r.to_str().ok());
    let head=request.method()==tauri::http::Method::HEAD;
    match lib.media(id,range,head){
        Ok(m)=>{
            let mut response=Response::builder().status(if m.partial{206}else{200}).header("Content-Type",m.mime).header("Accept-Ranges","bytes").header("Content-Length",m.end-m.start+1).header("Cache-Control","no-store").header("X-Content-Type-Options","nosniff");
            if m.partial{response=response.header("Content-Range",format!("bytes {}-{}/{}",m.start,m.end,m.total));}
            response.body(m.data).unwrap_or_else(|_|failure())
        },Err(_)=>failure()
    }
}

/// Only the bundled application origin is allowed to navigate.
fn allowed_navigation(url: &tauri::Url) -> bool {
    url.port().is_none()
        && url.username().is_empty()
        && url.password().is_none()
        && matches!(
            (url.scheme(), url.host_str()),
            ("tauri", Some("localhost")) | ("http" | "https", Some("tauri.localhost"))
        )
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![commands::choose_root,commands::library_roots,commands::library_scan,commands::library_items,commands::save_annotation,commands::save_progress,commands::export_metadata,commands::restore_metadata,commands::import_media,commands::open_document,commands::read_pdf,commands::epub_count,commands::epub_chapter,commands::online_catalogue,commands::online_chapter,commands::read_epub,commands::check_updates,commands::installed_version,commands::open_releases,commands::install_update])
        .register_uri_scheme_protocol("lisbook-media",|ctx,request|{
            if ctx.webview_label()!="main"{return Response::builder().status(403).body(Vec::new()).unwrap();}
            media_response(ctx.app_handle().state::<library::Library>().inner(),request)
        })
        .setup(|app| {
            #[cfg(feature="native-smoke")]
            let smoke={
                if std::env::var("GITHUB_ACTIONS").as_deref()!=Ok("true"){return Err("Smoke build is CI-only".into());}
                let root=std::path::PathBuf::from(std::env::var("LISBOOK_SMOKE_ROOT")?);
                let report=std::path::PathBuf::from(std::env::var("LISBOOK_SMOKE_REPORT")?);
                (root,report)
            };
            #[cfg(not(feature="native-smoke"))]
            let db=app.path().app_data_dir()?.join("library.sqlite3");
            #[cfg(feature="native-smoke")]
            let db=smoke.1.with_extension("sqlite3");
            let library=library::Library::new(db)?;
            #[cfg(feature="native-smoke")]
            {let id=library.add_root(&smoke.0,"referenced")?;library.scan(id)?;}
            library.start_background();
            app.manage(library);
            #[cfg(not(feature="native-smoke"))]
            let entry="index.html";
            #[cfg(feature="native-smoke")]
            let entry="workspace.html";
            let builder=WebviewWindowBuilder::new(app, "main", WebviewUrl::App(entry.into()))
                .title("Lisbook")
                .inner_size(1280.0, 800.0)
                .min_inner_size(320.0, 480.0)
                .on_navigation(allowed_navigation);
            #[cfg(feature="native-smoke")]
            let builder=builder.additional_browser_args("--autoplay-policy=no-user-gesture-required")
                .initialization_script(include_str!("native_smoke.js"))
                .on_document_title_changed(move |_window,title|{
                    if title.starts_with("LISBOOK_SMOKE_PASS:")||title.starts_with("LISBOOK_SMOKE_FAIL:"){
                        let _=std::fs::write(&smoke.1,title);
                    }
                });
            builder.build()?;
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("Lisbook desktop could not start");
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn allow_only_bundled_origin() {
        for url in ["tauri://localhost/index.html", "http://tauri.localhost/player.html", "https://tauri.localhost/explore.html"] {
            assert!(allowed_navigation(&tauri::Url::parse(url).unwrap()), "{url}");
        }
        for url in ["https://example.org", "http://localhost:8000", "https://tauri.localhost.example.org", "https://tauri.localhost:9000", "file:///C:/secret.txt", "https://user@tauri.localhost", "javascript:alert(1)"] {
            assert!(!allowed_navigation(&tauri::Url::parse(url).unwrap()), "{url}");
        }
    }
}
