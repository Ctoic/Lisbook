"""Exercise the compiled Windows app through its real WebView2 on an isolated CI runner.
The feature-gated smoke executable is never shipped; no remote debugging port is used.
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
def pdf(path,pages=1):
    stream=b"BT /F1 20 Tf 30 100 Td (Lisbook PDF smoke) Tj ET"
    objects=[b"<< /Type /Catalog /Pages 2 0 R >>",b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 150] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",b"<< /Length "+str(len(stream)).encode()+b" >>\nstream\n"+stream+b"\nendstream"]
    if pages==2:
        objects[1]=b"<< /Type /Pages /Kids [3 0 R 6 0 R] /Count 2 >>"
        objects.append(b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 150] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>")
    data=bytearray(b"%PDF-1.4\n");offsets=[]
    for i,o in enumerate(objects,1):
        offsets.append(len(data));data.extend(f"{i} 0 obj\n".encode()+o+b"\nendobj\n")
    xref=len(data);data.extend(f"xref\n0 {len(objects)+1}\n0000000000 65535 f \n".encode())
    for n in offsets:data.extend(f"{n:010d} 00000 n \n".encode())
    data.extend(f"trailer\n<< /Size {len(objects)+1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode());path.write_bytes(data)
def fixtures(folder):
    with wave.open(str(folder/"audio.wav"),"wb") as w:w.setnchannels(1);w.setsampwidth(2);w.setframerate(8000);w.writeframes(b"\0\0"*8000*12)
    from synthetic_video import video
    video(folder/"video.webm")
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
    if os.getenv("GITHUB_ACTIONS")!="true":raise RuntimeError("CI-only smoke")
    with tempfile.TemporaryDirectory(prefix="lisbook-native-smoke-",ignore_cleanup_errors=True) as tmp:
        folder=pathlib.Path(tmp);root=folder/"media";root.mkdir();fixtures(root)
        report=folder/"report.txt"
        env=os.environ.copy()
        env["LISBOOK_SMOKE_ROOT"]=str(root)
        env["LISBOOK_SMOKE_REPORT"]=str(report)
        env["WEBVIEW2_USER_DATA_FOLDER"]=str(folder/"webview")
        process=subprocess.Popen([str(EXE)],env=env)
        try:
            deadline=time.monotonic()+180
            while time.monotonic()<deadline:
                if report.exists():
                    result=report.read_text(encoding="utf-8")
                    if result.startswith("LISBOOK_SMOKE_PASS:"):
                        print(result,flush=True);return
                    if result.startswith("LISBOOK_SMOKE_FAIL:"):raise AssertionError(result)
                if process.poll() is not None:raise AssertionError(f"Native smoke process exited: {process.returncode}")
                time.sleep(.2)
            raise AssertionError("Native WebView2 test timed out without report")
        finally:
            subprocess.run(["taskkill","/PID",str(process.pid),"/T","/F"],capture_output=True)
            try:process.wait(timeout=20)
            except subprocess.TimeoutExpired:process.kill();process.wait(timeout=10)
            # WebView2 subprocesses can briefly retain profile locks after exit.
            time.sleep(3)
if __name__=="__main__":main()
