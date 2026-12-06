"""Validate stable version parity and produce checksums for native release assets."""
import hashlib,json,os,re,sys,tomllib
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
from release_manifest import release_channel
VERSION=os.environ["RELEASE_VERSION"]
CHANNEL=os.environ.get("RELEASE_CHANNEL","stable")
if release_channel(VERSION)!=CHANNEL:
    raise SystemExit("Release version and channel disagree")
base,_,rc=VERSION.partition("-rc.")
if any(int(x)>65535 for x in base.split(".")) or (rc and int(rc)>65535):
    raise SystemExit("Version not compatible with Windows metadata")
def read(p):return (ROOT/p).read_text(encoding="utf-8")
assert json.loads(read("desktop/src-tauri/tauri.conf.json"))["version"]==VERSION
assert json.loads(read("desktop/package.json"))["version"]==VERSION
assert json.loads(read("desktop/package-lock.json"))["packages"][""]["version"]==VERSION
assert tomllib.loads(read("desktop/src-tauri/Cargo.toml"))["package"]["version"]==VERSION
assert next(p for p in tomllib.loads(read("desktop/src-tauri/Cargo.lock"))["package"] if p["name"]=="lisbook")["version"]==VERSION
assert f"versionName '{VERSION}'" in read("mobile/app/build.gradle")
code=int(re.search(r"versionCode (\d+)",read("mobile/app/build.gradle")).group(1))
if CHANNEL=="stable":
    assert code>37
else:
    assert code>=34 and code>=int(rc)
nsi=read("desktop/installer/lisbook.nsi")
assert f'OutFile "Lisbook-{VERSION}-x64-setup.exe"' in nsi
assert f'VIAddVersionKey "FileVersion" "{VERSION}"' in nsi
assert f'VIProductVersion "{base}.{rc or "0"}"' in nsi
assert f"Lisbook-{VERSION}-x64-setup.exe" in read(".github/workflows/desktop.yml")
assert f"Lisbook-{VERSION}-" in read(".github/workflows/web-mobile.yml")
if len(sys.argv)>1:
    d=Path(sys.argv[1])
    rows=[]
    for name in ["Lisbook-android.apk","Lisbook-windows-x64-setup.exe"]:
        p=d/name
        assert p.is_file() and 0<p.stat().st_size<=200*1024*1024,name
        with p.open("rb") as stream:digest=hashlib.file_digest(stream,"sha256").hexdigest()
        rows.append(f"{digest}  {name}")
    (d/"SHA256SUMS.txt").write_text("\n".join(rows)+"\n",encoding="utf-8")
print(f"{CHANNEL} release metadata verified")
