import json
from uavlog.app_api import build, full_series
from test_all import sample, rec
def test_thinning_is_display_only(tmp_path):
    n=20000; spike=5555
    body=b"".join(rec(3,"Qfff",4000000+i*100000,99.0 if i==spike else 1.0,1,1) for i in range(n))
    p=tmp_path/"a.bin"; p.write_bytes(sample()+body)
    b=json.loads(build(str(p)))
    thin=b["channels"]["Vibration"][0]
    assert len(thin["t"])<3000 and thin["max"]==99.0 and max(thin["v"])==99.0   # spike survives thinning
    full=json.loads(full_series(str(p),"Vibration",b["t0_s"],0,1e9))["VIBE.VibeX"]
    assert len(full["v"])==n+1 and full["v"].count(99.0)==1                     # nothing lost at source
    w=json.loads(full_series(str(p),"Vibration",b["t0_s"],3.0,4.0))["VIBE.VibeX"]
    assert len(w["v"])==11
def test_real_log_full_matches_summary():
    b=json.loads(build("testdata/test.BIN"))
    f=json.loads(full_series("testdata/test.BIN","Roll",b["t0_s"],0,1e9))
    for s in b["channels"]["Roll"]: assert max(f[s["name"]]["v"])==s["max"]
