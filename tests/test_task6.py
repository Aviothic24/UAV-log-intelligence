"""SYNTHETIC logs: these test logic, formatting and packaging; they do not establish real-world diagnostic accuracy."""
import json, io, os, socket, time, pathlib, tempfile, pypdf, pytest
from uavlog import analyze
from uavlog.app_api import build, full_series, GROUPS
from uavlog.report import make_pdf
from uavlog.engsum import engineering_summary
from test_diag import gen, F, mk, rw, DEFS
CALM=lambda t:(0,0,0,0,0,0,0,0,0,0,0,0)
OSC=lambda t:(0,15.0 if int(t*10)%2 else -15.0,0,0,0,0,0,0,0,0,0,0) if 20<t<30 else CALM(t)
def bundle(**k):
    with tempfile.NamedTemporaryFile(suffix=".bin",delete=False) as f: f.write(gen(**k))
    b=json.loads(build(f.name)); os.unlink(f.name); return b,f.name
def test_rate_groups_aligned_with_units_from_log():
    b,_=bundle(rate=lambda t:(5,4,0,0,0,0,0,0,0,0,0,0)); ch=b["channels"]
    names=[s["name"] for s in ch["Roll rate"]]; assert names==["RATE.RDes","RATE.R"]
    a,c=ch["Roll rate"]; assert a["t"]==c["t"] and a["v"][0]==5 and c["v"][0]==4                      # desired/actual share timestamps
    assert ch["Rate tracking error"][0]["name"]=="RATE.RDes-R" and ch["Rate tracking error"][0]["v"][0]==1
    assert all(s["unit"] is None for s in ch["Roll rate"])                                            # log has no FMTU: unit reported as unavailable, not guessed
    assert "Rate controller output" in ch and "Yaw rate" in ch
def test_missing_rate_messages_reported():
    b,_=bundle(); assert "Roll rate" not in b["channels"] and "not present" in b["missing"]["Roll rate"] and "Pitch" in b["channels"]
    assert analyze(gen())["diagnostics"][7]["status"]=="unavailable"
def test_pid_fields_are_firmware_dependent_and_integrator_is_not_an_instance():
    def log(cols,f): return DEFS+mk(20,"PIDR",f,cols)+rw(1,"QZ",1000000,b"ArduCopter V4.5.7")+rw(20,f,2000000,*range(1,len(f)))+rw(20,f,3000000,*range(2,len(f)+1))
    for cols,f,expect in(("TimeUS,Tar,Act,P,I,D,FF","Qffffff",{"PIDR.Tar","PIDR.Act","PIDR.P","PIDR.I","PIDR.D","PIDR.FF"}),("TimeUS,Des,P,I,D,FF,AFF","Qffffff",{"PIDR.Des","PIDR.P","PIDR.I","PIDR.D","PIDR.FF","PIDR.AFF"})):
        with tempfile.NamedTemporaryFile(suffix=".bin",delete=False) as fh: fh.write(log(cols,f))
        b=json.loads(build(fh.name)); os.unlink(fh.name); assert {s["name"] for s in b["channels"]["PID roll"]}==expect       # no " #n" suffix from the I field
def test_oscillation_detected_and_calm_not():
    r=analyze(gen(rate=OSC)); f=F(r,"OSC-Roll"); assert len(f)==1 and f[0]["severity"]=="medium" and f[0]["heuristic"] and "cause is not established" in f[0]["explanation"]
    assert F(analyze(gen(rate=CALM)),"OSC")==[] and f[0]["graph_groups"]==["Roll rate","Rate tracking error"]
def test_altitude_tracking_and_no_false_positive():
    f=F(analyze(gen(alt=lambda t:(10.,6.) if 20<t<30 else (10.,10.))),"ALT-TRK"); assert len(f)==1 and f[0]["measured"]["value"]==4.0 and F(analyze(gen(alt=lambda t:(10.,9.))),"ALT-TRK")==[]
def test_multiple_findings_summary_and_navigation():
    k=dict(rate=OSC,alt=lambda t:(10.,6.) if 20<t<30 else (10.,10.),vib=lambda t:(70,70,70) if 20<t<30 else (8,8,8),gps=lambda t:(2,8,3.5) if 20<t<30 else (3,16,.9))
    b,_=bundle(**k); r=b["report"]; s=r["engineering_summary"]; c={x["key"]:x for x in s["categories"]}
    assert all(c[k]["status"]=="findings" for k in("vibration","oscillation","drift","other")) and s["total"]==sum(s["counts"].values())
    for f in (f for m in r["diagnostics"] for f in m["findings"]):                                    # every finding links to graphs that exist in the bundle
        assert f["graph_groups"] is not None and all(g in b["channels"] for g in f["graph_groups"]), f["id"]
    assert "not a safety assessment" in s["safety_statement"] and s["strongest_explanations"] is not None
