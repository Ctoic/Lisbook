"""Disposable Python-TUF repositories checked by native tough harness.
No production trust roots, keys or binaries are created by these tests.
"""
import hashlib,json,subprocess,sys,tempfile,shutil
from datetime import timedelta
from pathlib import Path
from tuf_repository import ROLES,TARGET_NAMES,keygen,bootstrap,prepare,renew,rotate_root,now
def main():
    executable=Path(sys.argv[1]).resolve()
    with tempfile.TemporaryDirectory() as tmp:
        d=Path(tmp);config={"public":{},"sign":{}}
        for role,(count,threshold) in ROLES.items():
            config["public"][role]=[];config["sign"][role]={}
            for n in range(count):
                k=d/f"{role}-{n}";keygen(k);p=k/"public.json";config["public"][role].append(str(p))
                if n<threshold:config["sign"][role][json.loads(p.read_text())["keyid"]]=str(k/"private.pem")
        root=d/"root.json";bootstrap(config,root)
        assets=d/"assets";assets.mkdir()
        for name in TARGET_NAMES:(assets/name).write_bytes(name.encode())
        first=d/"first";second=d/"second"
        prepare(root,config,assets,first)
        prepare(root,config,assets,second,first)
        def verify(repo,state,success=True,wrong=False,asset=TARGET_NAMES[0]):
            payload=(assets/asset).read_bytes()
            digest=hashlib.sha256(payload if not wrong else b"tampered").hexdigest()
            result=subprocess.run([str(executable),str(root),str(repo/"metadata"),str(state),asset,str(len(payload)),digest],capture_output=True,text=True,timeout=30)
            if (result.returncode==0)!=success:raise AssertionError(f"Unexpected verifier result: {result.stdout} {result.stderr}")
            print(("PASS accepted: " if success else "PASS rejected: ")+repo.name,flush=True)
        state=d/"state"
        verify(first,state)
        verify(second,state,asset=TARGET_NAMES[1])
        verify(first,state,False)
        verify(second,d/"bad-hash",False,wrong=True)
        expired=d/"expired";prepare(root,config,assets,expired,second,clock=now()-timedelta(days=2))
        verify(expired,d/"expired-state",False)
        broken=d/"broken";shutil.copytree(second,broken)
        p=broken/"metadata"/"targets.json";md=json.loads(p.read_text());md["signed"]["targets"][TARGET_NAMES[0]]["length"]+=1;p.write_text(json.dumps(md))
        verify(broken,d/"broken-state",False)
        refreshed=d/"refreshed";renew(root,config,second,refreshed);verify(refreshed,state)
        # Replace root keys while retaining both required signing thresholds.
        new_config=json.loads(json.dumps(config));new_config["sign"]["old_root"]=config["sign"]["root"]
        new_config["public"]["root"]=[];new_config["sign"]["root"]={}
        for n in range(3):
            k=d/f"new-root-{n}";keygen(k);p=k/"public.json";new_config["public"]["root"].append(str(p))
            if n<2:new_config["sign"]["root"][json.loads(p.read_text())["keyid"]]=str(k/"private.pem")
        root2=d/"2.root.json";rotate_root(root,new_config,root2)
        rotated=d/"rotated";renew(root2,new_config,refreshed,rotated)
        verify(rotated,state)
        print("PASS native TUF interop: acceptance, rollback, expiry, tampering, renewal and rotation")
if __name__=="__main__":main()
