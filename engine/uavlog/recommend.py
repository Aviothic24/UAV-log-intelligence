"""Corrective actions. Parameters are linked only for relevance; no value is ever proposed."""
from .params import STORE
def ev(f): return f'{f["messages"][0]}.{f["fields"][0]}={f["measured"]["value"]} {f["measured"]["unit"]} at {f["start_us"]} us'
R=lambda c,t,why,exp,risk,ver,spec=False:(c,t,why,exp,risk,ver,spec)
FAM=[
 ("vibration",("IMU-VIB","IMU-CLIP"),[
  R("hardware","Inspect and balance propellers; inspect motor bearings and shafts","Vibration is mechanical; the log cannot localise the source","Lower VibeX/Y/Z in a repeat hover","Inspection may find nothing","Hover and compare peak VibeX/Y/Z and clip counters"),
  R("hardware","Inspect autopilot mounting and vibration isolation","High vibration or clipping can follow poor isolation","Reduced clipping and vibration","Remounting changes sensor alignment; recalibrate","Recalibrate accelerometers if remounted; repeat hover"),
  R("operational","Hover test, then incremental flights","Confirms the correction before normal use","Peaks within the documented 30 m/s/s level in hover","Peaks in manoeuvres can differ from hover","Compare VIBE in hover and gentle manoeuvres")],[]),
 ("ekf",("EKF-","ERR-16","ERR-17","ERR-24"),[
  R("software","Review GPS and compass calibration/configuration","EKF test ratios exceeded the failsafe threshold","Ratios below threshold in hover","Calibration changes alter navigation behaviour","Repeat hover; check XKF4/NKF4 ratios"),
  R("hardware","Check GPS/compass placement, cabling and interference","Degraded inputs may drive the EKF","Stable ratios","May need wiring changes","Open-sky hover test",True),
  R("software","Do not raise the failsafe threshold to hide the finding","The threshold defines when the vehicle reacts to estimation problems","Failsafe remains meaningful","Raising it reduces protection","Review only after the cause is understood")],
  [("FS_EKF_THRESH","Sets the threshold this rule used (when recorded); review for understanding, not to suppress findings")]),
 ("gps",("GPS-","ERR-11"),[
  R("hardware","Check antenna placement, view of sky and interference","Fix loss, high HDop or few satellites degrade position","HDop < 2.0 and >= 12 satellites in open sky","Environment may be the cause","Open-sky hover test")],[]),
 ("battery",("BAT-VOLT","ERR-6"),[
  R("hardware","Inspect battery, connectors and power wiring; load-test the pack","Voltage fell below the configured limit; cause cannot be separated from this log","Normal voltage under comparable load","Bench tests need specialist tools","Repeat with a known-good pack at similar load",True),
  R("software","Verify voltage-sensor calibration against a meter","A calibration error mimics low voltage","Reported equals measured voltage","Miscalibration affects failsafe timing","Meter reading versus BAT.Volt"),
  R("software","Confirm the low/critical limits suit the pack","The limits define when this finding is raised","Limits that match pack chemistry","Wrong limits reduce reserve","Compare with the pack manufacturer's guidance")],
  [("BATT_LOW_VOLT","Threshold applied by this rule"),("BATT_CRT_VOLT","Threshold applied by this rule")]),
 ("motor",("MOT-SAT","MOT-BAL"),[
  R("hardware","Check centre of gravity, propellers and motors before suspecting any motor","Unequal or maximum outputs have many non-fault causes","Balanced outputs in hover","None significant","Hover and compare per-motor outputs"),
  R("software","Check ESC calibration matches the configured PWM range","Saturation is judged against the recorded range","Outputs use the range expected","Recalibration needs care","Review MOT_PWM_MIN/MAX against ESC setup")],
  [("MOT_PWM_MIN","Defines the output range used for saturation and balance"),("MOT_PWM_MAX","Defines the output range used for saturation and balance"),("FRAME_CLASS","Used to identify motor channels when SERVOn_FUNCTION is absent")]),
 ("oscillation",("OSC-",),[
  R("hardware","Inspect for vibration sources and mechanical looseness before any tuning change","Rate-loop oscillation can come from mechanics or noise as well as gains","Quiet rate response in hover","Tuning changes made first can mask a mechanical fault","Compare RATE desired/actual and VIBE in a hover")],[]),
 ("altitude",("ALT-TRK",),[
  R("operational","Constant-altitude hover test","Altitude error may be commanded or a genuine tracking problem","Actual follows desired altitude","Barometer drift can mimic tracking error","Compare CTUN DAlt/Alt in hover")],[]),
 ("attitude",("ATT-TRK",),[
  R("operational","Step-input hover test after vibration and power are ruled out","Tracking error has several possible causes","Actual follows desired","Do not change tuning before other causes are excluded","Compare ATT desired and actual")],[]),
 ("radio_link",("ERR-2","ERR-5","ERR-8"),[
  R("hardware","Inspect receiver, antenna and wiring; range-check on the ground","Radio or GCS failsafe events were recorded","No failsafe events","Range depends on environment","Ground range check and repeat flight")],[]),
 ("crash",("ERR-12",),[
  R("hardware","Full mechanical and electrical inspection before any further flight","A crash was detected by the firmware","Cause identified before flight","None","Specialist inspection",True)],[])]
def recommend(r):
    fs=[f for m in r["diagnostics"] for f in m["findings"]]; recs=[]; obsv=[]; seen=set()
    pv=r["parameters"]["values"]; fw=r["firmware"]
    for fam,pre,items,params in FAM:
        hit=[f for f in fs if f["rule_id"].startswith(pre)]
        if not hit: continue
        for i,(c,t,why,exp,risk,ver,spec) in enumerate(items,1):
            recs.append({"id":f"REC-{fam}-{i}","addresses":sorted(f["id"] for f in hit),"category":c,"title":t,"reason":why,"evidence":[ev(f) for f in hit[:5]],
              "expected_result":exp,"risk_or_limitation":risk,"verification":ver,"specialist_inspection":spec,"status":"recommendation_requires_human_review"})
        for name,rel in params:
            if name in seen: continue
            seen.add(name); rec=name in pv
            obsv.append({"name":name,"recorded_value":pv.get(name) if rec else None,"value_status":"recorded_in_log" if rec else "not_recorded_in_this_log",
              "relevance":rel,"addresses":sorted(f["id"] for f in hit),"metadata":STORE.lookup(name,fw["vehicle"],fw["version"]),"proposed_value":None,"firmware_verified":STORE.lookup(name,fw["vehicle"],fw["version"])["status"]=="verified",
              "hardware_inspection_may_be_required":fam in("vibration","motor","battery","gps","ekf","radio_link","crash","oscillation"),
              "risks":"Changing parameters alters flight behaviour; any change needs qualified engineer review and controlled testing",
              "note":"No value is proposed: none can be justified or validated from this log."})
    return recs,obsv
