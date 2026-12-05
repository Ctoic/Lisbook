"""CycloneDX lockfile inventory, not a claim of full binary composition.
Includes npm lock and, for Windows, Cargo lock; Android resolved runtime graph
is supplied separately by Gradle and included as a property. Build tools and OS
components are outside scope.
"""
import argparse,json,tomllib
from pathlib import Path
from urllib.parse import quote
ROOT=Path(__file__).resolve().parents[1]
p=argparse.ArgumentParser();p.add_argument("platform",choices=["android","windows"]);p.add_argument("output",type=Path);p.add_argument("--version",required=True);p.add_argument("--gradle-report",type=Path);a=p.parse_args()
components={}
def add(kind,name,version):
    ref=f"pkg:{kind}/{quote(name,safe='/')}@{quote(version,safe='')}"
    components[ref]={"type":"library","bom-ref":ref,"name":name,"version":version,"purl":ref}
npm=json.loads((ROOT/"desktop/package-lock.json").read_text(encoding="utf-8"))
for path,c in npm["packages"].items():
    if not path or c.get("dev") or not c.get("version"):continue
    add("npm",c.get("name") or path.split("node_modules/")[-1],c["version"])
if a.platform=="windows":
    for c in tomllib.loads((ROOT/"desktop/src-tauri/Cargo.lock").read_text(encoding="utf-8"))["package"]:
        if c.get("source","").startswith("registry+"):add("cargo",c["name"],c["version"])
props=[{"name":"lisbook:inventory:scope","value":"Conservative lockfile inventory; may include unused platform/optional dependencies; excludes OS and build-tool components."}]
if a.platform=="android":
    if not a.gradle_report:raise SystemExit("Android runtime dependency report required")
    report=a.gradle_report.read_text(encoding="utf-8")
    if "releaseRuntimeClasspath" not in report:raise SystemExit("Missing Gradle runtime report")
    import re
    # Gradle dependency tree includes requested versions and selected versions
    # after conflict resolution; keep the complete report as supporting evidence.
    for line in report.splitlines():
        m=re.search(r"(?:\+---|\\---) ([\w.-]+):([\w.-]+):([\w.+-]+)(?: -> ([\w.+-]+))?",line)
        if m:
            group,name,requested,selected=m.groups()
            add("maven",group+"/"+name,selected or requested)
    props.append({"name":"lisbook:gradle:releaseRuntimeClasspath","value":report})
bom={"bomFormat":"CycloneDX","specVersion":"1.5","version":1,"metadata":{"component":{"type":"application","name":"Lisbook "+a.platform,"version":a.version},"properties":props},"components":[components[k] for k in sorted(components)]}
a.output.write_text(json.dumps(bom,indent=2,sort_keys=True)+"\n",encoding="utf-8")
print("Generated dependency inventory:",len(components),"components")
