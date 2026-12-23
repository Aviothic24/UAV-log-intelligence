"""Compare two analysis reports; raw numbers are shown but directions only when configurations are comparable."""
def _mod(r,i): return next((d for d in r["diagnostics"] if d["module"]==i),{"measurements":{},"findings":[],"status":"unavailable"})
def summ(r):
    m=lambda i:_mod(r,i)["measurements"]; vp=m("imu.vibration_clipping").get("peak_vibration_m_s2",{}); b=m("battery.power"); g=m("gps.quality"); a=m("attitude.tracking"); mo=m("motor.outputs")
    fs=[f for d in r["diagnostics"] for f in d["findings"]]
    return {"vibration_peak_m_s2":max(vp.values()) if vp else None,"clip_increase":sum(m("imu.vibration_clipping").get("clip_counter_increase",{}).values()) if m("imu.vibration_clipping") else None,
      "battery_min_voltage_v":b.get("min_voltage"),"battery_voltage_drop_v":b.get("voltage_drop_first_to_min"),"battery_max_current_a":b.get("max_current"),
      "gps_min_satellites":min(g["min_satellites"].values()) if g.get("min_satellites") else None,"gps_max_hdop":max(g["max_hdop"].values()) if g.get("max_hdop") else None,
      "ekf_findings":len([f for f in fs if f["category"]=="ekf"]),"attitude_rms_deg":max((v["rms_deg"] for v in a.values()),default=None) if a else None,
      "motor_saturated_fraction":mo.get("saturated_fraction"),"duration_s":r["duration_s"],"findings":len(fs),"error_events":sorted({f["rule_id"] for f in fs if f["rule_id"].startswith("ERR-")})}
LOWER={"vibration_peak_m_s2","clip_increase","battery_voltage_drop_v","gps_max_hdop","ekf_findings","attitude_rms_deg","motor_saturated_fraction","findings"}
HIGHER={"gps_min_satellites"}
def compare(a,b):
    reasons=[];status="comparable"; pa,pb=a["parameters"]["values"],b["parameters"]["values"]; fa,fb=a["firmware"],b["firmware"]
    if not fa["vehicle"] or fa["vehicle"]!=fb["vehicle"]: return {"status":"not_comparable","reasons":["different or unknown vehicle type"],"metrics":[]}
    mc=lambda r:_mod(r,"motor.outputs")["measurements"].get("motor_channels")
    if pa.get("FRAME_CLASS")!=pb.get("FRAME_CLASS") or mc(a)!=mc(b): return {"status":"not_comparable","reasons":["different frame class or motor configuration"],"metrics":[]}
    mm=lambda v:".".join((v or "?").split(".")[:2])
    if mm(fa["version"])!=mm(fb["version"]): status="limited"; reasons.append("firmware major.minor versions differ; message formats and thresholds may differ")
    diff=[k for k in("MOT_PWM_MIN","MOT_PWM_MAX","BATT_LOW_VOLT","BATT_CRT_VOLT","FS_EKF_THRESH") if pa.get(k)!=pb.get(k)]
    if diff: status="limited"; reasons.append("recorded parameters differ: "+", ".join(diff))
    reasons.append("payload, wind, temperature, battery state and manoeuvres are not recorded; raw values reflect them")
    sa,sb=summ(a),summ(b); met=[]
    for k in sa:
        if k in("error_events",): met.append({"metric":k,"a":sa[k],"b":sb[k],"direction":"changed" if sa[k]!=sb[k] else "unchanged"}); continue
        x,y=sa[k],sb[k]; d=None
        if x is None or y is None: d="unavailable"
        elif status=="limited" and k.startswith(("battery","motor")) and diff: d="not_directly_comparable"
        elif k in LOWER|HIGHER:
            rel=(y-x)/max(abs(x),abs(y),1e-9)
            d="unchanged" if abs(rel)<=0.10 else ("improved" if (rel<0)==(k in LOWER) else "deteriorated")
        else: d="informational"
        met.append({"metric":k,"a":x,"b":y,"direction":d})
    reasons.append("direction uses a 10% relative tolerance (project heuristic); battery minimum voltage and duration are not ranked")
    return {"status":status,"reasons":reasons,"metrics":met}
