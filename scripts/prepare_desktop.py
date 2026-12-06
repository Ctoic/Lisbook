"""Build a minimal, deterministic offline desktop frontend from tracked web assets."""
from pathlib import Path
import hashlib
import json
import shutil
import struct
import zlib
import math

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / "desktop" / "frontend"
ASSETS = (
    "index.html", "explore.html", "player.html", "about.html", "faq.html",
    "contact.html", "profile.html", "scan.html", "gd.html", "pbd.html", "fs.html",
    "adventures.html", "rdpd.html", "pages/login.html", "pages/signup.html",
    "data/books.json", "phase1.css","reader-atomic.css","lisbook-icons.js","lucide-LICENSE.txt","LICENSE", "home.js", "explore.js", "player.js",
    "library.html", "library.js", "library-store.js", "workspace.html", "workspace.js", "offline.js", "reader.html", "reader.js", "web-reader.js", "manifest.webmanifest", "online.html", "online.js",
)

def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

def brand_png(n):
    angle=math.radians(12)
    rows=bytearray()
    for y in range(n):
        rows.append(0)
        for x in range(n):
            px,py=(x+.5-n/2)/n,(y+.5-n/2)/n
            u,v=px*math.cos(angle)-py*math.sin(angle),px*math.sin(angle)+py*math.cos(angle)
            r=.21 if u>0 and v<0 else .065
            dx,dy=abs(u)-.245+r,abs(v)-.245+r
            d=math.hypot(max(dx,0),max(dy,0))+min(max(dx,dy),0)-r
            t=max(0,min(1,(.021-abs(d))*n+.5))
            rows.extend((16+round(127*t),21+round(188*t),19+round(60*t),255))
    return b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",n,n,8,6,0,0,0))+chunk(b"IDAT",zlib.compress(rows))+chunk(b"IEND",b"")

def icon():
    png=brand_png(64)
    dest=ROOT/"desktop"/"src-tauri"/"icons"
    dest.mkdir(parents=True,exist_ok=True)
    (dest/"icon.png").write_bytes(png)
    (dest/"icon.ico").write_bytes(struct.pack("<HHHBBBBHHII",0,1,1,64,64,0,0,1,32,len(png),22)+png)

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
