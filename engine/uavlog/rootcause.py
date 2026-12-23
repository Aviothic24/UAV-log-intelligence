"""Evidence-based correlation of findings. Temporal coincidence is evidence of association, never proof of cause."""
from .diag import SEV
LABELS={
 "confirmed_by_recorded_evidence":"The firmware itself recorded this event (ERR or arm record). Applies to events only, never to causes.",
 "strongly_supported":"3 or more independent supporting observations and no contradicting observation.",
 "suspected":"2 supporting observations and none contradicting, or 3 or more supporting with some contradiction.",
 "possible":"1 supporting observation, or 2 supporting with contradiction. Consistent with the data, not established.",
 "insufficient_evidence":"No supporting observation, or the data needed to judge is missing."}
ORDER=list(LABELS)
def label(s,c):
    if s>=3 and c==0: return "strongly_supported"
    if (s>=2 and c==0) or s>=3: return "suspected"
    return "possible" if s>=1 else "insufficient_evidence"
def flat(r): return [f for m in r["diagnostics"] for f in m["findings"]]
def pick(fs,*p): return [f for f in fs if f["rule_id"].startswith(p)]
def end(f): return f["end_us"] or f["start_us"]
def near(a,b,w=5e6): return b["start_us"]-w<=end(a) and a["start_us"]<=end(b)+w
def early(b,a,tol=1e6): return b["start_us"]<a["start_us"]-tol
def obs(f): return f'{f["title"]} ({f["measured"]["value"]} {f["measured"]["unit"]}, {f["id"]})'
def hyp(title,sup,con,missing): return {"hypothesis":title,"label":label(len(sup),len(con)),"supporting":sup,"contradicting":con,"missing_information":missing}
def split(span,cands,s_txt,c_txt):
    sup=[];con=[]
    for f in cands:
        if near(span,f): (con if early(f,span) else sup).append({"finding":f["id"],"observation":f'{f["title"]}: '+(c_txt if early(f,span) else s_txt)})
    return sup,con
def wrap(iid,title,trig,hyps,r,fs,inspect,nxt):
    hyps.sort(key=lambda h:(ORDER.index(h["label"]),-len(h["supporting"]),len(h["contradicting"])))
    t0=min(f["start_us"] for f in trig); t1=max(end(f) for f in trig)
    tl=[{"time_us":f["start_us"],"kind":"finding","ref":f["id"],"text":f'{f["severity"]}: {f["title"]}'} for f in fs if f["start_us"]-5e6<=t1 and t0<=end(f)+5e6]
    tl+=[{"time_us":m["time_us"],"kind":"mode","ref":None,"text":f'Flight mode {m["name"] or m["number"]}'} for m in r["modes"] if t0-5e6<=m["time_us"]<=t1+5e6]
    tl+=[{"time_us":e["time_us"],"kind":"event","ref":None,"text":e["type"].title()} for e in r["events"] if t0-5e6<=e["time_us"]<=t1+5e6]
    tl+=[{"time_us":e["time_us"],"kind":"error","ref":None,"text":f'ERR subsystem {e["subsystem"]} code {e["code"]}'} for e in r["errors"] if t0-5e6<=e["time_us"]<=t1+5e6]
    miss=sorted({m for h in hyps for m in h["missing_information"]})
    prim="; ".join(obs(f) for f in sorted(trig,key=lambda f:(SEV.index(f["severity"]),f["start_us"]))[:3])
    return {"id":iid,"title":title,"primary_observation":prim,"supporting_findings":sorted(f["id"] for f in trig),
      "timeline":sorted(tl,key=lambda x:(x["time_us"],x["text"])),"hypotheses":hyps,"missing_information":miss,
      "inspections_and_tests":inspect,"recommended_next_investigation":nxt,
      "recorded_events":[{"finding":f["id"],"label":"confirmed_by_recorded_evidence","text":f["title"]} for f in trig if f["rule_id"].startswith("ERR-")]}
def vib(r,fs):
    trig=pick(fs,"IMU-VIB","IMU-CLIP")
    if not trig: return None
    span={"start_us":min(f["start_us"] for f in trig),"end_us":max(end(f) for f in trig)}
    es,ec=split(span,pick(fs,"EKF-","ERR-16","ERR-17","ERR-24"),"starts at or after the vibration episode (coincidence only)","starts more than 1 s BEFORE the vibration, so vibration cannot explain its onset")
    as_,ac=split(span,pick(fs,"ATT-TRK"),"starts at or after the vibration episode (coincidence only)","starts more than 1 s BEFORE the vibration, so vibration cannot explain its onset")
    clip=[{"finding":f["id"],"observation":obs(f)} for f in pick(fs,"IMU-CLIP")]
    mot=[{"finding":f["id"],"observation":obs(f)} for f in pick(fs,"MOT-BAL") if near(span,f)]
    h=[hyp("Vibration degraded state estimation (EKF)",es,ec,[]),hyp("Vibration degraded attitude control",as_,ac,[]),
       hyp("Autopilot mounting/isolation or sensor-level problem",clip,[],["Per-IMU vibration comparison (not implemented)","Raw accelerometer/gyro spectrum (not implemented)"]),
       hyp("Propulsion-related source (propellers, motors, bearings)",mot,[],["ESC RPM/telemetry analysis (not implemented)","Per-motor ground spin test"]),
       hyp("Frame or structural resonance",[],[],["Throttle-dependence of vibration (not analysed)","Physical inspection of frame and fasteners"])]
    return wrap("INV-VIB","Abnormal vibration",trig,h,r,fs,["Check propeller balance and condition","Inspect motor bearings and shafts","Inspect autopilot mounting and dampers","Check frame arms and fasteners for looseness"],
      "Fly a short hover and compare VIBE and clip counters; if still high, run per-motor ground spin tests.")
