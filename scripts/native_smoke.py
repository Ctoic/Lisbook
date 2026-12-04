"""Exercise the compiled Windows app through its real WebView2 on an isolated CI runner.
CDP is enabled only through the child process environment; no test bypass is shipped.
Do not run against a personal profile. The test creates only synthetic media.
"""
import ctypes as C
from ctypes import wintypes as W
import os, pathlib, subprocess, tempfile, time, socket, wave, zipfile, sqlite3, json
from playwright.sync_api import sync_playwright, expect
ROOT=pathlib.Path(__file__).resolve().parents[1]
EXE=ROOT/"desktop/src-tauri/target/release/lisbook.exe"
def identity(path):
    class Info(C.Structure):
        _fields_=[("attributes",W.DWORD),("created",W.FILETIME),("accessed",W.FILETIME),("written",W.FILETIME),("volume",W.DWORD),("size_hi",W.DWORD),("size_lo",W.DWORD),("links",W.DWORD),("index_hi",W.DWORD),("index_lo",W.DWORD)]
    k=C.WinDLL("kernel32",use_last_error=True)
    k.CreateFileW.argtypes=[W.LPCWSTR,W.DWORD,W.DWORD,C.c_void_p,W.DWORD,W.DWORD,W.HANDLE];k.CreateFileW.restype=W.HANDLE
    k.GetFileInformationByHandle.argtypes=[W.HANDLE,C.POINTER(Info)];k.GetFileInformationByHandle.restype=W.BOOL
    k.CloseHandle.argtypes=[W.HANDLE];k.CloseHandle.restype=W.BOOL
    h=k.CreateFileW(str(path),0,7,None,3,0x02200000,None)
    if h==C.c_void_p(-1).value:raise C.WinError(C.get_last_error())
    try:
        i=Info()
        if not k.GetFileInformationByHandle(h,C.byref(i)):raise C.WinError(C.get_last_error())
        return f"{i.volume:08x}:{(i.index_hi<<32)|i.index_lo:016x}"
    finally:k.CloseHandle(h)
