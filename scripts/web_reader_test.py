"""Real Chromium web reader and offline tests on the public build."""
from pathlib import Path
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from functools import partial
from threading import Thread
import tempfile,zipfile,subprocess
from playwright.sync_api import sync_playwright,expect
from native_smoke import pdf
from synthetic_video import video
ROOT=Path(__file__).resolve().parents[1]
server=ThreadingHTTPServer(("127.0.0.1",0),partial(SimpleHTTPRequestHandler,directory=str(ROOT/"web-dist")))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with tempfile.TemporaryDirectory() as t,sync_playwright() as p:
        root=Path(t);pdf(root/"test.pdf");video(root/"test.webm")
        with zipfile.ZipFile(root/"test.epub","w",compression=zipfile.ZIP_DEFLATED) as z:
            z.writestr("META-INF/container.xml","<container><rootfile full-path='OPS/book.opf'/></container>")
            z.writestr("OPS/book.opf","<package><manifest><item id='one' href='one.xhtml' media-type='application/xhtml+xml'/><item id='two' href='two.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='one'/><itemref idref='two'/></spine></package>")
            z.writestr("OPS/one.xhtml","<html><body><h1>First chapter</h1><p>Local knowledge.</p><script>throw Error('active content')</script></body></html>")
            z.writestr("OPS/two.xhtml","<html><body><h1>Second chapter</h1><p>Read offline.</p></body></html>")
        base=f"http://127.0.0.1:{server.server_port}"
        browser=p.chromium.launch();context=browser.new_context(viewport={"width":360,"height":800})
        page=context.new_page();external=[];errors=[]
        page.on("request",lambda r:external.append(r.url) if not r.url.startswith((base,"blob:","data:")) else None)
        page.on("pageerror",lambda e:errors.append(str(e)))
        page.goto(base+"/workspace.html")
        page.locator("#offline-enable").click()
        expect(page.locator("#offline-status")).to_contain_text("Offline application cache ready",timeout=35000)
        context.set_offline(True)
        page.goto(base+"/reader.html")
        page.locator("#reader-file").set_input_files(str(root/"test.pdf"))
        expect(page.locator("#reader-status")).to_contain_text("Ready. PDF page",timeout=45000)
        assert page.locator("#reader-canvas").evaluate("(c)=>c.getContext('2d').getImageData(0,0,c.width,c.height).data.some((v,i)=>i%4!==3&&v<100)")
        page.locator("#reader-file").set_input_files(str(root/"test.epub"))
        expect(page.locator("#chapter-text")).to_contain_text("Local knowledge.")
        expect(page.locator("#chapter-text")).not_to_contain_text("active content")
        page.locator("#reader-next").click();expect(page.locator("#chapter-title")).to_have_text("Second chapter")
        page.locator("#reader-file").set_input_files(str(root/"test.webm"))
        media=page.locator("#reader-video")
        expect(media).to_be_visible()
        media.evaluate("(m)=>m.play()")
        from native_smoke import wait
        wait(lambda:media.evaluate("(m)=>m.currentTime>0.2"))
        media.evaluate("(m)=>{m.pause();m.currentTime=1;}")
        wait(lambda:media.evaluate("(m)=>!m.seeking&&m.currentTime>=0.9"))
        assert page.evaluate("document.documentElement.scrollWidth<=innerWidth")
        assert not external,external
        assert not errors,errors
        print("Offline PDF canvas, compressed EPUB chapters and WebM playback/seek passed on mobile viewport")
        context.set_offline(False)
        page.route("**/api/librivox?*",lambda route:route.fulfill(json={"books":[{"id":"123","title":"Test book","author":"Test author","language":"French","duration":"01:00","sections":[{"number":1,"title":"Chapter one","url":"https://archive.org/download/test/a.mp3"},{"number":2,"title":"Rejected","url":"https://archive.org.evil.example/a.mp3"}]}]}))
        page.goto(base+"/online.html")
        expect(page.locator("#online-results")).to_contain_text("Test book",timeout=20000)
        assert page.locator(".app-nav").evaluate("(e)=>getComputedStyle(e).position")=="fixed"
        page.get_by_role("button",name="View chapters").click()
        expect(page.locator("#online-results")).to_contain_text("Chapter one",timeout=15000)
        expect(page.locator("#online-search-panel")).to_be_hidden()
        expect(page.locator("#online-results")).not_to_contain_text("Rejected")
        page.get_by_text("Source & manual import",exact=True).click()
        expect(page.get_by_role("link",name="Open MP3 source")).to_have_attribute("href","https://archive.org/download/test/a.mp3")
        assert page.evaluate("document.documentElement.scrollWidth<=innerWidth")
        print("Mocked catalogue navigation and unsafe source rejection passed")
        context.close();browser.close()
finally:server.shutdown();server.server_close()
