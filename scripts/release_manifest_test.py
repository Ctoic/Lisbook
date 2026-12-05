"""Ephemeral test keys only. Never use test keys to sign a real release."""
import tempfile, unittest, subprocess
from pathlib import Path
from release_manifest import ASSETS,sign,verify,release_channel
class ManifestTest(unittest.TestCase):
    def test_channel_policy(self):
        self.assertEqual(release_channel("1.0.0"),"stable")
        self.assertEqual(release_channel("1.0.0-rc.34"),"beta")
        for v in ("1.0.0-rc.0","1.0.0-rc.034","1.0.0-beta.1","1.0.0+build","v1.0.0"):
            with self.assertRaises(ValueError):release_channel(v)
    def test_tampering_and_wrong_key(self):
        with tempfile.TemporaryDirectory() as tmp:
            d=Path(tmp);private=d/"private.pem";public=d/"public.pem";other=d/"other.pem"
            subprocess.run(["openssl","genpkey","-algorithm","ED25519","-out",str(private)],check=True)
            subprocess.run(["openssl","pkey","-in",str(private),"-pubout","-out",str(public)],check=True)
            subprocess.run(["openssl","genpkey","-algorithm","ED25519","-out",str(d/"other-private.pem")],check=True)
            subprocess.run(["openssl","pkey","-in",str(d/"other-private.pem"),"-pubout","-out",str(other)],check=True)
            for name in ASSETS:(d/name).write_bytes(name.encode())
            sha="a"*40;sign(d,"1.0.0",sha,public,private);verify(d,"1.0.0",sha,public)
            with self.assertRaises(ValueError):verify(d,"1.0.1",sha,public)
            with self.assertRaises(ValueError):verify(d,"1.0.0","b"*40,public)
            with self.assertRaises(subprocess.CalledProcessError):verify(d,"1.0.0",sha,other)
            for name in ("android.sbom.cdx.json","windows.sbom.cdx.json"):
                inventory=d/name
                original=inventory.read_bytes()
                inventory.unlink()
                with self.assertRaises(ValueError):verify(d,"1.0.0",sha,public)
                inventory.write_bytes(b"replaced inventory")
                with self.assertRaises(ValueError):verify(d,"1.0.0",sha,public)
                inventory.write_bytes(original)
                verify(d,"1.0.0",sha,public)
            (d/ASSETS[0]).write_bytes(b"modified")
            with self.assertRaises(ValueError):verify(d,"1.0.0",sha,public)
            (d/ASSETS[0]).write_bytes(ASSETS[0].encode())
            sign(d,"1.0.0-rc.34",sha,public,private);verify(d,"1.0.0-rc.34",sha,public)
            with self.assertRaises(ValueError):verify(d,"1.0.0",sha,public)
            sig=d/"release-manifest.sig";s=sig.read_bytes();sig.write_bytes(bytes([s[0]^1])+s[1:])
            with self.assertRaises(subprocess.CalledProcessError):verify(d,"1.0.0-rc.34",sha,public)
if __name__=="__main__":unittest.main()
