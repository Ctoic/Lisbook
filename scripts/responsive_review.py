from pathlib import Path
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from threading import Thread
from functools import partial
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
            page.route("**/api/librivox?*",lambda route:route.fulfill(json={"books":[{"id":str(i),"title":"Fixture book "+str(i),"author":"Test author","language":"English","duration":"2:00"} for i in range(1,7)]}))
            for file in ["index.html","library.html","online.html","reader.html","workspace.html","player.html"]:
                page.goto(f"http://127.0.0.1:{server.server_port}/{file}")
                page.locator("main").wait_for()
                if file=="online.html":page.locator(".online-book").first.wait_for()
                page.wait_for_timeout(150)
                assert page.evaluate("document.documentElement.scrollWidth <= innerWidth+2"),f"Horizontal overflow: {file} at {width}"
                if file=="index.html":
                    assert page.locator(".home-search-link").is_visible()
                    nav=page.locator(".app-nav").bounding_box()
                    assert (nav["height"]>nav["width"]) if width>=600 else (nav["width"]>nav["height"])
                    assert page.locator(".personal-nav").is_visible()==(width>=1000)
                page.screenshot(path=str(out/f"{file[:-5]}-{width}.png"),full_page=True)
            page.close()
        browser.close()
finally:server.shutdown()
