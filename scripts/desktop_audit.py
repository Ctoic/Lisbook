"""Check packaged assets and the least-privilege desktop foundation."""
import hashlib
import json
from pathlib import Path
from prepare_desktop import ASSETS, DEST, ROOT, prepare

prepare()
manifest = json.loads((DEST / "asset-manifest.json").read_text())
vendor_assets={"vendor/pdf.mjs","vendor/pdf.worker.mjs","vendor/PDFJS-LICENSE.txt","icons/icon-192.png","icons/icon-512.png"}
assert set(manifest) == set(ASSETS) | vendor_assets
assert {p.relative_to(DEST).as_posix() for p in DEST.rglob("*") if p.is_file()} == set(ASSETS) | vendor_assets | {"asset-manifest.json"}
for name, digest in manifest.items():
    assert hashlib.sha256((DEST / name).read_bytes()).hexdigest() == digest
    if name in vendor_assets:
        continue
    if name not in ("workspace.html","reader.html","online.html"):
        assert hashlib.sha256((ROOT / name).read_bytes()).hexdigest() == digest
    else:
        assert "ipc: http://ipc.localhost" in (DEST / name).read_text(encoding="utf-8")
config = json.loads((ROOT / "desktop/src-tauri/tauri.conf.json").read_text())
assert config["app"]["security"]["capabilities"] == ["library-main"]
cap = json.loads((ROOT / "desktop/src-tauri/capabilities/library.json").read_text())
assert cap["windows"] == ["main"]
assert set(cap["permissions"]) == {"allow-choose-root","allow-library-roots","allow-library-scan","allow-library-items","allow-save-annotation","allow-save-progress","allow-export-metadata","allow-restore-metadata","allow-import-media","allow-open-document","allow-read-pdf","allow-epub-count","allow-epub-chapter","allow-online-catalogue","allow-online-chapter","allow-read-epub"}
version=config["version"]
assert json.loads((ROOT / "desktop/package.json").read_text())["version"] == version
assert json.loads((ROOT / "desktop/package-lock.json").read_text())["packages"][""]["version"] == version
assert version in (ROOT / "desktop/src-tauri/Cargo.toml").read_text()
assert version in (ROOT / "desktop/src-tauri/Cargo.lock").read_text()
assert f"Lisbook-{version}-x64-setup.exe" in (ROOT / "desktop/installer/lisbook.nsi").read_text()
assert f"Lisbook-{version}-x64-setup.exe" in (ROOT / ".github/workflows/desktop.yml").read_text()
assert config["app"]["withGlobalTauri"] is True
assert config["app"]["windows"] == []
assert config["bundle"]["active"] is False
assert "'unsafe-eval'" not in config["app"]["security"]["csp"]
assert "'unsafe-inline'" not in config["app"]["security"]["csp"]
cargo = (ROOT / "desktop/src-tauri/Cargo.toml").read_text()
assert "tauri-plugin-" not in cargo
rust = (ROOT / "desktop/src-tauri/src/main.rs").read_text()
assert "invoke_handler" in rust and ".on_navigation(allowed_navigation)" in rust
assert "register_uri_scheme_protocol" in rust
print("Desktop asset parity, CSP and least-privilege foundation checks passed")
