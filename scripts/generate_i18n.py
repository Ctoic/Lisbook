"""Regenerate the tracked local-only catalogue from the shared FR/EN sources."""
import json
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
source = {lang: json.loads((ROOT / "i18n" / f"{lang}.json").read_text(encoding="utf-8")) for lang in ("fr", "en")}
content = '"use strict";\n// Generated from i18n/fr.json and i18n/en.json; validated by CI.\nwindow.LisbookCatalogue=Object.freeze(' + json.dumps(source, ensure_ascii=False, separators=(",", ":")) + ');\n'
(ROOT / "i18n-catalogue.js").write_text(content, encoding="utf-8")
