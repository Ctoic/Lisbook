"""Validate the shared translation source before generating platform resources."""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def unique_pairs(pairs):
    result = {}
    for key, value in pairs:
        assert key not in result, f"Duplicate translation key: {key}"
        result[key] = value
    return result

def read(locale):
    return json.loads((ROOT / "i18n" / f"{locale}.json").read_text(encoding="utf-8"), object_pairs_hook=unique_pairs)

fr, en = read("fr"), read("en")
assert fr.keys() == en.keys(), (fr.keys() - en.keys(), en.keys() - fr.keys())
for key in fr:
    assert re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", key), key
    for value in (fr[key], en[key]):
        assert isinstance(value, str) and value.strip(), key
    placeholders = lambda value: sorted(re.findall(r"\{[a-z][a-z0-9_]*\}", value))
    assert placeholders(fr[key]) == placeholders(en[key]), key
assert {"settings.language", "settings.theme_system", "settings.theme_light", "settings.theme_dark", "settings.reading_theme"} <= fr.keys()
print(f"Translation contract: {len(fr)} matching FR/EN keys")

# The tracked offline catalogue is deterministic and contains no extra language.
expected = '"use strict";\n// Generated from i18n/fr.json and i18n/en.json; validated by CI.\nwindow.LisbookCatalogue=Object.freeze(' + json.dumps({"fr": fr, "en": en}, ensure_ascii=False, separators=(",", ":")) + ');\n'
assert (ROOT / "i18n-catalogue.js").read_text(encoding="utf-8") == expected, "Regenerate the offline catalogue"
for name in ("index.html", "workspace.html", "library.html", "online.html", "reader.html", "player.html"):
    html = (ROOT / name).read_text(encoding="utf-8")
    assert 'src="i18n-catalogue.js"' in html and 'src="i18n.js"' in html, name
    used = re.findall(r'<!--i18n:([a-z0-9_.]+)-->|data-i18n-(?:text|aria-label|title|placeholder)="([a-z0-9_.]+)"', html)
    assert used, name
    assert all((a or b) in fr for a, b in used), name
