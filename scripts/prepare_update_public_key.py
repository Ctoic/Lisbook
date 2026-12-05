"""Maintainer-only: derive public trust anchor locally from a private Ed25519 PEM.

No secret is printed, copied into the checkout or uploaded. This does not
generate a key, replace an existing trust anchor, or configure GitHub secrets.
Run on the authorized maintainer's machine with Python 3 and OpenSSL 3.
"""
import argparse
import os
import subprocess
from pathlib import Path
from release_manifest import public_der

ROOT = Path(__file__).resolve().parents[1]

def prepare(private, output):
    private = private.resolve(strict=True)
    output = output.resolve()
    if private.is_relative_to(ROOT):
        raise ValueError("Private keys must be outside the repository")
    if output.is_relative_to(ROOT):
        raise ValueError("Use a separate review directory, not the checkout")
    if not private.is_file():
        raise ValueError("Expected a local private PEM file")
    pem = subprocess.run(
        ["openssl", "pkey", "-in", str(private), "-pubout"],
        check=True, stdout=subprocess.PIPE
    ).stdout
    if not pem.startswith(b"-----BEGIN PUBLIC KEY-----") or b"PRIVATE KEY" in pem:
        raise ValueError("Unexpected public key encoding")
    output.mkdir(parents=True, exist_ok=False)
    public = output / "update-root.pem"
    try:
        with public.open("xb") as stream:
            stream.write(pem)
        der = public_der(public)
        hex_file = output / "update-root.hex"
        with hex_file.open("x", encoding="ascii") as stream:
            stream.write(der[12:].hex() + "\n")
        pinned = ROOT / "security" / "update-root.hex"
        current = pinned.read_text().strip() if pinned.exists() else ""
        if current and current != der[12:].hex():
            raise ValueError("Existing trust anchor differs: explicit rotation review required")
    except Exception:
        for name in ("update-root.pem", "update-root.hex"):
            (output / name).unlink(missing_ok=True)
        output.rmdir()
        raise
    print("Public files prepared for review:", output)
    print("Only these PUBLIC files may be committed to security/.")
    print("Keep private PEM offline and use protected GitHub secret entry.")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("private_pem", type=Path)
    parser.add_argument("new_public_review_directory", type=Path)
    args = parser.parse_args()
    prepare(args.private_pem, args.new_public_review_directory)

if __name__ == "__main__":
    main()
