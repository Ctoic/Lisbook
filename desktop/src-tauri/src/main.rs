#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
use tauri::{WebviewUrl, WebviewWindowBuilder};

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
        .setup(|app| {
            WebviewWindowBuilder::new(app, "main", WebviewUrl::App("index.html".into()))
                .title("Lisbook")
                .inner_size(1280.0, 800.0)
                .min_inner_size(320.0, 480.0)
                .on_navigation(allowed_navigation)
                .build()?;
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
