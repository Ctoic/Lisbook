from pathlib import Path
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from threading import Thread
from functools import partial
from urllib.parse import urlparse, parse_qs
from playwright.sync_api import sync_playwright

root=Path(__file__).resolve().parents[1]
out=root/"responsive-review";out.mkdir(exist_ok=True)
server=ThreadingHTTPServer(("127.0.0.1",0),partial(SimpleHTTPRequestHandler,directory=str(root/"web-dist")))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch()
        for width,height in [(320,720),(360,800),(599,900),(600,900),(768,1024),(999,768),(1000,768),(1280,800),(1440,900)]:
            page=browser.new_page(viewport={"width":width,"height":height})
            def fixture(route):
                q=parse_qs(urlparse(route.request.url).query)
                books=[{"id":str(i),"title":"Fixture book "+str(i),"author":"Test author","language":"English","duration":"2:00"} for i in range(1,7)]
                if "id" in q:
                    b=next(b for b in books if b["id"]==q["id"][0])
                    b["sections"]=[{"number":1,"title":"A chapter with a longer descriptive title to exercise wrapping","url":"https://archive.org/download/test/a.mp3"}]
                    books=[b]
                route.fulfill(json={"books":books})
            page.route("**/api/librivox?*",fixture)
            for file in ["index.html","library.html","online.html","reader.html","workspace.html","player.html"]:
                page.goto(f"http://127.0.0.1:{server.server_port}/{file}")
                page.locator("main").wait_for()
                if file=="online.html":page.locator(".online-book").first.wait_for()
                if file=="library.html":
                    assert page.locator("#library-collection").is_visible()
                    assert page.locator("#library-sort").is_visible()
                page.wait_for_timeout(150)
                assert page.evaluate("document.documentElement.scrollWidth <= innerWidth+2"),f"Horizontal overflow: {file} at {width}"
                if file=="index.html":
                    assert page.locator(".home-search-link").is_visible()
                    nav=page.locator(".app-nav").bounding_box()
                    assert (nav["height"]>nav["width"]) if width>=600 else (nav["width"]>nav["height"])
                    assert page.locator(".personal-nav").is_visible()==(width>=1000)
                page.screenshot(path=str(out/f"{file[:-5]}-{width}.png"),full_page=True)
                if file=="online.html" and width in (360,768,1440):
                    page.get_by_role("button",name="View chapters:").first.click()
                    page.locator(".detail-chapters .online-chapter").wait_for(timeout=15000)
                    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth+2")
                    info=page.locator(".detail-summary").bounding_box();chapters=page.locator(".detail-chapters").bounding_box()
                    assert chapters["y"]>=info["y"]+info["height"]-2
                    assert page.locator(".editorial-grid").is_visible()==(width>=1280)
                    if width>=1280:
                        grid=page.locator(".editorial-grid").bounding_box();detail=page.locator(".editorial-detail").bounding_box()
                        assert detail["x"]>=grid["x"]+grid["width"]-2
                    page.screenshot(path=str(out/f"book-detail-{width}.png"),full_page=True)
                    page.get_by_role("button",name="Retour au catalogue").click()
                    assert page.locator(".editorial-grid .online-book").count()==6
                    assert page.locator(".catalogue-pick").first.evaluate("(e)=>document.activeElement===e")
            page.close()
        browser.close()
finally:server.shutdown()
