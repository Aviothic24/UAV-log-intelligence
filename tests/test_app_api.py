import json
from uavlog.app_api import build, thin
def test_real_log_bundle():
    b=json.loads(build("testdata/test.BIN"))
    assert b["report"]["firmware"]["vehicle"]=="ArduPlane" and b["channels"] and b["timeline"]
    for s in sum(b["channels"].values(),[]): assert len(s["t"])==len(s["v"])>0
def test_thin_keeps_spike():
    v=[0]*10000; v[5555]=99
    t,y=thin(range(10000),v,100); assert max(y)==99 and len(t)<=200
