import json, struct, pathlib, jsonschema
from fastapi.testclient import TestClient
from pymavlink import DFReader
from uavlog import analyze
from uavlog.decoder import Log
from app.main import app
def rec(t,fmt,*v): return b"\xa3\x95"+bytes([t])+struct.pack("<"+fmt,*v)
def fmt(t,name,f,py,cols): return rec(128,"BB4s16s64s",t,3+struct.calcsize("<"+py),name,f,cols)
def sample(vx=45.0,vehicle=b"ArduCopter V4.5.7"):
    return (fmt(128,b"FMT",b"BBnNZ","BB4s16s64s",b"Type,Length,Name,Format,Columns")
      +fmt(1,b"MSG",b"QZ","Q64s",b"TimeUS,Message")
      +fmt(2,b"PARM",b"QNf","Q16sf",b"TimeUS,Name,Value")
      +fmt(3,b"VIBE",b"Qfff","Qfff",b"TimeUS,VibeX,VibeY,VibeZ")
      +rec(1,"Q64s",1000000,vehicle)+rec(2,"Q16sf",1100000,b"FRAME_CLASS",1.0)
      +rec(3,"Qfff",3000000,vx,10,20))
def test_values_and_contract():
    r=analyze(sample())
    jsonschema.validate(r,json.loads(pathlib.Path("schemas/analysis.schema.json").read_text()))
    assert r["firmware"]["version"]=="4.5.7" and r["duration_s"]==2
    assert r["parameters"]["values"]["FRAME_CLASS"]==1
    assert r["diagnostics"][0]["findings"][0]["severity"]=="medium"
def test_normal_high_and_other_vehicle():
    assert analyze(sample(5))["diagnostics"][0]["findings"]==[]
    assert analyze(sample(70))["diagnostics"][0]["findings"][0]["severity"]=="high"
    assert analyze(sample(70,b"ArduPlane V4.5.7"))["diagnostics"][0]["status"]=="not_applicable"
def test_damaged():
    r=analyze(b"junk"+sample()[:-4])
    assert r["quality"]["truncated"] and r["quality"]["skipped_bytes"]==4
    assert r["diagnostics"][0]["status"]=="unavailable"
def test_pymavlink_parity(tmp_path):
    p=tmp_path/"a.bin"; p.write_bytes(sample())
    ref=DFReader.DFReader_binary(str(p)); got=[x for x in Log(sample()).records() if x[0]!="FMT"]
    out=[]
    while (m:=ref.recv_msg()):
        if m.get_type()!="FMT": out.append(m)
    assert [m.get_type() for m in out]==[n for n,_ in got]
    for m,(_,row) in zip(out,got):
        assert all(getattr(m,k)==v for k,v in row.items())
def test_api():
    c=TestClient(app)
    assert c.post("/v1/analyses",files={"file":("a.bin",sample())}).status_code==200
    assert c.post("/v1/analyses",files={"file":("a.bin",b"no")}).status_code==422
