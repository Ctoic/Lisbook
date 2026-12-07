from pathlib import Path
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from functools import partial
from threading import Thread
from io import BytesIO
from time import monotonic, sleep
import wave
import base64
import os
import tempfile
from playwright.sync_api import sync_playwright, expect

ROOT = Path(__file__).resolve().parents[1]

def wav(seconds=2):
    data = BytesIO()
    with wave.open(data, "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(8000)
        f.writeframes(b"\x00\x00" * (8000 * seconds))
    return data.getvalue()

def wait_until(predicate, timeout=10):
    deadline = monotonic() + timeout
    while monotonic() < deadline:
        if predicate():
            return
        sleep(0.05)
    raise AssertionError("Timed out waiting for browser media state")

server = ThreadingHTTPServer(("127.0.0.1", 0), partial(SimpleHTTPRequestHandler, directory=str(ROOT / "web-dist" if (ROOT / "web-dist/index.html").is_file() else ROOT)))
thread = Thread(target=server.serve_forever, daemon=True)
thread.start()
base = f"http://127.0.0.1:{server.server_port}"
try:
    with sync_playwright() as p:
        browser = p.chromium.launch()
        for width, height in [(1280, 800), (768, 1024), (360, 800), (320, 640)]:
            context = browser.new_context(locale="fr-FR",viewport={"width": width, "height": height})
            errors, external = [], []
            def route_request(route):
                if route.request.url.startswith(base + "/") or route.request.url.startswith("blob:"):
                    route.continue_()
                else:
                    external.append(route.request.url)
                    route.abort()
            context.route("**/*", route_request)
            page = context.new_page()
            # Actual browser-rendered review screenshots; no user files or personal data.
            def capture(name):
                if width not in (1280, 360):
                    return
                folder = ROOT / "review-screenshots"
                folder.mkdir(exist_ok=True)
                shot = page.screenshot(path=str(folder / f"{name}-{width}.jpg"), type="jpeg", quality=45, animations="disabled")
                if os.getenv("CI"):
                    print(f"VISUAL_REVIEW {name}-{width} {base64.b64encode(shot).decode()}", flush=True)
            page.on("pageerror", lambda error: errors.append(str(error)))
            for path in ("index.html", "about.html", "faq.html", "contact.html", "profile.html", "scan.html", "pages/login.html", "pages/signup.html", "gd.html", "pbd.html", "fs.html", "adventures.html", "rdpd.html"):
                assert page.goto(base + "/" + path).ok, path
                expect(page.locator("h1")).to_be_visible()
                assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), path
                assert page.locator("form").count() == 0
                if path == "index.html":
                    capture("home")
                    page.keyboard.press("Tab")
                    expect(page.locator(".skip-link")).to_be_focused()
                    assert page.locator(".skip-link").evaluate("(e) => getComputedStyle(e).outlineStyle") != "none"
            if width<=760:
                page.goto(base+"/index.html")
                expect(page.locator(".app-nav")).to_be_visible()
                assert page.locator(".app-nav").evaluate("(e)=>getComputedStyle(e).position")== "fixed"
                expect(page.locator(".app-nav").get_by_role("link", name="Découvrir", exact=True)).to_have_attribute("href","online.html")
            page.goto(base + "/workspace.html")
            expect(page.locator("#web-mode")).to_be_visible()
            expect(page.locator("#native-mode")).to_be_hidden()
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
            page.goto(base + "/explore.html")
            expect(page.locator("#book-container article")).to_have_count(11)
            expect(page.locator("#book-container article").filter(has_text="1984").locator(".book-motif")).to_have_text("1984")
            capture("catalogue")
            assert page.locator("nav a[aria-current=page]").count() == 1
            page.locator("#search").fill("Frankenstein")
            expect(page.locator("#book-container article")).to_have_count(1)
            page.locator("#search").fill("no-such-book")
            expect(page.locator("#book-container article")).to_have_count(0)
            expect(page.locator("#empty-state")).to_be_visible()
            page.locator("#search").fill("")
            page.locator("#genre").select_option("Fiction")
            expect(page.locator("#book-container article")).not_to_have_count(0)
            page.locator("#genre").select_option("")
            expect(page.locator("#book-container article")).to_have_count(11)
            expect(page.locator("#empty-state")).to_be_hidden()
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
            # Treat catalogue text as text, not executable markup.
            payload = [{"id": "test", "title": "<img src=x onerror=alert(1)>", "author": "Test", "genre": "Test", "description": "<script>throw Error('injected')</script>"}]
            page.route("**/data/books.json", lambda route: route.fulfill(json=payload))
            page.reload()
            expect(page.locator("#book-container article")).to_have_count(1)
            expect(page.locator("#book-container h2")).to_have_text("<img src=x onerror=alert(1)>")
            assert page.locator("#book-container img, #book-container script").count() == 0
            page.unroute("**/data/books.json")
            page.goto(base + "/library.html")
            expect(page.locator("#library-count")).to_have_text("0 / 0 éléments")
            page.locator("#toggle-import").click()
            expect(page.locator("#add-book")).to_be_disabled()
            page.locator("#book-title").fill("Test audiobook")
            page.locator("#book-author").fill("Test author")
            page.locator("#book-collection").fill("Science")
            page.locator("#book-files").set_input_files({"name":"library.wav","mimeType":"audio/wav","buffer":wav()})
            page.locator("#add-book").click()
            expect(page.locator("#library-books article")).to_have_count(1)
            page.reload()
            expect(page.locator("#library-books article")).to_have_count(1)
            page.get_by_role("button", name="Ajouter aux favoris").click()
            expect(page.get_by_role("button", name="Retirer des favoris")).to_have_attribute("aria-pressed","true")
            page.locator("#library-filter").select_option("favorites")
            expect(page.locator("#library-books article")).to_have_count(1)
            page.locator("#library-search").fill("not found")
            expect(page.locator("#library-empty")).to_be_visible()
            page.locator("#library-search").fill("Science")
            expect(page.locator("#library-books article")).to_have_count(1)
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
            capture("library")
            page.get_by_role("link",name="Écouter").click()
            expect(page.locator("#player-status")).to_have_text("library.wav")
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.readyState >= 1"))
            assert page.locator("audio").evaluate("(a) => a.duration") == 2
            page.goto(base + "/library.html")
            expect(page.locator("#library-books article")).to_have_count(1)
            page.locator("#library-books summary").click()
            page.get_by_role("button", name="Supprimer la copie", exact=True).click()
            page.get_by_role("dialog").get_by_role("button", name="Supprimer", exact=True).click()
            expect(page.locator("#library-books article")).to_have_count(0)
            page.reload()
            expect(page.locator("#library-count")).to_have_text("0 / 0 éléments")
            page.goto(base + "/player.html")
            if width <= 820:
                assert page.locator("#keyboard-player").bounding_box()["y"] < page.locator("#files").bounding_box()["y"]
            capture("player")
            assert page.locator("nav a[aria-current=page]").count() == 1
            expect(page.locator("#next")).to_be_disabled()
            expect(page.locator("#rewind")).to_be_disabled()
            expect(page.locator("#forward")).to_be_disabled()
            data = wav()
            page.locator("#files").set_input_files([
                {"name": "chapter-1.wav", "mimeType": "audio/wav", "buffer": data},
                {"name": "chapter-2.wav", "mimeType": "audio/wav", "buffer": data},
            ])
            expect(page.locator("#tracks option")).to_have_count(2)
            expect(page.locator("#player-status")).to_have_text("chapter-1.wav")
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.readyState >= 1"))
            assert page.locator("audio").evaluate("(a) => a.duration") == 2
            expect(page.locator("#playback-time")).to_have_text("0:00 / 0:02")
            page.locator("#forward").click()
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.currentTime >= 1.99"))
            page.locator("#rewind").click()
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.currentTime == 0"))
            page.locator("#speed").select_option("1.5")
            assert page.locator("audio").evaluate("(a) => a.playbackRate") == 1.5
            page.locator("#next").click()
            expect(page.locator("#player-status")).to_have_text("chapter-2.wav")
            expect(page.locator("#next")).to_be_disabled()
            page.locator("#previous").click()
            expect(page.locator("#player-status")).to_have_text("chapter-1.wav")
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.readyState >= 1"))
            page.locator("audio").evaluate("(a) => a.play()")
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.currentTime > 0"))
            expect(page.locator("#player-status")).to_have_text("chapter-2.wav", timeout=10000)
            page.locator("#queue-up").click()
            expect(page.locator("#tracks option").first).to_have_text("1. chapter-2.wav")
            expect(page.locator("#player-status")).to_have_text("chapter-2.wav")
            page.locator("#queue-remove").click()
            expect(page.locator("#tracks option")).to_have_count(1)
            expect(page.locator("#player-status")).to_have_text("chapter-1.wav")
            page.locator("#queue-clear").click()
            expect(page.locator("#tracks")).to_be_disabled()
            # Stable local file metadata across reloads.
            with tempfile.TemporaryDirectory() as folder:
                fixture = Path(folder) / "resume.wav"
                fixture.write_bytes(data)
                page.locator("#files").set_input_files(str(fixture))
                wait_until(lambda: page.locator("audio").evaluate("(a) => a.readyState >= 1"))
                page.locator("#speed").select_option("1.25")
                page.locator("audio").evaluate("(a) => { a.currentTime = 1; }")
                wait_until(lambda: page.locator("audio").evaluate("(a) => !a.seeking && a.currentTime >= 0.99"))
                page.reload()
                expect(page.locator("#speed")).to_have_value("1.25")
                expect(page.locator("#tracks")).to_be_disabled()
                page.locator("#files").set_input_files(str(fixture))
                wait_until(lambda: page.locator("audio").evaluate("(a) => a.currentTime >= 0.99"))
                expect(page.locator("#resume-status")).to_contain_text("Reprise")
                page.locator("#forget-progress").click()
                expect(page.locator("#remember-position")).not_to_be_checked()
                page.reload()
                expect(page.locator("#remember-position")).not_to_be_checked()
                page.locator("#files").set_input_files(str(fixture))
                wait_until(lambda: page.locator("audio").evaluate("(a) => a.readyState >= 1"))
                assert page.locator("audio").evaluate("(a) => a.currentTime") == 0
                page.locator("#queue-clear").click()
            # Comfort features: actual media, keyboard scoped to the panel, timer clock advanced.
            page.locator("#files").set_input_files({"name":"comfort.wav","mimeType":"audio/wav","buffer":wav(60)})
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.readyState >= 1"))
            page.locator("#keyboard-player").focus()
            page.keyboard.press("l")
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.currentTime >= 29.9"))
            page.keyboard.press("j")
            wait_until(lambda: page.locator("audio").evaluate("(a) => 14.9 <= a.currentTime <= 15.1"))
            page.keyboard.press("k")
            wait_until(lambda: page.locator("audio").evaluate("(a) => !a.paused"))
            page.keyboard.press("k")
            wait_until(lambda: page.locator("audio").evaluate("(a) => a.paused"))
            if page.locator("#media-controls").is_enabled():
                assert page.evaluate("() => navigator.mediaSession.metadata.title") == "comfort.wav"
                page.locator(".player-options summary").click()
                page.locator("#media-controls").uncheck()
                assert page.evaluate("() => navigator.mediaSession.metadata") is None
            page.clock.install()
            page.locator(".sleep-panel summary").click()
            page.locator("#sleep-minutes").select_option("5")
            page.locator("#sleep-start").click()
            expect(page.locator("#sleep-status")).to_have_text("Minuterie active")
            page.locator("#sleep-cancel").click()
            expect(page.locator("#sleep-status")).to_have_text("Minuterie arrêtée")
            page.locator("#audio").evaluate("(a) => a.play()")
            page.locator("#sleep-start").click()
            page.clock.fast_forward(301000)
            expect(page.locator("#sleep-status")).to_contain_text("Lecture en pause")
            assert page.locator("audio").evaluate("(a) => a.paused")
            page.locator("#queue-clear").click()
            expect(page.locator("#tracks")).to_be_disabled()
            expect(page.locator("#rewind")).to_be_disabled()
            expect(page.locator("#playback-state")).to_have_text("Inactif")
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
            assert not errors, errors
            assert not external, external
            print(f"Browser scenarios passed: {width}x{height}")
            context.close()
        # Opt-in shell cache: separate context with service workers permitted.
        offline_context=browser.new_context(locale="fr-FR")
        offline_page=offline_context.new_page()
        offline_page.goto(base+"/workspace.html")
        offline_page.locator("#offline-enable").click()
        expect(offline_page.locator("#offline-status")).to_contain_text("Cache hors ligne prêt", timeout=35000)
        offline_context.set_offline(True)
        assert offline_page.goto(base+"/player.html").ok
        expect(offline_page.locator("#files")).to_be_visible()
        assert offline_page.goto(base+"/explore.html").ok
        expect(offline_page.locator("#book-container article")).to_have_count(11)
        offline_context.set_offline(False)
        offline_page.goto(base+"/workspace.html")
        offline_page.locator("#offline-disable").click()
        expect(offline_page.locator("#offline-status")).to_contain_text("Cache hors ligne effacé")
        offline_context.close()
        # Exercise workspace UI with mocked native boundary, not a native integration test.
        mocked=browser.new_context(locale="fr-FR",viewport={"width":360,"height":800})
        mocked.add_init_script("""(() => {
          const data=[{id:7,root_id:1,relative:'Audiobooks/Chapter 2.wav',kind:'audio',bytes:16000,available:true,favorite:false,collection:'',note:'',position:0},{id:8,root_id:1,relative:'Audiobooks/Chapter 10.wav',kind:'audio',bytes:16000,available:true,favorite:false,collection:'',note:'',position:0}];
          let roots=[];
          window.__TAURI__={core:{convertFileSrc:()=>'',invoke:async(cmd,args={})=>{
            if(cmd==='library_roots')return roots;
            if(cmd==='library_items')return roots.length?data:[];
            if(cmd==='choose_root'){roots=[{id:1,path:'Test library',mode:args.mode,online:true}];return 1;}
            if(cmd==='library_scan')return data.length;
            if(cmd==='save_annotation'){Object.assign(data.find(x=>x.id===args.id),args);return null;}
            throw Error('Unexpected command '+cmd);
          }}};
        })()""")
        mp=mocked.new_page()
        mp.goto(base+"/workspace.html")
        expect(mp.locator("#native-mode")).to_be_visible()
        mp.locator("#managed").click()
        expect(mp.locator("#workspace-count")).to_contain_text("2 fichiers")
        # Natural order uses original paths; the visible title omits the path and extension.
        headings=mp.locator(".workspace-item h3")
        expect(headings).to_have_text(["Chapter 2","Chapter 10"])
        expect(headings.nth(0)).to_have_attribute("title","Audiobooks/Chapter 2.wav")
        expect(headings.nth(1)).to_have_attribute("title","Audiobooks/Chapter 10.wav")
        mp.get_by_role("button",name="☆ Modifier les informations").first.click()
        mp.locator("#edit-favorite").check()
        mp.locator("#edit-collection").fill("Science")
        mp.locator("#edit-note").fill("Personal note")
        mp.locator("#save-note").click()
        expect(mp.locator("#workspace-status")).to_have_text("Informations enregistrées.")
        mp.locator("#workspace-filter").select_option("favorites")
        expect(mp.locator(".workspace-item")).to_have_count(1)
        assert mp.evaluate("document.documentElement.scrollWidth <= innerWidth")
        mocked.close()
        browser.close()
finally:
    server.shutdown()
    server.server_close()
