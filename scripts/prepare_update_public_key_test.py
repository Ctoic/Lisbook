import subprocess
import tempfile
import unittest
from pathlib import Path
from prepare_update_public_key import prepare, ROOT
from unittest.mock import patch
from release_manifest import public_der

class PublicKeyTest(unittest.TestCase):
    def test_public_derivation_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            key = folder / "private.pem"
            subprocess.run(["openssl","genpkey","-algorithm","ED25519","-out",str(key)],check=True)
            before = key.read_bytes()
            out = folder / "review"
            with patch("prepare_update_public_key.ROOT",folder/"checkout"):
                prepare(key,out)
            self.assertEqual((out/"update-root.hex").read_text().strip(),public_der(out/"update-root.pem")[12:].hex())
            self.assertEqual(key.read_bytes(),before)
            self.assertEqual({p.name for p in out.iterdir()},{"update-root.pem","update-root.hex"})
            with self.assertRaises(FileExistsError):
                prepare(key,out)
            with self.assertRaises(ValueError):
                prepare(key,ROOT/"security")
    def test_wrong_algorithm_refused(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder=Path(tmp);key=folder/"rsa.pem";out=folder/"review"
            subprocess.run(["openssl","genpkey","-algorithm","RSA","-pkeyopt","rsa_keygen_bits:2048","-out",str(key)],check=True,stderr=subprocess.DEVNULL)
            with self.assertRaises(ValueError):
                prepare(key,out)
            self.assertFalse(out.exists())

if __name__=="__main__":
    unittest.main()
