import copy
import hashlib
import tempfile
import unittest
from pathlib import Path
from beta_promotion import NAMES, snapshot

class BetaPromotionTest(unittest.TestCase):
    def test_exact_draft_and_tampering(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            assets = []
            for number, name in enumerate(sorted(NAMES), 1):
                data = name.encode()
                (directory / name).write_bytes(data)
                assets.append({"name":name,"id":number,"state":"uploaded","size":len(data),"digest":"sha256:"+hashlib.sha256(data).hexdigest()})
            sha = "a"*40
            release = {"id":12,"tag_name":"v1.0.0-rc.35","target_commitish":sha,"draft":True,"prerelease":True,"assets":assets}
            check = lambda value: snapshot(value,"1.0.0-rc.35",sha,directory)
            self.assertEqual(check(release)["id"],12)
            for key,value in [("draft",False),("prerelease",False),("target_commitish","b"*40),("tag_name","v1.0.0")]:
                bad = copy.deepcopy(release); bad[key]=value
                with self.assertRaises(ValueError): check(bad)
            for key,value in [("digest","sha256:"+"b"*64),("size",0),("state","new"),("name","unknown")]:
                bad=copy.deepcopy(release);bad["assets"][0][key]=value
                with self.assertRaises(ValueError):check(bad)
            bad=copy.deepcopy(release);bad["assets"].append(bad["assets"][0])
            with self.assertRaises(ValueError):check(bad)
            bad=copy.deepcopy(release);bad["assets"].pop()
            with self.assertRaises(ValueError):check(bad)
            path=directory/assets[0]["name"];path.write_bytes(b"tampered")
            with self.assertRaises(ValueError):check(release)
            path.write_bytes(assets[0]["name"].encode())
            (directory/"extra.txt").write_text("extra")
            with self.assertRaises(ValueError):check(release)

if __name__=="__main__":
    unittest.main()
