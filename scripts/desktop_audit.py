"""Check packaged assets and the least-privilege desktop foundation."""
import hashlib
import json
from pathlib import Path
from prepare_desktop import ASSETS, DEST, ROOT, prepare

prepare()
manifest = json.loads((DEST / "asset-manifest.json").read_text())
assert set(manifest) == set(ASSETS)
assert {p.relative_to(DEST).as_posix() for p in DEST.rglob("*") if p.is_file()} == set(ASSETS) | {"asset-manifest.json"}
for name, digest in manifest.items():
    assert hashlib.sha256((DEST / name).read_bytes()).hexdigest() == digest
    assert hashlib.sha256((ROOT / name).read_bytes()).hexdigest() == digest
config = json.loads((ROOT / "desktop/src-tauri/tauri.conf.json").read_text())
assert config["app"]["security"]["capabilities"] == []
assert config["app"]["withGlobalTauri"] is False
assert config["app"]["windows"] == []
assert config["bundle"]["active"] is False
assert "'unsafe-eval'" not in config["app"]["security"]["csp"]
assert "'unsafe-inline'" not in config["app"]["security"]["csp"]
cargo = (ROOT / "desktop/src-tauri/Cargo.toml").read_text()
assert "tauri-plugin-" not in cargo
rust = (ROOT / "desktop/src-tauri/src/main.rs").read_text()
assert "invoke_handler" not in rust and ".on_navigation(allowed_navigation)" in rust
print("Desktop asset parity, CSP and least-privilege foundation checks passed")
