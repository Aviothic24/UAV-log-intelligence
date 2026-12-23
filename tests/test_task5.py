"""SYNTHETIC logs: these test analysis-layer logic, not real-world engineering accuracy."""
import json, io, time, pypdf, pytest
from fastapi.testclient import TestClient
from uavlog import analyze
from uavlog.app_api import build
from uavlog.rootcause import LABELS, label, ORDER
from uavlog.params import PdefStore
from uavlog.recommend import recommend
from uavlog.report import make_pdf
from uavlog.compare import compare
from app.main import app
from app import ai
from test_diag import gen, F
def inv(r,i): return next((x for x in r["investigations"] if x["id"]==i),None)
def hyp(i,t): return next(h for h in i["hypotheses"] if h["hypothesis"].startswith(t))
VIB=lambda t:(70,70,70) if 20<t<30 else (8,8,8)
def test_labels_documented_and_rule():
    assert set(ORDER)==set(LABELS) and all(len(v)>20 for v in LABELS.values())
    assert [label(0,0),label(1,0),label(2,0),label(2,1),label(3,0),label(3,1)]==["insufficient_evidence","possible","suspected","possible","strongly_supported","suspected"]
def test_vibration_investigation_with_support_and_conflict():
    r=analyze(gen(vib=VIB,ekf=lambda t:(1.1,.2,.2,.2,0) if 21<t<29 else (.2,.2,.2,.2,0),att=lambda t:(25,0) if 22<t<28 else (0,0))); i=inv(r,"INV-VIB")
    assert hyp(i,"Vibration degraded state")["supporting"] and hyp(i,"Vibration degraded attitude")["supporting"]
    assert hyp(i,"Frame or structural")["label"]=="insufficient_evidence" and i["timeline"] and i["missing_information"]
    assert all(h["label"]!="confirmed_by_recorded_evidence" for h in i["hypotheses"])
    # EKF anomaly starting well BEFORE vibration must be contradictory evidence
    r2=analyze(gen(vib=lambda t:(70,8,8) if 24<t<30 else (8,8,8),ekf=lambda t:(1.1,.2,.2,.2,0) if 18<t<28 else (.2,.2,.2,.2,0))); h=hyp(inv(r2,"INV-VIB"),"Vibration degraded state")
    assert h["contradicting"] and not h["supporting"]
def test_battery_load_vs_depleted():
    base=dict(volt=lambda t:18. if 20<t<30 else 24.)
    r=analyze(gen(**base,out=lambda t:[2000]*4+[1500]*8 if 20<t<30 else [1500]*12)); i=inv(r,"INV-BAT")
    assert i["limitations"] and hyp(i,"Wiring")["label"]=="insufficient_evidence"
    assert hyp(i,"Voltage sag from high")["supporting"] and hyp(i,"Depleted")["contradicting"]      # synthetic constant current at its peak
    assert r["diagnostics"][5]["measurements"]["max_current"]==10.0       # synthetic constant current: cannot separate causes
def test_gps_ekf_investigation_and_recorded_event():
    r=analyze(gen(gps=lambda t:(2,8,3.5) if 20<t<30 else (3,16,.9),ekf=lambda t:(1.2,.2,.2,.2,0) if 22<t<30 else (.2,.2,.2,.2,0),err=[(23.0,17,1),(26.0,17,0)])); i=inv(r,"INV-NAV")
    assert hyp(i,"GPS degradation")["supporting"] and i["recorded_events"][0]["label"]=="confirmed_by_recorded_evidence"
    r=analyze(gen(ekf=lambda t:(.2,.2,.2,1.5,0) if 22<t<30 else (.2,.2,.2,.2,0))); h=hyp(inv(r,"INV-NAV"),"Estimation problem not primarily GPS")
    assert h["supporting"] and not h["contradicting"]
def test_no_findings_no_investigation_and_insufficient_data():
    assert analyze(gen())["investigations"]==[]
    only=analyze(gen()[:900]); assert only["investigations"]==[] and only["recommendations"]==[]
def test_recommendations_complete_and_never_propose_values():
    r=analyze(gen(volt=lambda t:18. if 20<t<30 else 24.,vib=VIB)); assert r["recommendations"]
    need={"addresses","category","reason","evidence","expected_result","risk_or_limitation","verification","specialist_inspection"}
    assert all(need<=set(c) and c["addresses"] and c["evidence"] for c in r["recommendations"])
    assert {c["category"] for c in r["recommendations"]}>={"hardware","operational"}
    assert all(p["proposed_value"] is None for p in r["parameter_observations"])
