"""Sign/verify exact release artifact metadata with an independently provisioned Ed25519 key.
Only the release pipeline uses this verifier today. Never accept a key from release assets.
"""
import argparse, hashlib, json, re, subprocess, tempfile
from pathlib import Path

ASSETS=("Lisbook-android.apk","Lisbook-windows-x64-setup.exe","android.sbom.cdx.json","windows.sbom.cdx.json","SHA256SUMS.txt")
MANIFEST="release-manifest.json"
SIGNATURE="release-manifest.sig"
def run(*args):
    return subprocess.run(["openssl",*map(str,args)],check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE).stdout
def public_der(key):
    der=run("pkey","-pubin","-in",key,"-outform","DER")
    # RFC 8410 SPKI for Ed25519, fixed DER prefix and 32-byte public key.
    if len(der)!=44 or not der.startswith(bytes.fromhex("302a300506032b6570032100")):
        raise ValueError("Expected Ed25519 public key")
    return der
def release_channel(version):
    base=r"(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})"
    if re.fullmatch(base,version):return "stable"
    if re.fullmatch(base+r"-rc\.[1-9][0-9]{0,8}",version):return "beta"
    raise ValueError("Invalid release version")
def payload(directory,version,sha):
    channel=release_channel(version)
    if not re.fullmatch(r"[a-f0-9]{40}",sha):
        raise ValueError("Invalid release identity")
    assets={}
    for name in ASSETS:
        p=directory/name
        if p.is_symlink() or not p.is_file() or not 0<p.stat().st_size<=200*1024*1024:
            raise ValueError("Invalid asset: "+name)
        with p.open("rb") as stream: digest=hashlib.file_digest(stream,"sha256").hexdigest()
        assets[name]={"sha256":digest,"size":p.stat().st_size}
    return (json.dumps({"schema":1,"repository":"YakeDev/Lisbook","channel":channel,"version":version,"source_commit":sha,"assets":assets},sort_keys=True,separators=(",",":"))+"\n").encode()
def verify(directory,version,sha,key):
    public_der(key)
    manifest=directory/MANIFEST;sig=directory/SIGNATURE
    if manifest.stat().st_size>16384 or sig.stat().st_size!=64:
        raise ValueError("Invalid manifest/signature size")
    run("pkeyutl","-verify","-pubin","-inkey",key,"-rawin","-in",manifest,"-sigfile",sig)
    if manifest.read_bytes()!=payload(directory,version,sha):
        raise ValueError("Manifest does not match exact release artifacts")
def sign(directory,version,sha,key,private):
    public=public_der(key)
    if run("pkey","-in",private,"-pubout","-outform","DER")!=public:
        raise ValueError("Signing key does not match trusted public key")
    (directory/MANIFEST).write_bytes(payload(directory,version,sha))
    run("pkeyutl","-sign","-inkey",private,"-rawin","-in",directory/MANIFEST,"-out",directory/SIGNATURE)
    verify(directory,version,sha,key)
def main():
    p=argparse.ArgumentParser();p.add_argument("mode",choices=["sign","verify"]);p.add_argument("directory",type=Path);p.add_argument("version");p.add_argument("sha");p.add_argument("--public-key",required=True,type=Path);p.add_argument("--private-key",type=Path);a=p.parse_args()
    if a.mode=="sign":
        if not a.private_key: p.error("Private key required for signing")
        sign(a.directory,a.version,a.sha,a.public_key,a.private_key)
    else: verify(a.directory,a.version,a.sha,a.public_key)
    print("Ed25519 manifest verified against trusted release key")
if __name__=="__main__":main()
