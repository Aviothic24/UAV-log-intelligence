"""Offline PDF engineering report in the Yottec office report format (A4, margins/header/footer measured from the supplied .docx).
Standard Times fonts are used; Georgia is not embeddable, so headings use Times-Bold (documented limitation)."""
import json, zlib
from importlib.resources import files
from .rootcause import LABELS
from .engsum import engineering_summary
AUTHOR="Rohit Kumar Rathore"; EMAIL="RohitRathore.uavision@gmail.com"; COMPANY="YOTTEC SYSTEMS PVT LTD."; ROLE="UAV System Engineer"
NAVY=(.122,.165,.267); GREY=(.353,.384,.439)
SEVC={"critical":(.7,0,0),"high":(.85,.25,0),"medium":(.7,.5,0),"low":(0,.4,.7),"informational":(.3,.3,.3),"insufficient_data":(.4,.4,.4)}
PAL=[(0,.4,.8),(.85,.4,0),(0,.55,.25),(.7,0,0),(.5,0,.6),(.4,.4,0)]
def wrap(t,n):
    out=[]
    for para in str(t).split("\n"):
        line=""
        for w in para.split(" "):
            while len(w)>n: out.append(w[:n]); w=w[n:]
            if line and len(line)+len(w)+1>n: out.append(line); line=w
            else: line=f"{line} {w}" if line else w
        out.append(line)
    return out
def esc(t): return str(t).replace("\u2502","|").replace("\u2013","-").encode("latin-1","replace").decode("latin-1").replace("\\","\\\\").replace("(","\\(").replace(")","\\)")
def logo():
    p=files("uavlog").joinpath("assets"); m=json.loads(p.joinpath("logo.json").read_text())
    return m["w"],m["h"],p.joinpath("logo_rgb.z").read_bytes(),p.joinpath("logo_a.z").read_bytes()
