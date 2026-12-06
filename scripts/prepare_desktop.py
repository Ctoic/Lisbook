"""Build a minimal, deterministic offline desktop frontend from tracked web assets."""
from pathlib import Path
import hashlib
import json
import shutil
import struct
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / "desktop" / "frontend"
ASSETS = (
    "index.html", "explore.html", "player.html", "about.html", "faq.html",
    "contact.html", "profile.html", "scan.html", "gd.html", "pbd.html", "fs.html",
    "adventures.html", "rdpd.html", "pages/login.html", "pages/signup.html",
    "data/books.json", "phase1.css","reader-atomic.css","branding/headphones-v1/lisbook-symbol.svg","i18n-catalogue.js","i18n.js","lisbook-icons.js","lucide-LICENSE.txt","LICENSE", "home.js", "explore.js", "player.js",
    "library.html", "library.js", "library-store.js", "workspace.html", "workspace.js", "offline.js", "reader.html", "reader.js", "web-reader.js", "manifest.webmanifest", "online.html", "online.js",
)

def brand_png(n):
    with tempfile.TemporaryDirectory() as folder:
        target = Path(folder) / "icon.png"
        subprocess.run(["node", str(ROOT / "scripts/brand_icon.cjs"), str(n), str(target)], check=True)
        return target.read_bytes()

def icon():
    dest=ROOT/"desktop"/"src-tauri"/"icons"
    dest.mkdir(parents=True,exist_ok=True)
    sizes=(16,32,48,64,128,256)
    images=[brand_png(n) for n in sizes]
    (dest/"icon.png").write_bytes(images[3])
    offset=6+16*len(sizes)
    entries=[]
    for n,png in zip(sizes,images):
        entries.append(struct.pack("<BBBBHHII",n%256,n%256,0,0,1,32,len(png),offset))
        offset+=len(png)
    (dest/"icon.ico").write_bytes(struct.pack("<HHH",0,1,len(sizes))+b"".join(entries)+b"".join(images))

def prepare():
    # Do not follow or delete an unexpected linked destination.
    if DEST.is_symlink() or (hasattr(DEST, "is_junction") and DEST.is_junction()):
        raise RuntimeError("Unsafe frontend destination")
    if DEST.exists():
        if any(p.is_symlink() or (hasattr(p, "is_junction") and p.is_junction()) for p in DEST.rglob("*")):
            raise RuntimeError("Unexpected linked frontend asset")
        shutil.rmtree(DEST)
    DEST.mkdir(parents=True)
    manifest = {}
    for name in ASSETS:
        src = ROOT / name
        if not src.is_file() or src.is_symlink():
            raise RuntimeError("Missing or linked source: " + name)
        dst = DEST / name
        dst.parent.mkdir(parents=True, exist_ok=True)
        if name in ("workspace.html","reader.html"):
            content = src.read_text(encoding="utf-8").replace("media-src 'self' blob:", "media-src 'self' blob: lisbook-media: http://lisbook-media.localhost https://lisbook-media.localhost").replace("connect-src 'self'", "connect-src 'self' ipc: http://ipc.localhost https://ipc.localhost")
            dst.write_text(content, encoding="utf-8")
        elif name == "online.html":
            content = src.read_text(encoding="utf-8").replace("connect-src 'self'", "connect-src 'self' ipc: http://ipc.localhost https://ipc.localhost")
            dst.write_text(content, encoding="utf-8")
        else:
            shutil.copyfile(src, dst)
        manifest[name] = hashlib.sha256(dst.read_bytes()).hexdigest()
    # Package only required, local PDF.js runtime and license; never the npm runtime.
    vendor = ROOT / "desktop" / "node_modules" / "pdfjs-dist"
    for source, name in [("build/pdf.mjs","vendor/pdf.mjs"),("build/pdf.worker.mjs","vendor/pdf.worker.mjs"),("LICENSE","vendor/PDFJS-LICENSE.txt")]:
        src = vendor / source
        dst = DEST / name
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src,dst)
        manifest[name]=hashlib.sha256(dst.read_bytes()).hexdigest()
    # Desktop does not install as a PWA, but shared manifest stays valid.
    for size in (192,512):
        png=brand_png(size)
        name=f"icons/icon-{size}.png"
        (DEST/name).parent.mkdir(exist_ok=True)
        (DEST/name).write_bytes(png)
        manifest[name]=hashlib.sha256(png).hexdigest()
    (DEST / "asset-manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    icon()
    print(f"Staged {len(manifest)} explicitly allowed assets")

if __name__ == "__main__":
    prepare()
