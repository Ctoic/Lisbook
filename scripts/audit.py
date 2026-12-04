from pathlib import Path
import json
import re

root = Path(__file__).resolve().parents[1]
books = json.loads((root / "data/books.json").read_text(encoding="utf-8"))
assert len(books) == 11
assert len({b["id"] for b in books}) == len(books)
assert all(b["availability"] == "metadata-only" and not b["chapters"] for b in books)
assert not any(p.is_file() for p in (root / "audio").rglob("*")), "Unverified audio must not be bundled"
for p in root.rglob("*"):
    if not p.is_file() or ".git" in p.parts or p.suffix not in {".js", ".html", ".json"}:
        continue
    content = p.read_text(encoding="utf-8", errors="replace")
    assert not re.search(r"AIza[0-9A-Za-z_-]{30,}", content), f"Possible Google API key: {p}"
    assert "generativelanguage.googleapis.com" not in content, f"Client Gemini call: {p}"
for name in ("gd", "pbd", "fs", "adventures", "rdpd"):
    assert "rights have not been verified" in (root / (name + ".html")).read_text()
assert "createObjectURL" in (root / "player.js").read_text()
assert "fetch(" not in (root / "player.js").read_text()
assert "innerHTML" not in (root / "explore.js").read_text()
assert "getUserMedia" not in (root / "scan.js").read_text()
print("Phase 1 static checks passed")
