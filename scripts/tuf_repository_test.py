"""Integration tests against the official python-tuf client using disposable keys."""
import json,tempfile,unittest
from pathlib import Path
from datetime import timedelta
from tuf.api.exceptions import RepositoryError
from tuf_repository import ROLES,TARGET_NAMES,keygen,bootstrap,prepare,verify,now,rotate_root,renew
class TufTest(unittest.TestCase):
    def test_threshold_rollback_expiry_tamper(self):
        with tempfile.TemporaryDirectory() as t:
            d=Path(t);config={"public":{},"sign":{}}
            for role,(count,threshold) in ROLES.items():
                config["public"][role]=[];config["sign"][role]={}
                for n in range(count):
                    k=d/f"{role}-{n}";keygen(k);pub=k/"public.json"
                    config["public"][role].append(str(pub))
                    if n<threshold:config["sign"][role][json.loads(pub.read_text())["keyid"]]=str(k/"private.pem")
            root=d/"root.json";bootstrap(config,root)
            assets=d/"assets";assets.mkdir()
            for name in TARGET_NAMES:(assets/name).write_bytes(name.encode())
            first=d/"first";second=d/"second";state=d/"state"
            prepare(root,config,assets,first);verify(root,first,state)
            prepare(root,config,assets,second,first);verify(root,second,state)
            with self.assertRaises(RepositoryError):verify(root,first,state)
            refreshed=d/"refreshed";renew(root,config,second,refreshed);verify(root,refreshed,state)
            self.assertEqual((second/"metadata"/"targets.json").read_bytes(),(refreshed/"metadata"/"targets.json").read_bytes())
            with self.assertRaises(RepositoryError):verify(root,second,state)
            # A genuine root key rotation: keep other roles unchanged, replace
            # root keys, require both previous and new root thresholds.
            old_root=dict(config["sign"]["root"]);new_config=json.loads(json.dumps(config));new_config["sign"]["old_root"]=old_root
            new_config["public"]["root"]=[];new_config["sign"]["root"]={}
            for n in range(3):
                k=d/f"replacement-root-{n}";keygen(k);pub=k/"public.json";new_config["public"]["root"].append(str(pub))
                if n<2:new_config["sign"]["root"][json.loads(pub.read_text())["keyid"]]=str(k/"private.pem")
            new_root=d/"2.root.json";rotate_root(root,new_config,new_root)
            rotated=d/"rotated";renew(new_root,new_config,refreshed,rotated);verify(root,rotated,state)
            bad_rotation=json.loads(json.dumps(new_config));bad_rotation["sign"]["old_root"].pop(next(iter(bad_rotation["sign"]["old_root"])))
            with self.assertRaises(RepositoryError):rotate_root(root,bad_rotation,d/"bad-root.json")
            bad=d/"bad";prepare(root,config,assets,bad,second,clock=now()-timedelta(days=2))
            with self.assertRaises(RepositoryError):verify(root,bad,d/"expired")
            (second/"targets"/TARGET_NAMES[0]).write_bytes(b"modified")
            with self.assertRaises(RepositoryError):verify(root,second,d/"tampered")
            config["sign"]["targets"].pop(next(iter(config["sign"]["targets"])))
            with self.assertRaises(RepositoryError):prepare(root,config,assets,d/"threshold")
if __name__=="__main__":unittest.main()
