import sys, json, argparse
from .analysis import analyze_file
from .export import export
a=argparse.ArgumentParser(prog="uavlog"); a.add_argument("bin"); a.add_argument("--json"); a.add_argument("--db")
x=a.parse_args()
def p(f): print(f"\r{f:4.0%}",end="",file=sys.stderr)
r=export(x.bin,x.db,progress=p) if x.db else analyze_file(x.bin,progress=p)
print(file=sys.stderr)
if x.json: open(x.json,"w").write(json.dumps(r,indent=1))
else: print(json.dumps(r,indent=1))