def bat(r,fs):
    trig=pick(fs,"BAT-VOLT","ERR-6")
    if not trig: return None
    span={"start_us":min(f["start_us"] for f in trig),"end_us":max(end(f) for f in trig)}
    m=next((d["measurements"] for d in r["diagnostics"] if d["module"]=="battery.power"),{}); cur=m.get("current_at_min_voltage"); mx=m.get("max_current")
    sat=[{"finding":f["id"],"observation":obs(f)} for f in pick(fs,"MOT-SAT") if near(span,f)]
    hi=[];lo=[];missing=[]
    if cur is None or not mx: missing.append("BAT.Curr not available: load cannot be judged")
    elif cur>=0.8*mx: hi.append({"finding":None,"observation":f"Current at minimum voltage ({cur} A) was >=80% of the log's peak ({mx} A) [project heuristic]"})
    elif cur<0.5*mx: lo.append({"finding":None,"observation":f"Voltage was lowest at only {cur} A, under 50% of peak {mx} A [project heuristic]"})
    h=[hyp("Voltage sag from high load/current demand",hi+sat,lo,missing),
       hyp("Depleted or degraded battery (or voltage-sensor calibration error)",lo,hi+sat,missing),
       hyp("Wiring, connector or power-distribution resistance",[],[],["Cell voltages (not analysed)","BAT resistance estimate (not analysed)","Bench resistance and connector inspection"])]
    out=wrap("INV-BAT","Battery voltage below configured limit",trig,h,r,fs,["Inspect battery pack, connectors and solder joints","Check power distribution and wiring for heating or damage","Verify voltage sensor calibration against a meter","Load-test the pack on the ground"],
      "Repeat with a fully charged, known-good pack at similar load and compare minimum voltage and current.")
    out["limitations"]=["Battery degradation, high load and wiring resistance cannot be conclusively separated from this log alone"]; return out
def nav(r,fs):
    gps=pick(fs,"GPS-"); ekf=pick(fs,"EKF-"); ev=pick(fs,"ERR-11","ERR-16","ERR-17","ERR-24")
    trig=gps+ekf+ev
    if not trig: return None
    span={"start_us":min(f["start_us"] for f in trig),"end_us":max(end(f) for f in trig)}
    sup=[];con=[]
    for g in gps:
        for e in ekf:
            if near(g,e): (con if early(e,g) else sup).append({"finding":e["id"],"observation":f'{e["title"]} coincides with {g["title"]} ({g["id"]})'+("; EKF anomaly began >1 s before the GPS finding" if early(e,g) else "")})
    sup+=[{"finding":f["id"],"observation":"Firmware-logged: "+f["title"]} for f in pick(ev,"ERR-11")]
    non=[{"finding":e["id"],"observation":f'{e["title"]} with no coincident GPS finding'} for e in pick(ekf,"EKF-SM","EKF-FS") if not any(near(g,e) for g in gps)]
    non+=[{"finding":f["id"],"observation":obs(f)} for f in pick(fs,"IMU-VIB","IMU-CLIP") if near(span,f)]
    gcon=[{"finding":g["id"],"observation":"GPS degradation coincides, so it could explain the EKF anomaly: "+g["title"]} for g in gps if any(near(g,e) for e in ekf)]
    h=[hyp("GPS degradation affecting the EKF",sup,con,["EKF innovations (not implemented)","GPS position-jump analysis (not implemented)"]),
       hyp("Estimation problem not primarily GPS-related (compass, vibration, other)",non,gcon if non else [],["Compass interference analysis (not implemented)","EKF innovations (not implemented)"])]
    return wrap("INV-NAV","GPS / EKF anomaly",trig,h,r,fs,["Check GPS antenna placement, cabling and nearby interference sources","Check compass calibration and placement","Review vibration findings for the same interval"],
      "Fly in open sky in a hover and compare HDop, satellites and EKF test ratios; review the flight-mode changes in the timeline.")
def investigate(r):
    fs=flat(r); return [i for i in (vib(r,fs),bat(r,fs),nav(r,fs)) if i]
