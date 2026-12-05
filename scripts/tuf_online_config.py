"""Build a temporary two-role config for the protected online renewal job.
Refuse other private keys. The main pinned root authorizes both online roles.
"""
import json,os,re
from pathlib import Path
from tuf.api.metadata import Metadata
from release_manifest import verify
def main():
    directory=Path(os.environ["TUF_SCRATCH"])
    version=os.environ["TUF_VERSION"]
    if not re.fullmatch(r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)",version):raise ValueError("Stable version required")
    targets=directory/"previous"/"targets"
    manifest=json.loads((targets/"release-manifest.json").read_text())
    verify(targets,version,manifest["source_commit"],Path("security/update-root.pem"))
    root=Metadata.from_file("security/tuf-root.json").signed
    roles={}
    for name in ("snapshot","timestamp"):
        role=root.roles[name]
        if role.threshold!=1 or len(role.keyids)!=1:raise ValueError("Online role must have a dedicated single key")
        roles[name]={role.keyids[0]:str(directory/(name+".pem"))}
    if set(roles["snapshot"]) & set(roles["timestamp"]):raise ValueError("Online roles share a key")
    (directory/"config.json").write_text(json.dumps({"sign":roles}))
if __name__=="__main__":main()