def pdf(path):
    stream=b"BT /F1 20 Tf 30 100 Td (Lisbook PDF smoke) Tj ET"
    objects=[b"<< /Type /Catalog /Pages 2 0 R >>",b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 150] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",b"<< /Length "+str(len(stream)).encode()+b" >>\nstream\n"+stream+b"\nendstream"]
    data=bytearray(b"%PDF-1.4\n");offsets=[]
    for i,o in enumerate(objects,1):
        offsets.append(len(data));data.extend(f"{i} 0 obj\n".encode()+o+b"\nendobj\n")
    xref=len(data);data.extend(b"xref\n0 6\n0000000000 65535 f \n")
    for n in offsets:data.extend(f"{n:010d} 00000 n \n".encode())
    data.extend(f"trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode());path.write_bytes(data)
def fixtures(folder):
    with wave.open(str(folder/"audio.wav"),"wb") as w:w.setnchannels(1);w.setsampwidth(2);w.setframerate(8000);w.writeframes(b"\0\0"*8000*12)
    subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-f","lavfi","-i","color=c=green:s=320x240:r=15:d=4","-c:v","libvpx","-pix_fmt","yuv420p","-an",str(folder/"video.webm")],check=True,timeout=60)
    pdf(folder/"sample.pdf")
    with zipfile.ZipFile(folder/"sample.epub","w",compression=zipfile.ZIP_DEFLATED) as z:
        z.writestr("mimetype","application/epub+zip",compress_type=zipfile.ZIP_STORED)
        z.writestr("META-INF/container.xml","<container><rootfiles><rootfile full-path='OPS/book.opf'/></rootfiles></container>")
        z.writestr("OPS/book.opf","<package><manifest><item id='one' href='one.xhtml' media-type='application/xhtml+xml'/><item id='two' href='two.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='one'/><itemref idref='two'/></spine></package>")
        z.writestr("OPS/one.xhtml","<html><body><h1>First chapter</h1><p>Local knowledge.</p><script>throw Error('active content')</script></body></html>")
        z.writestr("OPS/two.xhtml","<html><body><h1>Second chapter</h1><p>Read offline.</p></body></html>")
def wait(predicate,seconds=40):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        if predicate():return
        time.sleep(.2)
    raise AssertionError("Timed out waiting for native state")
def main():
    if not os.getenv("GITHUB_ACTIONS"):raise RuntimeError("CI only; never seed a personal database")
    db=pathlib.Path(os.environ["APPDATA"])/"org.lisbook.desktop"/"library.sqlite3"
    if db.exists():raise RuntimeError("Existing database; refusing to modify it")
    with tempfile.TemporaryDirectory(prefix="lisbook-native-smoke-") as tmp:
        root=pathlib.Path(tmp)/"media";root.mkdir();fixtures(root)
        with socket.socket() as s:s.bind(("127.0.0.1",0));port=s.getsockname()[1]
        env=os.environ.copy();env["WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS"]=f"--remote-debugging-port={port} --remote-debugging-address=127.0.0.1"
        process=subprocess.Popen([str(EXE)],env=env)
        try:
            wait(db.exists)
            # Seed only the isolated runner's database after schema initialization. Native picker still needs manual UX testing.
            canonical="\\\\?\\"+str(root.resolve())
            with sqlite3.connect(db,timeout=10) as conn:
                conn.execute("INSERT INTO roots(path,mode,identity) VALUES(?,?,?)",(canonical,"referenced",identity(root)))
                rootid=conn.execute("SELECT id FROM roots").fetchone()[0]
            with sync_playwright() as p:
                browser=None
                end=time.monotonic()+45
                while browser is None and time.monotonic()<end:
                    try:browser=p.chromium.connect_over_cdp(f"http://127.0.0.1:{port}",timeout=2500)
                    except Exception:time.sleep(.4)
                assert browser is not None,"WebView2 CDP unavailable"
                context=browser.contexts[0];wait(lambda:len(context.pages)>0)
                page=context.pages[0];expect(page.locator("h1")).to_be_visible(timeout=20000)
                external=[];errors=[]
                page.on("request",lambda req:external.append(req.url) if req.url.startswith(("http:","https:")) and not any(req.url.startswith(s) for s in ("http://tauri.localhost/","https://tauri.localhost/","http://ipc.localhost/","https://ipc.localhost/","http://lisbook-media.localhost/","https://lisbook-media.localhost/")) else None)
                page.on("pageerror",lambda e:errors.append(str(e)))
                origin=page.url.rsplit("/",1)[0]
                page.goto(origin+"/workspace.html")
                expect(page.locator("#native-mode")).to_be_visible()
                page.get_by_role("button",name="Scan folder").click()
                expect(page.locator("#workspace-count")).to_contain_text("4 files",timeout=30000)
                for name,selector in [("audio.wav","#native-audio"),("video.webm","#native-video")]:
                    page.locator(".workspace-item").filter(has_text=name).get_by_role("button",name="Open player").click()
                    media=page.locator(selector)
                    wait(lambda:media.evaluate("(m)=>m.readyState>=2 && Number.isFinite(m.duration)"),40)
                    media.evaluate("(m)=>m.play()")
                    wait(lambda:media.evaluate("(m)=>m.currentTime>0.2"),15)
                    media.evaluate("(m)=>{m.pause();m.currentTime=1;}")
                    wait(lambda:media.evaluate("(m)=>!m.seeking && m.currentTime>=.9"))
                    page.locator("#close-media").click()
                    print("Native playback and seek passed:",name,flush=True)
                for name in ["sample.pdf","sample.epub"]:
                    page.locator(".workspace-item").filter(has_text=name).get_by_role("link",name="Read in Lisbook").click()
                    expect(page.locator("#reader-status")).to_contain_text("Ready.",timeout=45000)
                    if name.endswith(".pdf"):
                        assert page.locator("#reader-canvas").evaluate("(c)=>c.width>0 && c.height>0 && c.getContext('2d').getImageData(0,0,c.width,c.height).data.some((v,i)=>i%4!==3 && v<100)")
                    else:
                        expect(page.locator("#chapter-text")).to_contain_text("Local knowledge.")
                        expect(page.locator("#chapter-text")).not_to_contain_text("active content")
                        page.locator("#reader-next").click();expect(page.locator("#chapter-title")).to_have_text("Second chapter")
                    print("Native document reader passed:",name,flush=True)
                    page.get_by_role("link",name="Back to workspace").click()
                    expect(page.locator("#workspace-count")).to_contain_text("4 files")
                assert not external,external
                assert not errors,errors
                print("Native WebView2 smoke passed; no external page requests observed",flush=True)
                browser.close()
        finally:
            subprocess.run(["taskkill","/PID",str(process.pid),"/T","/F"],capture_output=True)
if __name__=="__main__":main()
