"""Exercise a real Chromium old-to-new offline shell update without deleting local data."""
from pathlib import Path
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from functools import partial
from threading import Thread
import tempfile,shutil,re
from playwright.sync_api import sync_playwright,expect

ROOT=Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory() as tmp:
    root=Path(tmp)/"site";shutil.copytree(ROOT/"web-dist",root)
    server=ThreadingHTTPServer(("127.0.0.1",0),partial(SimpleHTTPRequestHandler,directory=str(root)))
    Thread(target=server.serve_forever,daemon=True).start()
    try:
        with sync_playwright() as p:
            browser=p.chromium.launch();context=browser.new_context(locale="fr-FR");page=context.new_page()
            base=f"http://127.0.0.1:{server.server_port}"
            page.goto(base+"/workspace.html")
            page.locator("#offline-enable").click()
            expect(page.locator("#offline-status")).to_contain_text("Cache hors ligne prêt",timeout=35000)
            page.wait_for_function("!!navigator.serviceWorker.controller")
            page.evaluate("""async()=>{localStorage.setItem('update-test','keep');await new Promise((resolve,reject)=>{const r=indexedDB.open('update-test',1);r.onupgradeneeded=()=>r.result.createObjectStore('data');r.onerror=reject;r.onsuccess=()=>{const db=r.result,t=db.transaction('data','readwrite');t.objectStore('data').put('keep','book');t.oncomplete=()=>{db.close();resolve();};t.onerror=reject;};});}""")
            second=context.new_page();second.goto(base+"/index.html")
            sw=root/"service-worker.js";old=sw.read_text();new=re.sub(r'const CACHE="lisbook-shell-[^"]+";', 'const CACHE="lisbook-shell-test-update";',old);assert new!=old;sw.write_text(new)
            page.locator("#update-check").click()
            expect(page.locator("#update-reload")).to_be_visible(timeout=35000)
            page.locator("#update-reload").click()
            expect(page.locator("#update-status")).to_contain_text("Fermez les autres onglets",timeout=15000)
            second.close()
            with page.expect_navigation(timeout=35000):page.locator("#update-reload").click()
            page.wait_for_function("!!navigator.serviceWorker.controller")
            assert page.evaluate("localStorage.getItem('update-test')")=="keep"
            assert page.evaluate("""()=>new Promise((resolve,reject)=>{const r=indexedDB.open('update-test',1);r.onerror=reject;r.onsuccess=()=>{const db=r.result,q=db.transaction('data').objectStore('data').get('book');q.onsuccess=()=>{db.close();resolve(q.result);};q.onerror=reject;};})""")=="keep"
            context.set_offline(True);page.goto(base+"/index.html");expect(page.locator("main")).to_be_visible()
            browser.close()
            print("PASS: waiting worker, multi-tab guard, explicit activation and IndexedDB/localStorage preservation")
    finally:server.shutdown()
