//! Local interop-test harness only; never ship as a privileged executable.
use std::{env,fs,path::Path};
fn run()->lisbook_tuf_verifier::Result<()> {
    let args:Vec<String>=env::args().collect();
    if args.len()!=7{return Err("Usage: verifier ROOT METADATA STATE ASSET LENGTH SHA256".into())}
    let root_path=Path::new(&args[1]);
    if fs::metadata(root_path)?.len()>1024*1024{return Err("Root too large".into())}
    let root=fs::read(root_path)?;
    if args[6].len()!=64||!args[6].bytes().all(|b|b.is_ascii_hexdigit()){return Err("Invalid hash".into())}
    let mut digest=[0u8;32];
    for (i,b) in digest.iter_mut().enumerate(){*b=u8::from_str_radix(&args[6][2*i..2*i+2],16)?;}
    let runtime=tokio::runtime::Builder::new_current_thread().enable_all().build()?;
    runtime.block_on(lisbook_tuf_verifier::authorize(&root,Path::new(&args[2]),Path::new(&args[3]),&args[4],args[5].parse()?,&digest))
}
fn main(){match run(){Ok(())=>println!("TUF target authorized"),Err(e)=>{eprintln!("TUF refused: {e}");std::process::exit(1);}}}
