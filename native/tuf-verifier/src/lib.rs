//! Experimental shared native verification core. Uses the maintained tough
//! implementation rather than a local implementation of TUF signature rules.
//! The host must supply its embedded trusted root, private persistent state,
//! and a bounded staging directory populated by its fixed-origin transport.
use std::{path::Path, fs};
use tough::{RepositoryLoader, FilesystemTransport};
use url::Url;

pub type Result<T> = std::result::Result<T, Box<dyn std::error::Error + Send + Sync>>;
const MAX_TARGET: u64 = 200 * 1024 * 1024;
const MAX_ROOT: usize = 1024 * 1024;
const NAMES: [&str; 7] = [
    "Lisbook-android.apk", "Lisbook-windows-x64-setup.exe",
    "android.sbom.cdx.json", "windows.sbom.cdx.json", "SHA256SUMS.txt",
    "release-manifest.json", "release-manifest.sig",
];

fn file_url(path: &Path) -> Result<Url> {
    Url::from_directory_path(path.canonicalize()?)
        .map_err(|_| "Invalid repository directory".into())
}
fn metadata_dir(path: &Path) -> Result<()> {
    if !path.is_dir() || path.symlink_metadata()?.file_type().is_symlink() {
        return Err("Metadata directory unavailable".into());
    }
    let mut count=0;
    for item in fs::read_dir(path)? {
        let item=item?;
        count+=1;
        let meta=item.file_type()?;
        if count>128 || !meta.is_file() || meta.is_symlink() || item.metadata()?.len()>MAX_ROOT as u64 {
            return Err("Metadata staging limit exceeded".into());
        }
    }
    Ok(())
}

/// Authorize exact identity before downloading a binary. Never accept a
/// trust root obtained from the network. The caller still must hash the actual
/// bytes and verify the independent manifest and platform signing certificate.
/// State must survive process restarts and must not be shared with other apps.
pub async fn authorize(
    embedded_root: &[u8], metadata: &Path, state: &Path,
    asset: &str, length: u64, sha256: &[u8;32],
) -> Result<()> {
    if embedded_root.is_empty() || embedded_root.len()>MAX_ROOT ||
       !NAMES.contains(&asset) || length==0 || length>MAX_TARGET {
        return Err("Invalid pinned root or target identity".into());
    }
    metadata_dir(metadata)?;
    fs::create_dir_all(state)?;
    if state.symlink_metadata()?.file_type().is_symlink() {
        return Err("Trusted state must be private and persistent".into());
    }
    let base=file_url(metadata)?;
    // No network I/O in this core: native host owns all transport policy.
    let repo=RepositoryLoader::new(&embedded_root,base.clone(),base)
        .transport(FilesystemTransport)
        .datastore(state)
        .load().await?;
    let targets=&repo.targets().signed.targets;
    if targets.len()!=NAMES.len() || targets.keys().any(|k|!NAMES.contains(&k.raw())) {
        return Err("Unexpected top-level target inventory".into());
    }
    let target=targets.iter().find(|(name,_)|name.raw()==asset)
        .map(|(_,target)|target).ok_or("Missing authorized target")?;
    if target.length!=length || &target.hashes.sha256[..]!=sha256 {
        return Err("TUF target identity mismatch".into());
    }
    Ok(())
}
