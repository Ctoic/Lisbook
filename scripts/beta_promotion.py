"""Check exact prerelease draft identity and asset bytes before promotion.

No private keys and no network access. The caller verifies provenance and the
independent signed manifest separately; this module rejects draft substitution.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path
from release_manifest import ASSETS, MANIFEST, SIGNATURE, release_channel

NAMES = set(ASSETS + (MANIFEST, SIGNATURE))

def snapshot(release, version, sha, directory):
    if release_channel(version) != "beta" or not re.fullmatch(r"[a-f0-9]{40}", sha):
        raise ValueError("Expected exact beta version and commit")
    if (release.get("tag_name") != "v" + version
            or release.get("target_commitish") != sha
            or release.get("draft") is not True
            or release.get("prerelease") is not True
            or type(release.get("id")) is not int or release["id"] <= 0):
        raise ValueError("Not the requested signed beta draft")
    found = {}
    for asset in release.get("assets", []):
        name = asset.get("name")
        if name not in NAMES or name in found or asset.get("state") != "uploaded":
            raise ValueError("Unexpected, duplicate or incomplete release asset")
        path = directory / name
        if path.is_symlink() or not path.is_file():
            raise ValueError("Missing local asset")
        size = path.stat().st_size
        if not 0 < size <= 200 * 1024 * 1024 or asset.get("size") != size:
            raise ValueError("Asset size mismatch")
        with path.open("rb") as stream:
            digest = "sha256:" + hashlib.file_digest(stream, "sha256").hexdigest()
        if asset.get("digest") != digest or type(asset.get("id")) is not int or asset["id"] <= 0:
            raise ValueError("Asset digest or identity mismatch")
        found[name] = {"id": asset["id"], "size": size, "digest": digest}
    if set(found) != NAMES or {p.name for p in directory.iterdir()} != NAMES:
        raise ValueError("Incomplete or unexpected draft inventory")
    return {"id": release["id"], "tag": release["tag_name"], "commit": sha, "assets": found}

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("metadata", type=Path)
    p.add_argument("version")
    p.add_argument("commit")
    p.add_argument("directory", type=Path)
    a = p.parse_args()
    print(json.dumps(snapshot(json.loads(a.metadata.read_text()), a.version, a.commit, a.directory), sort_keys=True))

if __name__ == "__main__":
    main()
