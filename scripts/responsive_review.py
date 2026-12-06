from pathlib import Path
import json, re
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from threading import Thread
from functools import partial
from urllib.parse import urlparse, parse_qs
from playwright.sync_api import sync_playwright, expect

root=Path(__file__).resolve().parents[1]
out=root/"responsive-review";out.mkdir(exist_ok=True)
checks=[]
def compact_shell(width,height):
    return width<600 or (width<=1100 and height>=width)

def sticky_header(page, width):
    compact=compact_shell(width,page.viewport_size["height"])
    # Extend short fixture pages temporarily so every layout can actually scroll.
    # Do not alter the header, its parent or its positioning rules.
    selector = ".app-header" if compact else "main > :is(.home-page-title,.page-heading)"
    header = page.locator(selector).first
    assert header.evaluate("(e)=>getComputedStyle(e).position") == "sticky", selector
    page.evaluate("""() => {
        const spacer=document.createElement('div');
        spacer.id='qa-scroll-fixture';
        spacer.style.minHeight='1800px';
        spacer.setAttribute('aria-hidden','true');
        document.querySelector('main').append(spacer);
    }""")
    try:
        page.evaluate("window.scrollTo(0, 400)")
        page.wait_for_function("window.scrollY >= 300")
        bounds = header.bounding_box()
        assert bounds and abs(bounds["y"]) <= 2, (width, selector, bounds)
        if not compact:
            rail=page.locator(".app-header").bounding_box()
            assert rail and abs(rail["y"]) <= 2, (width, rail)
        else:
            nav=page.locator(".app-nav").bounding_box()
            assert nav and abs(nav["y"]+nav["height"]-page.viewport_size["height"]) <= 2, (width, nav)
    finally:
        page.evaluate("document.getElementById('qa-scroll-fixture').remove();window.scrollTo(0,0)")
        page.wait_for_function("window.scrollY <= 1")

def contrast(page):
    return page.evaluate("""()=>{
                  const s=getComputedStyle(document.documentElement);
                  const read=n=>s.getPropertyValue(n).trim();
                  const lum=h=>{const a=h.slice(1).match(/../g).map(x=>parseInt(x,16)/255).map(x=>x<=.04045?x/12.92:((x+.055)/1.055)**2.4);return .2126*a[0]+.7152*a[1]+.0722*a[2];};
                  const pairs=[['--text','--canvas'],['--muted','--surface'],['--ink','--accent'],['--accent','--surface'],['--control-line','--surface']];
                  return pairs.map(([a,b])=>{const x=lum(read(a)==='#fff'?'#ffffff':read(a)),y=lum(read(b)==='#fff'?'#ffffff':read(b));return {pair:a+'/'+b,ratio:(Math.max(x,y)+.05)/(Math.min(x,y)+.05),min:a==='--control-line'?3:4.5};});
                }""")
