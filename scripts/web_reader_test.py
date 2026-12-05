"""Real Chromium web reader and offline tests on the public build."""
from pathlib import Path
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from functools import partial
from threading import Thread
import tempfile,zipfile,subprocess,base64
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
            z.writestr("OPS/book.opf","<package><manifest><item id='one' href='one.xhtml' media-type='application/xhtml+xml'/><item id='two' href='two.xhtml' media-type='application/xhtml+xml'/><item id='nav' href='nav.xhtml' media-type='application/xhtml+xml' properties='nav'/></manifest><spine><itemref idref='one'/><itemref idref='two'/></spine></package>")
            z.writestr("OPS/one.xhtml","<html><body><h1>First chapter</h1><p>Local <em>knowledge</em>.</p><img src='art.png' alt='Local illustration'/><p id='after'>After illustration: <strong>repeat</strong> repeat. <a href='two.xhtml#target'>Jump inside</a></p><img src='https://invalid.example/remote.png'/><script>throw Error('active content')</script></body></html>")
            z.writestr("OPS/two.xhtml","<html><body><h1>Second chapter</h1><p id='target'>Read offline.</p></body></html>")
            z.writestr("OPS/nav.xhtml","<html><body><nav><ol><li><a href='one.xhtml'>First chapter</a><ol><li><a href='one.xhtml#after'>After illustration</a></li></ol></li><li><a href='two.xhtml#target'>Second chapter</a></li></ol></nav></body></html>")
            z.writestr("OPS/art.png",base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a0ioAAAAASUVORK5CYII="))
        with zipfile.ZipFile(root/"legacy.epub","w",compression=zipfile.ZIP_DEFLATED) as z:
            z.writestr("META-INF/container.xml","<container><rootfile full-path='OPS/book.opf'/></container>")
            z.writestr("OPS/book.opf","<package><manifest><item id='a' href='a.xhtml' media-type='application/xhtml+xml'/><item id='ncx' href='toc.ncx' media-type='application/x-dtbncx+xml'/></manifest><spine toc='ncx'><itemref idref='a'/></spine></package>")
            z.writestr("OPS/a.xhtml","<html><body><h1>Legacy</h1><p id='spot'>NCX section</p></body></html>")
            z.writestr("OPS/toc.ncx","<ncx><navMap><navPoint><navLabel><text>Legacy contents</text></navLabel><content src='a.xhtml#spot'/></navPoint></navMap></ncx>")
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
        page.locator("#reader-pdf-text-toggle").click()
        expect(page.locator("#reader-pdf-text")).to_contain_text("Lisbook PDF smoke")
        page.locator("#reader-pdf-text").evaluate("(e)=>{const r=document.createRange();r.selectNodeContents(e);getSelection().removeAllRanges();getSelection().addRange(r);}")
        page.locator("#reader-annotate").click()
        page.locator("#reader-note").fill("PDF note")
        page.locator("#reader-save-note").click()
        expect(page.locator("#reader-pdf-text mark")).to_contain_text("Lisbook PDF smoke")
        assert page.locator("#reader-pdf-selection span").count()>0
        assert page.locator("#reader-pdf-overlay .pdf-highlight").count()>0
        page.locator("#reader-file").set_input_files(str(root/"test.epub"))
        expect(page.locator("#chapter-text")).to_contain_text("Local knowledge.")
        expect(page.locator("#chapter-text")).not_to_contain_text("active content")
        expect(page.locator("#chapter-text em")).to_have_text("knowledge")
        expect(page.locator("#chapter-text strong")).to_have_text("repeat")
        assert page.locator("#chapter-text [data-anchor=after]").count()==1
        expect(page.locator("#chapter-text img")).to_have_count(1)
        assert page.locator("#chapter-text img").evaluate("(e)=>e.nextSibling===null && e.parentElement.nextSibling!==null")
        page.locator("#reader-settings-toggle").click()
        for theme in ["light","paper","dark"]:
            page.locator("#reader-theme").select_option(theme)
            assert page.locator("#chapter-text").evaluate("(e)=>getComputedStyle(e).color===getComputedStyle(e.parentElement).color")
        assert page.locator("#chapter-text").evaluate("(e)=>e.textContent.includes('Local knowledge.')")
        page.locator("#reader-settings-toggle").click()
        page.locator("#reader-toc-toggle").click()
        expect(page.locator("#reader-toc-list")).to_contain_text("Second chapter")
        expect(page.locator("#reader-toc-list [data-depth='1']")).to_have_text("After illustration")
        page.locator("#reader-toc-toggle").click()
        page.locator("#reader-search-toggle").click()
        page.locator("#reader-search-query").fill("Read offline")
        page.locator("#reader-search-go").click()
        expect(page.locator("#reader-search-results")).to_contain_text("Section 2")
        page.locator("#reader-search-toggle").click()
        for width in [360,768,1280,600]:
            page.set_viewport_size({"width":width,"height":800})
            assert page.evaluate("document.documentElement.scrollWidth<=innerWidth")
        page.set_viewport_size({"width":360,"height":800})

        page.locator("#chapter-text").evaluate("(e)=>{const r=document.createRange();r.selectNodeContents(e);getSelection().removeAllRanges();getSelection().addRange(r);}")
        page.locator("#reader-annotate").click()
        page.locator("#reader-color").select_option("green")
        page.locator("#reader-note").fill("EPUB note")
        page.locator("#reader-save-note").click()
        expect(page.locator("#chapter-text mark.green")).to_contain_text("Local knowledge.")
        page.locator("#reader-bookmark").click()
        expect(page.locator("#reader-bookmark")).to_have_attribute("aria-pressed","true")
        page.locator("#reader-next").click();expect(page.locator("#chapter-title")).to_have_text("Second chapter")
        page.reload()
        expect(page.locator("#reader-notes-list")).to_contain_text("EPUB note")
        expect(page.locator("#reader-notes-list")).to_contain_text("PDF note")
        expect(page.locator("#reader-saved-list")).to_contain_text("test.epub")
        page.locator(".reader-saved-item").filter(has_text="test.epub").get_by_role("button",name="Reprendre").click()
        expect(page.locator("#chapter-title")).to_have_text("Second chapter")
        page.locator("#reader-prev").click()
        expect(page.locator("#chapter-text mark.green")).to_contain_text("Local knowledge.")
        expect(page.locator("#reader-bookmark")).to_have_attribute("aria-pressed","true")
        assert "EPUB note" in page.locator("#reader-notes-export").input_value()
        print("Offline PDF extracted-text annotations, EPUB highlights, bookmarks and reopen persistence passed")
        page.locator("#reader-file").set_input_files(str(root/"legacy.epub"))
        expect(page.locator("#chapter-title")).to_have_text("Legacy")
        page.locator("#reader-toc-toggle").click()
        expect(page.locator("#reader-toc-list")).to_contain_text("Legacy contents")
        page.locator("#reader-toc-toggle").click()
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
        page.route("**/api/librivox?*",lambda route:route.fulfill(json={"books":[{"id":"123","title":"Test book","author":"Test author","language":"French","duration":"01:00","sections":[{"number":1,"title":"Chapter one","url":"https://archive.org/download/test/a.mp3"},{"number":2,"title":"Chapter two","url":"https://archive.org/download/test/b.mp3"},{"number":3,"title":"Rejected","url":"https://archive.org.evil.example/a.mp3"}]}]}))
        page.goto(base+"/online.html")
        expect(page.locator("#online-results")).to_contain_text("Test book",timeout=20000)
        assert page.locator(".app-nav").evaluate("(e)=>getComputedStyle(e).position")=="fixed"
        page.get_by_role("button",name="View chapters").click()
        expect(page.locator("#online-results")).to_contain_text("Chapter one",timeout=15000)
        expect(page.locator("#online-search-panel")).to_be_hidden()
        expect(page.locator("#online-results")).not_to_contain_text("Rejected")
        page.get_by_text("Source & manual import",exact=True).first.click()
        expect(page.get_by_role("link",name="Open MP3 source").first).to_have_attribute("href","https://archive.org/download/test/a.mp3")
        assert page.evaluate("document.documentElement.scrollWidth<=innerWidth")
        print("Mocked catalogue navigation and unsafe source rejection passed")
        from synthetic_mp3 import mp3
        content=mp3()
        page.route("https://archive.org/download/test/*.mp3",lambda route:route.fulfill(status=200,body=content,headers={"Content-Type":"audio/mpeg","Access-Control-Allow-Origin":"*","Content-Length":str(len(content))}))
        page.route("https://archive.org/download/test/b.mp3",lambda route:route.abort())
        page.route("**/api/audio-chunk?*",lambda route:route.fulfill(status=206,body=content,headers={"Content-Type":"audio/mpeg","Content-Range":f"bytes 0-{len(content)-1}/{len(content)}"}))
        page.on("dialog",lambda dialog:dialog.accept())
        page.locator(".online-chapter").filter(has_text="Chapter two").get_by_role("button",name="Download chapter").click()
        expect(page.locator("#online-status")).to_contain_text("Saved 1 chapter(s)",timeout=30000)
        page.get_by_role("button",name="Download book (1 remaining)").click()
        expect(page.locator("#online-status")).to_contain_text("Saved 1 chapter(s)",timeout=30000)
        expect(page.get_by_role("button",name="Download book (0 remaining)")).to_be_disabled()
        record=page.evaluate("()=>window.LisbookLibrary.get('librivox-123').then(b=>({numbers:b.chapterNumbers,files:b.files.map(f=>f.name),bytes:b.bytes}))")
        assert record["numbers"]==[1,2] and record["bytes"]==2*len(content),record
        assert record["files"][0].startswith("0001") and record["files"][1].startswith("0002"),record
        context.set_offline(True)
        page.goto(base+"/library.html")
        expect(page.locator("#library-books")).to_contain_text("Test book")
        page.get_by_role("link",name="Open player ↗").click()
        expect(page.locator("#tracks option")).to_have_count(2)
        wait(lambda:page.locator("#audio").evaluate("(m)=>m.readyState>=2&&Number.isFinite(m.duration)"))
        page.locator("#audio").evaluate("(m)=>m.play()")
        wait(lambda:page.locator("#audio").evaluate("(m)=>m.currentTime>0.1"))
        assert not errors,errors
        print("Chapter download, whole-book missing chapters, numeric ordering, offline reload and MP3 playback passed (mock provider)")

        context.close();browser.close()
finally:server.shutdown();server.server_close()
