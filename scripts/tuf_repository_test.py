"""Integration tests against the official python-tuf client using disposable keys."""
import json,tempfile,unittest
from pathlib import Path
from datetime import timedelta
from tuf.api.exceptions import RepositoryError
from tuf_repository import ROLES,TARGET_NAMES,keygen,bootstrap,prepare,verify,now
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
            bad=d/"bad";prepare(root,config,assets,bad,second,clock=now()-timedelta(days=2))
            with self.assertRaises(RepositoryError):verify(root,bad,d/"expired")
            (second/"targets"/TARGET_NAMES[0]).write_bytes(b"modified")
            with self.assertRaises(RepositoryError):verify(root,second,d/"tampered")
            config["sign"]["targets"].pop(next(iter(config["sign"]["targets"])))
            with self.assertRaises(RepositoryError):prepare(root,config,assets,d/"threshold")
if __name__=="__main__":unittest.main()