def test_parameter_metadata_firmware_aware():
    r=analyze(gen(volt=lambda t:18. if 20<t<30 else 24.)); p={x["name"]:x for x in r["parameter_observations"]}
    assert p["BATT_LOW_VOLT"]["recorded_value"]==21 and p["BATT_LOW_VOLT"]["metadata"]["status"]=="unverified"
    s=PdefStore(); fixture={"SYNTHETIC":{"BATT_LOW_VOLT":{"Description":"synthetic fixture","Units":"V","Range":{"low":0,"high":99}}}}
    s.load(fixture,"ArduCopter","4.5.7","synthetic test fixture")
    assert s.lookup("BATT_LOW_VOLT","ArduCopter","4.5.7")["status"]=="verified"
    assert s.lookup("BATT_LOW_VOLT","ArduCopter","4.4.0")["status"]=="unverified"          # other firmware
    assert s.lookup("OLD_PARAM","ArduCopter","4.5.7")["status"]=="not_in_metadata"
    assert recommend(analyze(gen()))==([],[])
def bundle(**k):
    d=gen(**k); import tempfile,os
    with tempfile.NamedTemporaryFile(suffix=".bin",delete=False) as f: f.write(d)
    b=json.loads(build(f.name)); os.unlink(f.name); return b
def test_pdf_structure_and_content():
    b=bundle(vib=VIB,volt=lambda t:18. if 20<t<30 else 24.); pdf=make_pdf(b,"2026-12-23 10:00"); rd=pypdf.PdfReader(io.BytesIO(pdf)); txt="\n".join(p.extract_text() for p in rd.pages)
    assert len(rd.pages)>=3 and "Page 1 of %d"%len(rd.pages) in txt and "2026-12-23 10:00" in txt
    for s in("MEASURED:","INTERPRETATION:","RECOMMENDED:","Root-cause investigation","Label meanings","ruleset 1.0","unavailable"): assert s in txt
    assert make_pdf(b,"2026-12-23 10:00")==pdf                                                # deterministic
def test_pdf_with_no_data_and_corrupt_log():
    r=analyze(b"JUNK"+gen()[:3000]); pdf=make_pdf({"report":r,"channels":{},"t0_s":0},"x"); assert pypdf.PdfReader(io.BytesIO(pdf)).pages
def test_pdf_large_report():
    b=bundle(vib=VIB); f=b["report"]["diagnostics"][0]["findings"][0]
    for k in range(300): b["report"]["diagnostics"][0]["findings"].append({**f,"id":f"X#{k}"})
    t=time.time(); pdf=make_pdf(b,"x"); assert time.time()-t<10 and len(pypdf.PdfReader(io.BytesIO(pdf)).pages)>50
def test_comparison():
    a=analyze(gen(vib=lambda t:(40,8,8))); b=analyze(gen(vib=lambda t:(8,8,8))); c=compare(a,b); m={x["metric"]:x for x in c["metrics"]}
    assert c["status"]=="comparable" and m["vibration_peak_m_s2"]["direction"]=="improved" and any("payload" in x for x in c["reasons"])
    assert compare(a,analyze(gen(veh=b"ArduPlane V4.5.7")))["status"]=="not_comparable" and compare(a,analyze(gen(frame=12)))["status"]=="not_comparable"
    assert compare(a,analyze(gen(veh=b"ArduCopter V4.3.0")))["status"]=="limited"
    assert compare(a,analyze(gen()[:900]))["status"] in("comparable","limited","not_comparable")
class Fake:
    def __init__(s,text=None,exc=None): s.text=text; s.exc=exc; s.sent=None
    def __call__(s,url,h,body):
        s.sent=body
        if s.exc: raise s.exc
        return {"content":[{"type":"text","text":s.text}]}
def test_ai_consent_fallback_and_grounding(monkeypatch):
    r=analyze(gen(vib=VIB)); c=TestClient(app)
    assert c.post("/v1/explain",json={"report":r,"consent":False}).status_code==403
    monkeypatch.delenv("ANTHROPIC_API_KEY",raising=False); o=c.post("/v1/explain",json={"report":r,"consent":True}).json()
    assert o["ai_available"] is False and "Deterministic summary" in o["text"]
    monkeypatch.setenv("ANTHROPIC_API_KEY","test"); fid=r["diagnostics"][0]["findings"][0]["id"]
    f=Fake(f"Vibration observed [{fid}]. Possible cause only."); monkeypatch.setattr(ai,"POST",f); o=ai.explain(r,"",True)
    assert o["ai_generated"] and o["grounding_warnings"]==[] and "sha256" not in json.dumps(f.sent)
    monkeypatch.setattr(ai,"POST",Fake("Fault confirmed [FAKE-1#1]. The aircraft is safe.")); w=ai.explain(r,"",True)["grounding_warnings"]
    assert len(w)==3
    monkeypatch.setattr(ai,"POST",Fake(exc=RuntimeError("down"))); o=ai.explain(r,"",True); assert o["ai_available"] is False and o["text"]
def test_end_to_end_determinism_and_original_untouched(tmp_path):
    p=tmp_path/"a.bin"; d=gen(vib=VIB); p.write_bytes(d); h=p.read_bytes(); build(str(p)); assert p.read_bytes()==h
    assert json.dumps(analyze(d))==json.dumps(analyze(d))
