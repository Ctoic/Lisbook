"""Validate stable version parity and produce checksums for native release assets."""
import hashlib,json,os,re,sys,tomllib
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
VERSION=os.environ["RELEASE_VERSION"]
if not re.fullmatch(r"(0|[1-9][0-9]{0,4})\.(0|[1-9][0-9]{0,4})\.(0|[1-9][0-9]{0,4})",VERSION) or any(int(x)>65535 for x in VERSION.split(".")):
    raise SystemExit("Expected stable version compatible with Windows metadata")
def read(p):return (ROOT/p).read_text(encoding="utf-8")
assert json.loads(read("desktop/src-tauri/tauri.conf.json"))["version"]==VERSION
assert json.loads(read("desktop/package.json"))["version"]==VERSION
assert json.loads(read("desktop/package-lock.json"))["packages"][""]["version"]==VERSION
assert tomllib.loads(read("desktop/src-tauri/Cargo.toml"))["package"]["version"]==VERSION
assert next(p for p in tomllib.loads(read("desktop/src-tauri/Cargo.lock"))["package"] if p["name"]=="lisbook")["version"]==VERSION
assert f"versionName '{VERSION}'" in read("mobile/app/build.gradle")
assert int(re.search(r"versionCode (\d+)",read("mobile/app/build.gradle")).group(1))>34
nsi=read("desktop/installer/lisbook.nsi")
assert f'OutFile "Lisbook-{VERSION}-x64-setup.exe"' in nsi
assert f'VIAddVersionKey "FileVersion" "{VERSION}"' in nsi
assert f'VIProductVersion "{VERSION}.0"' in nsi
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
print("Stable release metadata verified")