class Pdf:
    W,H=595.28,841.89; L=45.35; R=45.35; TOP=76.55; BOT=65.2
    def __init__(s): s.pages=[[]]; s.y=s.H-s.TOP; s.cw=s.W-s.L-s.R
    def need(s,h):
        if s.y-h<s.BOT: s.pages.append([]); s.y=s.H-s.TOP
    def op(s,x): s.pages[-1].append(x)
    def text(s,t,size=9.5,bold=False,color=(0,0,0),indent=0,gap=2.5,x=None,width=None):
        n=int(((width or s.cw)-indent)/(size*(.5 if bold else .46)))
        for ln in wrap(t,n):
            s.need(size+gap); s.y-=size+gap
            s.op(f"BT /F{2 if bold else 1} {size} Tf {color[0]} {color[1]} {color[2]} rg {(x if x is not None else s.L)+indent:.1f} {s.y:.1f} Td ({esc(ln)}) Tj ET")
    def h(s,t,size=12): s.y-=7; s.need(30); s.text(t,size,True,NAVY); s.op(f"0.5 w {NAVY[0]} {NAVY[1]} {NAVY[2]} RG {s.L} {s.y-1:.1f} m {s.L+s.cw} {s.y-1:.1f} l S"); s.y-=2
    def table(s,head,rows,widths,size=8):
        tot=sum(widths); ws=[w*s.cw/tot for w in widths]
        def row(cells,fill,color,bold):
            lines=[wrap(c,int((w-6)/(size*(.5 if bold else .46)))) for c,w in zip(cells,ws)]; hgt=max(len(l) for l in lines)*(size+2)+4
            s.need(hgt); y1=s.y; s.y-=hgt; x=s.L
            for ls,w in zip(lines,ws):
                if fill: s.op(f"{fill[0]} {fill[1]} {fill[2]} rg {x:.1f} {s.y:.1f} {w:.1f} {hgt:.1f} re f")
                s.op(f"0.6 G 0.4 w {x:.1f} {s.y:.1f} {w:.1f} {hgt:.1f} re S")
                for k,l in enumerate(ls): s.op(f"BT /F{2 if bold else 1} {size} Tf {color[0]} {color[1]} {color[2]} rg {x+3:.1f} {y1-(k+1)*(size+2):.1f} Td ({esc(l)}) Tj ET")
                x+=w
        row(head,NAVY,(1,1,1),True)
        for i,r in enumerate(rows): row(r,(.95,.96,.98) if i%2 else None,(0,0,0),False)
        s.y-=6
    def image(s,x,ytop,w):
        lw,lh,_,_=logo(); hh=w*lh/lw; s.op(f"q {w:.1f} 0 0 {hh:.1f} {x:.1f} {ytop-hh:.1f} cm /Im1 Do Q"); return hh
    def graph(s,title,series,unit,hgt=88):
        s.need(hgt+40); s.text(f"{title}  [{unit or 'unit not recorded in log'}]",8.5,True); x0=s.L; w=s.cw; y1=s.y-2; y0=y1-hgt; s.y=y0-3
        pts=[p for _,t,v in series for p in zip(t,v)]
        if not pts: return
        t0=min(p[0] for p in pts); t1=max(p[0] for p in pts); v0=min(p[1] for p in pts); v1=max(p[1] for p in pts)
        t1=t1 if t1>t0 else t0+1; v1=v1 if v1>v0 else v0+1
        s.op(f"0.6 G 0.5 w {x0} {y0:.1f} {w:.1f} {hgt} re S")
        for i,(n,t,v) in enumerate(series):
            c=PAL[i%6]; step=max(1,len(t)//400); P=list(zip(t,v))[::step]
            s.op(f"{c[0]} {c[1]} {c[2]} RG 0.8 w "+" ".join(f"{x0+(a-t0)/(t1-t0)*w:.1f} {y0+(b-v0)/(v1-v0)*hgt:.1f} {'m' if k==0 else 'l'}" for k,(a,b) in enumerate(P))+" S")
        s.op(f"BT /F1 6.5 Tf 0 0 0 rg {x0+2} {y0+hgt-8:.1f} Td ({v1:.4g}) Tj ET BT /F1 6.5 Tf 0 0 0 rg {x0+2} {y0+2:.1f} Td ({v0:.4g}) Tj ET BT /F1 6.5 Tf 0 0 0 rg {x0+w-120:.1f} {y0-8:.1f} Td (time {t0:.1f} to {t1:.1f} s) Tj ET"); s.y-=4
        for i,(n,_,_) in enumerate(series): s.text("- "+n,7,color=PAL[i%6],gap=1.5)
    def build(s,date,docno):
        lw,lh,rgb,al=logo(); N=len(s.pages); hh=31.2; ww=hh*lw/lh
        objs=[b"<</Type/Catalog/Pages 2 0 R>>",None,b"<</Type/Font/Subtype/Type1/BaseFont/Times-Roman/Encoding/WinAnsiEncoding>>",b"<</Type/Font/Subtype/Type1/BaseFont/Times-Bold/Encoding/WinAnsiEncoding>>",
          b"<</Type/XObject/Subtype/Image/Width %d/Height %d/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/FlateDecode/SMask 6 0 R/Length %d>>\nstream\n"%(lw,lh,len(rgb))+rgb+b"\nendstream",
          b"<</Type/XObject/Subtype/Image/Width %d/Height %d/ColorSpace/DeviceGray/BitsPerComponent 8/Filter/FlateDecode/Length %d>>\nstream\n"%(lw,lh,len(al))+al+b"\nendstream"]
        def right(t,size,bold,y,col):
            x=s.W-s.R-len(t)*size*(.5 if bold else .46); return f"BT /F{2 if bold else 1} {size} Tf {col[0]} {col[1]} {col[2]} rg {x:.1f} {y:.1f} Td ({esc(t)}) Tj ET"
        kids=[]
        for i,p in enumerate(s.pages):
            top=s.H-22.7; hx=s.L+ww+8
            hd=[f"q {ww:.1f} 0 0 {hh} {s.L} {top-hh:.1f} cm /Im1 Do Q",f"BT /F2 11 Tf {NAVY[0]} {NAVY[1]} {NAVY[2]} rg {hx:.1f} {top-12:.1f} Td ({esc(COMPANY)}) Tj ET",
              f"BT /F1 8 Tf {GREY[0]} {GREY[1]} {GREY[2]} rg {hx:.1f} {top-24:.1f} Td (UAV Log Intelligence : {AUTHOR}) Tj ET",
              right("UAV Log Analysis Report",11,True,top-12,NAVY),right(f"Date: {date}",8,False,top-24,GREY),
              f"1 w {NAVY[0]} {NAVY[1]} {NAVY[2]} RG {s.L} {top-hh-5:.1f} m {s.W-s.R} {top-hh-5:.1f} l S",
              f"1 w {NAVY[0]} {NAVY[1]} {NAVY[2]} RG {s.L} 34 m {s.W-s.R} 34 l S",
              f"BT /F1 7 Tf {GREY[0]} {GREY[1]} {GREY[2]} rg {s.L} 24 Td ({esc(COMPANY+' | UAV Log Intelligence | Prepared By: '+AUTHOR.upper()+' | '+ROLE+' | '+docno+' Rev A')}) Tj ET",
              right(f"Page {i+1} of {N}",8,False,24,GREY)]
            c="\n".join(hd+p).encode("latin-1","replace"); kids.append(f"{7+2*i} 0 R")
            objs.append(f"<</Type/Page/Parent 2 0 R/MediaBox[0 0 {s.W} {s.H}]/Resources<</Font<</F1 3 0 R/F2 4 0 R>>/XObject<</Im1 5 0 R>>>>/Contents {8+2*i} 0 R>>".encode())
            objs.append(b"<</Length %d>>\nstream\n"%len(c)+c+b"\nendstream")
        objs[1]=f"<</Type/Pages/Kids[{' '.join(kids)}]/Count {N}>>".encode()
        out=b"%PDF-1.4\n"; off=[]
        for i,o in enumerate(objs,1): off.append(len(out)); out+=b"%d 0 obj\n"%i+o+b"\nendobj\n"
        x=len(out); out+=b"xref\n0 %d\n0000000000 65535 f \n"%(len(objs)+1)+b"".join(b"%010d 00000 n \n"%o for o in off)
        return out+b"trailer\n<</Size %d/Root 1 0 R>>\nstartxref\n%d\n%%%%EOF"%(len(objs)+1,x)
def fmt(v): return "unavailable" if v is None else v
MON=["Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"]
def pretty(g):
    try: y,m,d=g[:10].split("-"); return f"{int(d)} {MON[int(m)-1]} {y}"
    except Exception: return g
def make_pdf(bundle,generated,groups=None):
    r=bundle["report"]; t0=bundle.get("t0_s",0.0); ts=lambda us:"unavailable" if us is None else f"{us/1e6-t0:.2f} s"
    P=Pdf(); fw=r["firmware"]; q=r["quality"]; fs=[f for m in r["diagnostics"] for f in m["findings"]]; sm=r.get("engineering_summary") or engineering_summary(r)
    SEVO=["critical","high","medium","low","informational","insufficient_data"]; fs.sort(key=lambda f:(SEVO.index(f["severity"]),f["start_us"]))
    P.y-=40; P.image(P.L+(P.cw-150)/2,P.y,150); P.y-=150*384/439+34
    for t,sz in(("UAV Log Intelligence",26),("Engineering Flight-Log Investigation Report",15)): P.y-=4; P.text(t,sz,True,NAVY,x=P.L,indent=0)
    P.y-=12; P.table(["Item","Value"],[["Vehicle",fmt(fw["vehicle"])+f" (identification: {fw['certainty']})"],["Firmware",fmt(fw["version"])],["Log SHA-256",r["file"]["sha256"]],
      ["Report generated (UTC)",generated],["Prepared by",AUTHOR],["Email",EMAIL],["Organisation",COMPANY]],[1,3],10)
    P.text("Measured facts, engineering interpretations and recommendations are labelled separately. Findings are evidence-based observations from a deterministic rule engine, not confirmed faults. Unavailable data is shown as unavailable.",9,color=GREY)
    P.pages.append([]); P.y=P.H-P.TOP
    P.h("1. Flight metadata")
    P.table(["Item","Value"],[["Vehicle type",fmt(fw["vehicle"])],["Firmware",fmt(fw["version"])],["Frame text",", ".join(fw["frame"]) or "unavailable"],["File size",f"{r['file']['size_bytes']} bytes"],
      ["Log time span",("unavailable" if r["duration_s"] is None else f"{r['duration_s']:.1f} s")+" (log duration, not flight time)"],["Flight modes","; ".join(f"{ts(m['time_us'])} {m['name'] or m['number']}" for m in r["modes"]) or "unavailable"]],[1,3])
    P.h("2. Executive engineering summary")
    P.text(f"Findings: {sm['total']} ("+", ".join(f"{k} {v}" for k,v in sorted(sm['counts'].items()))+f"). Data quality: {sm['data_quality']}. Affected subsystems: {', '.join(sm['affected_subsystems']) or 'none'}.")
    for a in sm["primary_anomalies"]: P.text(f"- [{a['severity'].upper()}] {a['title']} ({a['id']}, phase {a['phase']})",indent=8)
    for b in sm["strongest_explanations"]: P.text(f"Best-supported explanation ({b['investigation']}): {b['hypothesis']} [{b['label']}]",indent=8)
    P.text("Categories: "+"; ".join(f"{c['title']}: {c['status']}" for c in sm["categories"]),indent=8)
    P.text(sm["safety_statement"],9,True)
    P.h("3. Data-quality assessment"); P.text(f"Status: {q['status']}; records: {q['records']}; skipped bytes: {q['skipped_bytes']}; truncated: {q['truncated']}\nWarnings: {'; '.join(q['warnings']) or 'none'}\nBIN files carry no checksum: silent corruption cannot be excluded.")
    P.text("\n".join(f"{m['module']}: {m['status']}"+(f" ({m['reason']})" if m.get("reason") else "") for m in r["diagnostics"]),8.5)
    P.h("4. Flight timeline"); ev=sorted(r["events"],key=lambda e:e["time_us"]); P.text("Phases identified: prearm / armed / disarmed only (finer phases are not identified).")
    P.text("\n".join(f"{ts(e['time_us'])}  {e['type']}" for e in ev) or "No arm/disarm events recorded.")
    P.h("5. Engineering findings")
    if fs: P.table(["ID","Severity","Finding","Time","Phase"],[[f["id"],f["severity"],f["title"],ts(f["start_us"]),f["phase"]] for f in fs],[2.2,1.2,4,1.1,1])
    else: P.text("No findings were raised by the implemented rules. This does not establish that the aircraft or flight was healthy.",9,True)
    for f in fs:
        P.text(f"[{f['severity'].upper()}] {f['title']}  ({f['id']})",10,True,SEVC[f["severity"]])
        P.text(f"MEASURED: {f['measured']['value']} {f['measured']['unit']} at {ts(f['start_us'])}, until {ts(f['end_us'])}; phase {f['phase']}; {f['messages'][0]}.{f['fields'][0]} (criterion: {f['criterion']}). Threshold source: {f['threshold_source']} (verified: {f['source_verified']}; heuristic: {f['heuristic']}).",indent=8)
        P.text(f"INTERPRETATION: {f['explanation']} Possible causes: {'; '.join(f['potential_causes'])}. Alternatives: {'; '.join(f['alternative_explanations'])}. Contradictory evidence: {'; '.join(f['contradictory_evidence'])}. Confidence {f['confidence']['level']} ({'; '.join(f['confidence']['reasons'])}).",indent=8)
        P.text(f"RECOMMENDED: {f['recommended_action']} Validation: {f['validation_procedure']}",indent=8,gap=5)
    P.h("6. Relevant graphs")
    chs=bundle.get("channels",{}); sel=[g for g in chs if not groups or g in groups]
    for g in sel[:20]:
        ss=chs[g]; P.graph(g,[(s["name"],s["t"],s["v"]) for s in ss[:4]],next((s.get("unit") for s in ss if s.get("unit")),None))
    if not sel: P.text("Graph data unavailable.")
    if bundle.get("missing"): P.text("Not available in this log: "+"; ".join(f"{k} ({v})" for k,v in bundle["missing"].items()),8,color=GREY)
    P.h("7. Root-cause investigation")
    for i in r["investigations"]:
        P.text(f"{i['id']}: {i['title']}",10,True); P.text(f"Primary observation: {i['primary_observation']}",indent=8)
        for h in i["hypotheses"]:
            P.text(f"[{h['label']}] {h['hypothesis']}",9,True,indent=8)
            P.text("Supporting: "+("; ".join(x["observation"] for x in h["supporting"]) or "none")+"\nContradicting: "+("; ".join(x["observation"] for x in h["contradicting"]) or "none")+"\nMissing: "+("; ".join(h["missing_information"]) or "none"),indent=16)
        P.text("Timeline: "+"; ".join(f"{ts(x['time_us'])} {x['text']}" for x in i["timeline"]),indent=8); P.text("Next: "+i["recommended_next_investigation"],indent=8)
    if not r["investigations"]: P.text("No investigation was triggered.")
    P.text("Label meanings: "+" ".join(f"{k}: {v}" for k,v in LABELS.items()),8,color=GREY)
    P.h("8. Parameter observations")
    if r["parameter_observations"]: P.table(["Parameter","Recorded value","Metadata","Why relevant"],[[p["name"],str(fmt(p["recorded_value"])),p["metadata"]["status"],p["relevance"]+(" Hardware inspection may be required." if p["hardware_inspection_may_be_required"] else "")] for p in r["parameter_observations"]],[1.4,1,1,4])
    else: P.text("No parameters were linked to findings.")
    P.text("No parameter value is proposed: a reliable value cannot be derived from this log. Changes need qualified engineer review.",8.5,color=GREY)
    P.h("9. Corrective actions")
    for c in r["recommendations"]: P.text(f"[{c['category']}] {c['title']} - addresses {', '.join(c['addresses'])}\nReason: {c['reason']}. Expected: {c['expected_result']}. Risk: {c['risk_or_limitation']}. Verify: {c['verification']}. Specialist inspection: {'yes' if c['specialist_inspection'] else 'no'}.",indent=8)
    if not r["recommendations"]: P.text("None generated.")
    P.h("10. Verification requirements"); P.text("\n".join("- "+v for v in sm["verification_steps"]) or "None generated.")
    P.h("11. Limitations"); P.text("\n".join(f"{m['module']}: "+"; ".join(m["limitations"]) for m in r["diagnostics"] if m["limitations"]) or "none recorded")
    P.h("12. References"); P.text("ArduPilot Copter documentation: Diagnosing some common problems using Logs (ardupilot.org/copter/docs/common-diagnosing-problems-using-logs.html). Thresholds marked heuristic are project-defined.")
    P.h("13. Analysis engine"); P.text(f"Engine {r['engine_version']}; ruleset {r['ruleset_version']}; data contract {r['contract_version']}.\nPrepared by {AUTHOR}, {EMAIL}.")
    return P.build(pretty(generated),f"Doc ULI-{r['file']['sha256'][:8].upper()}")
def from_bundle_file(path,out,generated=None,groups=None):
    import datetime
    g=generated or datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M")
    open(out,"wb").write(make_pdf(json.load(open(path)),g,json.loads(groups) if groups else None)); return out