# Cache identity must be bound to the exact packaged assets, never a stale hard-coded RC.
assert re.search(r'const CACHE="lisbook-shell-[0-9a-f]{16}";',(root/"web-dist/service-worker.js").read_text())
server=ThreadingHTTPServer(("127.0.0.1",0),partial(SimpleHTTPRequestHandler,directory=str(root/"web-dist")))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch()
        brand_page=browser.new_page(locale="fr-FR",viewport={"width":360,"height":800},reduced_motion="reduce")
        brand_page.goto(f"http://127.0.0.1:{server.server_port}/index.html")
        assert brand_page.locator("#lisbook-startup").is_hidden()
        assert "lisbook-symbol.svg" in brand_page.locator(".brand-mark").evaluate("(e)=>getComputedStyle(e).maskImage")
        assert brand_page.request.get(f"http://127.0.0.1:{server.server_port}/branding/headphones-v1/lisbook-symbol.svg").ok
        brand_page.close()
        startup=browser.new_page(locale="fr-FR",viewport={"width":360,"height":800},reduced_motion="no-preference")
        startup.goto(f"http://127.0.0.1:{server.server_port}/index.html")
        startup.wait_for_function('sessionStorage.getItem("lisbook.brand.startup.v1") === "1"')
        assert startup.locator("#lisbook-startup .startup-wave").count()==5
        startup.locator("#lisbook-startup").wait_for(state="hidden")
        startup.reload()
        assert startup.locator("#lisbook-startup").is_hidden()
        startup.close()
        # Fresh Web/Windows profiles follow the OS; explicit choices persist and sync tabs.
        appearance=browser.new_context(locale="fr-FR",color_scheme="light")
        settings=appearance.new_page()
        peer=appearance.new_page()
        base=f"http://127.0.0.1:{server.server_port}"
        settings.goto(base+"/workspace.html")
        peer.goto(base+"/index.html")
        assert settings.locator("#app-theme").input_value()=="system"
        assert settings.locator("html").get_attribute("data-app-theme")=="light"
        settings.locator("#app-theme").select_option("dark")
        expect(peer.locator("html")).to_have_attribute("data-app-theme","dark")
        settings.reload()
        assert settings.locator("#app-theme").input_value()=="dark"
        settings.emulate_media(color_scheme="light")
        assert settings.locator("html").get_attribute("data-app-theme")=="dark"
        settings.locator("#app-theme").select_option("system")
        settings.emulate_media(color_scheme="dark")
        expect(settings.locator("html")).to_have_attribute("data-app-theme","dark")
        settings.emulate_media(color_scheme="light")
        expect(settings.locator("html")).to_have_attribute("data-app-theme","light")
        appearance.close()
        # Exercise the public language picker and its persistence.
        language=browser.new_context(locale="fr-FR",viewport={"width":360,"height":800},reduced_motion="reduce")
        translated=language.new_page()
        translated.goto(base+"/workspace.html")
        expect(translated.locator("#app-language")).to_have_value("system")
        expect(translated.locator("html")).to_have_attribute("lang","fr")
        translated.locator("#app-language").select_option("en")
        expect(translated.locator("html")).to_have_attribute("lang","en")
        expect(translated.locator("#app-language")).to_have_value("en")
        for route,heading in [("index.html","Your reading space"),("workspace.html","Settings"),("library.html","My library"),("reader.html","Reading")]:
            translated.goto(base+"/"+route)
            expect(translated.locator("html")).to_have_attribute("lang","en")
            expect(translated.locator(".app-nav a").first).to_have_text("Home")
            assert translated.evaluate("document.documentElement.scrollWidth <= innerWidth+2"),route
            if route in ("index.html","workspace.html"):
                expect(translated.locator("h1")).to_have_text(heading)
        assert translated.evaluate("() => window.LisbookI18n.t('reader.page_count',{current:2,total:9})")=="Page 2 of 9"
        assert translated.evaluate("() => window.LisbookI18n.t('navigation.home')")=="Home"
        translated.goto(base+"/library.html")
        translated.locator("#toggle-import").click()
        expect(translated.locator("#toggle-import .ui-label")).to_have_text("Close")
        translated.locator("#toggle-import").click()
        expect(translated.locator("#toggle-import .ui-label")).to_have_text("Import audio")
        translated.goto(base+"/player.html")
        expect(translated.locator("#queue-count")).to_have_text("0 tracks")
        translated.goto(base+"/workspace.html")
        translated.locator("#app-language").select_option("system")
        expect(translated.locator("html")).to_have_attribute("lang","fr")
        language.close()
        fallback=browser.new_page(locale="de-DE")
        fallback.goto(base+"/workspace.html")
        expect(fallback.locator("html")).to_have_attribute("lang","en")
        fallback.close()
        native_english=browser.new_page(locale="fr-FR",user_agent="LisbookAndroid/1.0 LisbookLocale/en")
        native_english.goto(base+"/reader.html")
        expect(native_english.locator("html")).to_have_attribute("lang","en")
        native_english.close()
        # Embedded Android reader uses the native effective theme, not browser storage.
        embedded=browser.new_page(locale="fr-FR",user_agent="LisbookAndroid/1.0",color_scheme="light")
        embedded.goto(base+"/reader.html")
        embedded.evaluate("() => window.LisbookAppearance.setNativeTheme('dark')")
        expect(embedded.locator("html")).to_have_attribute("data-app-theme","dark")
        embedded.emulate_media(color_scheme="light")
        expect(embedded.locator("html")).to_have_attribute("data-app-theme","dark")
        embedded.evaluate("() => window.LisbookAppearance.setNativeTheme('light')")
        expect(embedded.locator("html")).to_have_attribute("data-app-theme","light")
        embedded.close()
        # Six effective combinations of locale and appearance, plus independent
        # system resolution, in representative mobile/tablet/desktop layouts.
        for width,height in [(360,800),(800,1100),(1100,800),(1440,900)]:
            matrix=browser.new_context(locale="fr-FR",viewport={"width":width,"height":height},color_scheme="light",reduced_motion="reduce")
            settings=matrix.new_page()
            peer=matrix.new_page()
            settings.goto(base+"/workspace.html")
            peer.goto(base+"/index.html")
            for choice,effective in [("fr","fr"),("en","en"),("system","fr")]:
                settings.locator("#app-language").select_option(choice)
                expect(settings.locator("html")).to_have_attribute("lang",effective)
                expect(settings.locator("#app-language")).to_have_value(choice)
                for mode,theme in [("light","light"),("dark","dark"),("system","light")]:
                    settings.locator("#app-theme").select_option(mode)
                    expect(settings.locator("html")).to_have_attribute("data-app-theme",theme)
                    # Retain the open peer DOM; language changes must not reload it.
                    expect(peer.locator("html")).to_have_attribute("data-app-theme",theme)
                    settings.reload()
                    expect(settings.locator("#app-language")).to_have_value(choice)
                    expect(settings.locator("#app-theme")).to_have_value(mode)
                    expect(settings.locator("html")).to_have_attribute("lang",effective)
                    expect(settings.locator("html")).to_have_attribute("data-app-theme",theme)
                    assert all(x["ratio"]>=x["min"] for x in contrast(settings))
                    for route in ("index.html","library.html","reader.html","player.html"):
                        peer.goto(base+"/"+route)
                        expect(peer.locator("html")).to_have_attribute("lang",effective)
                        expect(peer.locator("html")).to_have_attribute("data-app-theme",theme)
                        assert peer.evaluate("document.documentElement.scrollWidth <= innerWidth+2"),(route,width,height,choice,mode)
                    checks.append({"check":"language and appearance matrix","width":width,"height":height,"language":choice,"appearance":mode})
            # Verify persistence across replacement pages and corrupted preference recovery.
            state=matrix.storage_state()
            matrix.close()
            reopened=browser.new_context(locale="fr-FR",storage_state=state)
            page=reopened.new_page()
            page.goto(base+"/workspace.html")
            expect(page.locator("#app-language")).to_have_value("system")
            expect(page.locator("#app-theme")).to_have_value("system")
            page.evaluate("() => {localStorage.setItem('lisbook-app-language','invalid');localStorage.setItem('lisbook-app-theme','invalid');}")
            page.reload()
            expect(page.locator("#app-language")).to_have_value("system")
            expect(page.locator("#app-theme")).to_have_value("system")
            reopened.close()
        for width,height in [(320,720),(360,800),(599,900),(600,900),(768,1024),(900,1200),(1024,1366),(1024,768),(999,768),(1000,768),(1280,800),(1282,590),(1440,900)]:
            page=browser.new_page(locale="fr-FR",viewport={"width":width,"height":height},color_scheme="dark")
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
                    assert (nav["width"]>nav["height"]) if compact_shell(width,height) else (nav["height"]>nav["width"])
                    assert page.locator(".personal-nav").is_visible()==(width>=1000 and not compact_shell(width,height))
                sticky_header(page,width)
                checks.append({"page":file,"width":width,"height":height,"check":"sticky header during vertical scroll"})
                page.screenshot(path=str(out/f"{file[:-5]}-{width}.png"),full_page=True)
                ratios=contrast(page)
                assert all(x["ratio"]>=x["min"] for x in ratios),(file,ratios)
                checks.append({"page":file,"width":width,"height":height,"theme":"dark","contrast":ratios,"check":"no horizontal overflow"})
                if file=="online.html" and width in (360,768,1280,1282,1440):
                    page.get_by_role("button",name="Voir les chapitres :").first.click()
                    page.locator(".detail-chapters .online-chapter").wait_for(timeout=15000)
                    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth+2")
                    info=page.locator(".detail-summary").bounding_box();chapters=page.locator(".detail-chapters").bounding_box()
                    assert chapters["y"]>=info["y"]+info["height"]-2
                    assert page.locator(".editorial-grid").is_visible()==(width>=1280)
                    if width>=1280:
                        grid=page.locator(".editorial-grid").bounding_box();detail=page.locator(".editorial-detail").bounding_box()
                        assert detail["x"]>=grid["x"]+grid["width"]-2
                        assert detail["height"]>=240
                        assert page.locator(".detail-chapters .online-chapter").first.bounding_box()["y"] < detail["y"]+detail["height"], "Chapter list is below the visible panel"
                    page.screenshot(path=str(out/f"book-detail-{width}.png"),full_page=True)
                    page.get_by_role("button",name="Retour au catalogue").click()
                    assert page.locator(".editorial-grid .online-book").count()==6
                    assert page.locator(".catalogue-pick").first.evaluate("(e)=>document.activeElement===e")
            page.close()
        # Resize the existing page rather than reloading: navigation and playback
        # controls must reflow while retaining the current route and DOM.
        rotation=browser.new_page(locale="fr-FR",viewport={"width":768,"height":1024})
        rotation.goto(f"http://127.0.0.1:{server.server_port}/player.html")
        rotation.locator("#keyboard-player").wait_for()
        rotation.evaluate("document.querySelector('#keyboard-player').dataset.rotationFixture='kept'")
        for width,height in [(768,1024),(1024,768),(768,1024)]:
            rotation.set_viewport_size({"width":width,"height":height})
            assert rotation.locator("#keyboard-player").get_attribute("data-rotation-fixture")=="kept"
            nav=rotation.locator(".app-nav").bounding_box()
            assert (nav["width"]>nav["height"]) if compact_shell(width,height) else (nav["height"]>nav["width"])
            assert rotation.evaluate("document.documentElement.scrollWidth <= innerWidth+2")
            sticky_header(rotation,width)
            checks.append({"page":"player.html","width":width,"height":height,"check":"live rotation without reload"})
        rotation.close()
        # Separate checks for the alternate color palette, landscape and text enlargement.
        for width,height in [(320,720),(360,800),(768,1024),(900,500),(1440,900)]:
            page=browser.new_page(locale="fr-FR",viewport={"width":width,"height":height},reduced_motion="reduce")
            page.route("**/api/librivox?*",fixture)
            page.add_init_script("localStorage.setItem('lisbook-app-theme','light')")
            for file in ["index.html","library.html","online.html","reader.html","workspace.html","player.html"]:
                page.goto(f"http://127.0.0.1:{server.server_port}/{file}")
                page.locator("main").wait_for()
                if file=="online.html":page.locator(".online-book").first.wait_for()
                assert page.locator("html").get_attribute("data-app-theme")=="light",file
                assert page.evaluate("document.documentElement.scrollWidth <= innerWidth+2"),f"Light overflow: {file} at {width}"
                # Check real computed token pairs against WCAG contrast thresholds, not a full accessibility certification.
                ratios=contrast(page)
                assert all(x["ratio"]>=x["min"] for x in ratios),(file,ratios)
                page.screenshot(path=str(out/f"{file[:-5]}-{width}x{height}-light.png"),full_page=True)
                checks.append({"page":file,"width":width,"height":height,"theme":"light","contrast":ratios})
                if file in ("index.html","library.html","workspace.html") and width in (360,1440):
                    page.evaluate("document.documentElement.style.fontSize='200%'")
                    # Check that essential navigation and the main landmark remain present at enlarged type.
                    assert page.locator("main").is_visible()
                    assert page.locator(".app-nav").is_visible()
                    page.screenshot(path=str(out/f"{file[:-5]}-{width}-text200.png"),full_page=True)
                    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth+2"),f"200% text overflow: {file} at {width}"
                    checks.append({"page":file,"width":width,"textScale":200,"overflow":False,"check":"reflow passed"})
            page.close()
        (out/"qa-results.json").write_text(json.dumps(checks,indent=2),encoding="utf-8")
        print(f"UX QA: {len(checks)} recorded cases; light/dark responsive and token contrast checks passed.")
        browser.close()
finally:server.shutdown()
