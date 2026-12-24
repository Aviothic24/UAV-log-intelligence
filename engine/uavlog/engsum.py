"""Consolidated engineering summary (deterministic). Never states that an aircraft is safe."""
from .rootcause import flat, ORDER
from .diag import SEV
CATS=[("vibration","Vibration analysis",("IMU-",),("imu.vibration_clipping",),["Per-IMU differences, phase-by-phase comparison and motor-output relationships are not implemented"]),
 ("oscillation","Oscillation analysis",("OSC-",),("control.oscillation",),["Frequency analysis and automatic links to vibration/saturation are not implemented (see related findings)"]),
 ("drift","Drift analysis",("ALT-TRK",),("control.altitude",),["Attitude, position and estimator-based drift are not implemented; yaw tracking is covered under flight-control performance"]),
 ("control","Flight-control performance",("ATT-TRK","MOT-SAT"),("attitude.tracking","motor.outputs"),["Overshoot, response delay and per-phase comparison are not implemented"]),
 ("other","Additional observations",("MOT-BAL","BAT-","GPS-","EKF-","ERR-"),("motor.outputs","battery.power","gps.quality","ekf.health","rc.link","events.failsafe"),["Compass inconsistency, sensor disagreement and ESC telemetry are not implemented"])]
SAFETY="This summary is not a safety assessment. The absence of triggered rules does not show that the aircraft or flight was healthy or that the aircraft is safe to fly."
def engineering_summary(r):
    fs=sorted(flat(r),key=lambda f:(SEV.index(f["severity"]),f["start_us"])); st={m["module"]:m["status"] for m in r["diagnostics"]}; cats=[]
    for k,title,pre,mods,ni in CATS:
        hit=[f for f in fs if f["rule_id"].startswith(pre)]
        ok=[m for m in mods if st.get(m)=="evaluated"]
        cats.append({"key":k,"title":title,"status":"findings" if hit else ("no_rule_triggered" if ok else "not_evaluated"),"findings":[f["id"] for f in hit],
          "graph_groups":sorted({g for f in hit for g in f["graph_groups"]}),"not_implemented":ni,"modules":{m:st.get(m) for m in mods}})
    cnt={}
    for f in fs: cnt[f["severity"]]=cnt.get(f["severity"],0)+1
    inv=r.get("investigations",[]); best=[]; alts=[]
    for i in inv:
        h=[x for x in i["hypotheses"] if x["label"]!="insufficient_evidence"]
        if h: best.append({"investigation":i["id"],"hypothesis":h[0]["hypothesis"],"label":h[0]["label"]}); alts+=[{"investigation":i["id"],"hypothesis":x["hypothesis"],"label":x["label"]} for x in h[1:]]
    miss=[f"{m['module']}: {m['reason']}" for m in r["diagnostics"] if m["status"]=="unavailable"]+[f"{m['module']}: {l}" for m in r["diagnostics"] if m["status"]=="evaluated" for l in m["limitations"]]
    return {"data_quality":r["quality"]["status"],"counts":cnt,"total":len(fs),"categories":cats,
      "primary_anomalies":[{"id":f["id"],"severity":f["severity"],"title":f["title"],"phase":f["phase"],"start_us":f["start_us"]} for f in fs[:5]],
      "affected_subsystems":sorted({f["category"] for f in fs}),
      "timeline":[{"time_us":e["time_us"],"text":e["type"].title()} for e in r["events"]]+[{"time_us":f["start_us"],"text":f'{f["severity"]}: {f["title"]}'} for f in fs[:10]],
      "strongest_explanations":best,"alternative_explanations":alts,
      "required_inspections":sorted({x for i in inv for x in i["inspections_and_tests"]}),"missing_data":miss,
      "verification_steps":sorted({c["verification"] for c in r["recommendations"]}),"safety_statement":SAFETY}
