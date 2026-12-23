"""Offline PDF engineering report: dependency-free writer (Helvetica, vector graphs)."""
import json
from .rootcause import LABELS
SEVC={"critical":(.7,0,0),"high":(.85,.25,0),"medium":(.75,.55,0),"low":(0,.4,.7),"informational":(.3,.3,.3),"insufficient_data":(.4,.4,.4)}
PAL=[(0,.4,.8),(.85,.4,0),(0,.55,.25),(.7,0,0),(.5,0,.6),(.4,.4,0)]
def wrap(t,n):
    out=[]
    for para in str(t).split("\n"):
        line=""
        for w in para.split(" "):
            while len(w)>n: out.append((line+" "+w[:n]).strip() if False else w[:n]); w=w[n:]
            if line and len(line)+len(w)+1>n: out.append(line); line=w
            else: line=f"{line} {w}" if line else w
        out.append(line)
    return out
def esc(t): return t.encode("latin-1","replace").decode("latin-1").replace("\\","\\\\").replace("(","\\(").replace(")","\\)")
class Pdf:
    W,H,M=595,842,50
    def __init__(s): s.pages=[[]]; s.y=s.H-s.M
    def need(s,h):
        if s.y-h<s.M+18: s.pages.append([]); s.y=s.H-s.M
    def op(s,x): s.pages[-1].append(x)
    def text(s,t,size=9,bold=False,color=(0,0,0),indent=0,gap=3):
        n=int((s.W-2*s.M-indent)/(size*(.56 if bold else .5)))
        for ln in wrap(t,n):
            s.need(size+gap); s.y-=size+gap
            s.op(f"BT /F{2 if bold else 1} {size} Tf {color[0]} {color[1]} {color[2]} rg {s.M+indent} {s.y:.1f} Td ({esc(ln)}) Tj ET")
    def h(s,t,size=13): s.y-=6; s.text(t,size,True,(0,.2,.4))
    def graph(s,title,series,hgt=90):
        s.need(hgt+34); s.text(title,8,True); x0=s.M; w=s.W-2*s.M; y1=s.y; y0=y1-hgt; s.y=y0-4
        pts=[p for _,t,v in series for p in zip(t,v)]
        if not pts: return
        t0=min(p[0] for p in pts); t1=max(p[0] for p in pts) or 1; v0=min(p[1] for p in pts); v1=max(p[1] for p in pts)
        if t1==t0: t1=t0+1
        if v1==v0: v1=v0+1
        s.op(f"0.6 G 0.5 w {x0} {y0:.1f} {w} {hgt} re S")
        for i,(n,t,v) in enumerate(series):
            c=PAL[i%6]; step=max(1,len(t)//400); P=list(zip(t,v))[::step]
            s.op(f"{c[0]} {c[1]} {c[2]} RG 0.8 w "+" ".join(f"{x0+(a-t0)/(t1-t0)*w:.1f} {y0+(b-v0)/(v1-v0)*hgt:.1f} {'m' if k==0 else 'l'}" for k,(a,b) in enumerate(P))+" S")
        s.op(f"BT /F1 6 Tf 0 0 0 rg {x0+2} {y0-7:.1f} Td ({v0:.4g} .. {v1:.4g} | t {t0:.1f}-{t1:.1f} s) Tj ET")
        s.text("  ".join(n for n,_,_ in series),6,color=(.2,.2,.2))
    def build(s,footer):
        objs=[b"<</Type/Catalog/Pages 2 0 R>>",None,b"<</Type/Font/Subtype/Type1/BaseFont/Helvetica/Encoding/WinAnsiEncoding>>",b"<</Type/Font/Subtype/Type1/BaseFont/Helvetica-Bold/Encoding/WinAnsiEncoding>>"]
        kids=[]; N=len(s.pages)
        for i,p in enumerate(s.pages):
            p=p+[f"BT /F1 7 Tf 0.3 0.3 0.3 rg {s.M} 28 Td ({esc(footer)} | Page {i+1} of {N}) Tj ET"]
            c="\n".join(p).encode("latin-1","replace"); kids.append(f"{5+2*i} 0 R")
            objs.append(f"<</Type/Page/Parent 2 0 R/MediaBox[0 0 {s.W} {s.H}]/Resources<</Font<</F1 3 0 R/F2 4 0 R>>>>/Contents {6+2*i} 0 R>>".encode())
            objs.append(b"<</Length %d>>\nstream\n"%len(c)+c+b"\nendstream")
        objs[1]=f"<</Type/Pages/Kids[{' '.join(kids)}]/Count {N}>>".encode()
        out=b"%PDF-1.4\n"; off=[]
        for i,o in enumerate(objs,1): off.append(len(out)); out+=b"%d 0 obj\n"%i+o+b"\nendobj\n"
        x=len(out); out+=b"xref\n0 %d\n0000000000 65535 f \n"%(len(objs)+1)+b"".join(b"%010d 00000 n \n"%o for o in off)
        return out+b"trailer\n<</Size %d/Root 1 0 R>>\nstartxref\n%d\n%%%%EOF"%(len(objs)+1,x)
def fmt(v): return "unavailable" if v is None else v
def make_pdf(bundle,generated):
    r=bundle["report"]; t0=bundle.get("t0_s",0.0); ts=lambda us: "unavailable" if us is None else f"{us/1e6-t0:.2f} s"
    P=Pdf(); fw=r["firmware"]; q=r["quality"]; fs=[f for m in r["diagnostics"] for f in m["findings"]]
    P.y-=120; P.text("UAV Log Intelligence",26,True,(0,.2,.4)); P.text("Engineering Flight-Log Investigation Report",15,True)
    P.text(f"Vehicle: {fmt(fw['vehicle'])}   Firmware: {fmt(fw['version'])}\nLog SHA-256: {r['file']['sha256']}\nReport generated (UTC): {generated}\nAuthor: Mr. Dynamo",10)
    P.text("Measured facts, engineering interpretations and recommendations are labelled separately. Findings are evidence-based observations from a deterministic rule engine, not confirmed faults. Unavailable data is shown as unavailable.",9,color=(.3,.3,.3))
    P.pages.append([]); P.y=P.H-P.M
    P.h("1. Flight identification and log information")
    P.text(f"Vehicle type: {fmt(fw['vehicle'])} (identification: {fw['certainty']})\nFirmware: {fmt(fw['version'])}; frame text: {', '.join(fw['frame']) or 'unavailable'}\nFile size: {r['file']['size_bytes']} bytes\nLog time span: {fmt(None if r['duration_s'] is None else round(r['duration_s'],1))} s (log duration, not flight time)")
    P.h("2. Data quality"); P.text(f"Status: {q['status']}; records: {q['records']}; skipped bytes: {q['skipped_bytes']}; truncated: {q['truncated']}\nWarnings: {'; '.join(q['warnings']) or 'none'}\nBIN files carry no checksum: silent corruption cannot be excluded.")
    P.h("3. Flight summary and phase timeline")
    ev=sorted(r["events"],key=lambda e:e["time_us"]); P.text("Phases identified: prearm / armed / disarmed only (finer phases are not identified).")
    P.text("\n".join(f"{ts(e['time_us'])}  {e['type']}" for e in ev) or "No arm/disarm events recorded.")
    P.text("Flight modes: "+("; ".join(f"{ts(m['time_us'])} {m['name'] or m['number']}" for m in r["modes"]) or "unavailable"))
    P.h("4. Diagnostic overview")
    cnt={}
    for f in fs: cnt[f["severity"]]=cnt.get(f["severity"],0)+1
    P.text(f"Total findings: {len(fs)} ("+", ".join(f"{k} {v}" for k,v in sorted(cnt.items()))+")")
    P.text("\n".join(f"{m['module']}: {m['status']}"+(f" ({m['reason']})" if m.get("reason") else "") for m in r["diagnostics"]))
    if not fs: P.text("No findings were raised by the implemented rules. This does not establish that the aircraft or flight was healthy.",9,True)
    P.h("5. Findings (critical and high first)")
    for f in sorted(fs,key=lambda f:(["critical","high","medium","low","informational","insufficient_data"].index(f["severity"]),f["start_us"])):
        P.text(f"[{f['severity'].upper()}] {f['title']}  ({f['id']})",10,True,SEVC[f["severity"]])
        P.text(f"MEASURED: {f['measured']['value']} {f['measured']['unit']} at {ts(f['start_us'])}, until {ts(f['end_us'])}; phase {f['phase']}; {f['messages'][0]}.{f['fields'][0]} (criterion: {f['criterion']}). Threshold source: {f['threshold_source']} (verified: {f['source_verified']}; heuristic: {f['heuristic']}).",indent=8)
        P.text(f"INTERPRETATION: {f['explanation']} Possible causes: {'; '.join(f['potential_causes'])}. Alternatives: {'; '.join(f['alternative_explanations'])}. Contradictory evidence: {'; '.join(f['contradictory_evidence'])}. Confidence {f['confidence']['level']} ({'; '.join(f['confidence']['reasons'])}).",indent=8)
        P.text(f"RECOMMENDED: {f['recommended_action']} Validation: {f['validation_procedure']}",indent=8,gap=5)
    P.h("6. Relevant graphs")
    for g,ss in list(bundle.get("channels",{}).items())[:12]:
        P.graph(g,[(s["name"],s["t"],s["v"]) for s in ss[:4]])
    if not bundle.get("channels"): P.text("Graph data unavailable.")
    P.h("7. Root-cause investigation")
    for i in r["investigations"]:
        P.text(f"{i['id']}: {i['title']}",10,True); P.text(f"Primary observation: {i['primary_observation']}",indent=8)
        for h in i["hypotheses"]:
            P.text(f"[{h['label']}] {h['hypothesis']}",9,True,indent=8)
            P.text("Supporting: "+("; ".join(x["observation"] for x in h["supporting"]) or "none")+"\nContradicting: "+("; ".join(x["observation"] for x in h["contradicting"]) or "none")+"\nMissing: "+("; ".join(h["missing_information"]) or "none"),indent=16)
        P.text("Timeline: "+"; ".join(f"{ts(x['time_us'])} {x['text']}" for x in i["timeline"]),indent=8); P.text("Next: "+i["recommended_next_investigation"],indent=8)
    if not r["investigations"]: P.text("No investigation was triggered.")
    P.text("Label meanings: "+" ".join(f"{k}: {v}" for k,v in LABELS.items()),7,color=(.3,.3,.3))
    P.h("8. Parameter observations")
    for p in r["parameter_observations"]: P.text(f"{p['name']}: recorded value {fmt(p['recorded_value'])} ({p['value_status']}); {p['relevance']}. Metadata: {p['metadata']['status']}. No value proposed.")
    if not r["parameter_observations"]: P.text("No parameters were linked to findings.")
    P.h("9. Corrective actions and retest")
    for c in r["recommendations"]: P.text(f"[{c['category']}] {c['title']} - addresses {', '.join(c['addresses'])}\nReason: {c['reason']}. Expected: {c['expected_result']}. Risk: {c['risk_or_limitation']}. Verify: {c['verification']}. Specialist inspection: {'yes' if c['specialist_inspection'] else 'no'}.",indent=8)
    P.h("10. Data limitations")
    P.text("\n".join(f"{m['module']}: "+"; ".join(m["limitations"]) for m in r["diagnostics"] if m["limitations"]) or "none recorded")
    P.h("11. References and versions")
    P.text("ArduPilot Copter documentation: Diagnosing some common problems using Logs (ardupilot.org/copter/docs/common-diagnosing-problems-using-logs.html). Thresholds marked heuristic are project-defined.\n"+f"Engine {r['engine_version']}; ruleset {r['ruleset_version']}; data contract {r['contract_version']}.")
    return P.build(f"UAV Log Intelligence | engine {r['engine_version']} ruleset {r['ruleset_version']} | {generated}")
def from_bundle_file(path,out,generated=None):
    import datetime
    g=generated or datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M")
    open(out,"wb").write(make_pdf(json.load(open(path)),g)); return out