def test_summary_never_claims_safe_and_handles_no_data():
    s=engineering_summary(analyze(gen())); assert s["total"]==0 and "does not show" in s["safety_statement"]
    st={c["key"]:c["status"] for c in s["categories"]}; assert st["oscillation"]=="not_evaluated" and st["vibration"]=="no_rule_triggered"
def test_parameter_review_fields():
    p={x["name"]:x for x in analyze(gen(ekf=lambda t:(1.1,.2,.2,.2,0) if 20<t<30 else (.2,.2,.2,.2,0)))["parameter_observations"]}["FS_EKF_THRESH"]
    assert p["recorded_value"] is None and p["value_status"]=="not_recorded_in_this_log" and p["firmware_verified"] is False and p["hardware_inspection_may_be_required"] and p["proposed_value"] is None
def test_full_resolution_window_for_rate_groups(tmp_path):
    p=tmp_path/"a.bin"; p.write_bytes(gen(rate=OSC)); b=json.loads(build(str(p)))
    w=json.loads(full_series(str(p),"Rate tracking error",b["t0_s"],21.0,22.0)); assert len(next(iter(w.values()))["v"])>=9
def test_pdf_office_format_on_every_page():
    b,_=bundle(rate=OSC,vib=lambda t:(70,8,8) if 20<t<30 else (8,8,8)); pdf=make_pdf(b,"2026-12-24 10:00"); rd=pypdf.PdfReader(io.BytesIO(pdf)); n=len(rd.pages); assert n>=4
    for i,pg in enumerate(rd.pages):
        t=pg.extract_text(); box=pg.mediabox
        assert round(float(box.width))==595 and round(float(box.height))==842
        for s in("YOTTEC SYSTEMS PVT LTD.","UAV Log Intelligence : Rohit Kumar Rathore","UAV Log Analysis Report","Date: 24 Dec 2026","Prepared By: ROHIT KUMAR RATHORE",f"Page {i+1} of {n}"): assert s in t,(i,s)
        assert len(pg.images)>=1                                                                      # office logo on every page
    txt="\n".join(p.extract_text() for p in rd.pages); assert "RohitRathore.uavision@gmail.com" in txt and "Engineering findings" in txt and "Roll rate" in txt and "unit not recorded in log" in txt
    img=rd.pages[0].images[0].image; assert img.size==(439,384)                                       # original logo pixels, unscaled source
def test_logo_asset_matches_supplied_file():
    from PIL import Image
    a=Image.open("android/app/src/main/res/drawable-nodpi/logo.png"); assert a.size==(439,384) and a.mode=="RGBA"
def test_selected_graph_export_and_empty_graphs():
    b,_=bundle(rate=OSC); full=len(pypdf.PdfReader(io.BytesIO(make_pdf(b,"x"))).pages); sel=len(pypdf.PdfReader(io.BytesIO(make_pdf(b,"x",["Roll rate"]))).pages); assert sel<full
    assert pypdf.PdfReader(io.BytesIO(make_pdf({"report":b["report"],"channels":{},"t0_s":0},"x"))).pages
def test_branding_has_no_outdated_author_strings():
    bad=[]
    for root in("docs","engine","android","backend","README.md","CHANGELOG.md",".github"):
        for p in ([pathlib.Path(root)] if pathlib.Path(root).is_file() else pathlib.Path(root).rglob("*")):
            if p.is_file() and p.suffix in(".py",".md",".kt",".kts",".xml",".yml",".json",".txt") and "Dynamo" in p.read_text(errors="ignore"): bad.append(str(p))
    assert bad==[]
def test_splash_sources_present():       # static checks only: the animation itself is not executed here
    k=pathlib.Path("android/app/src/main/java/com/yottec/uavlog/Intro.kt").read_text(); assert "2500" in k and "clickable" in k and "Rohit Kumar Rathore" in k
    assert "installSplashScreen" in pathlib.Path("android/app/src/main/java/com/yottec/uavlog/MainActivity.kt").read_text() and pathlib.Path("android/app/src/main/res/values/themes.xml").exists()
def test_offline_operation(monkeypatch):
    def deny(*a,**k): raise OSError("network disabled")
    monkeypatch.setattr(socket,"socket",deny); b,_=bundle(rate=OSC); assert make_pdf(b,"x") and b["report"]["engineering_summary"]
def test_large_log_with_rate(tmp_path):
    d=gen(rate=OSC); body=d[len(d)//10:]; p=tmp_path/"big.bin"
    with open(p,"wb") as f:
        f.write(d)
        for _ in range(60): f.write(body)
    t=time.time(); b=json.loads(build(str(p))); assert time.time()-t<60 and b["channels"]["Roll rate"]
