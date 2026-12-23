import sqlite3, pytest
from pymavlink import DFReader
from uavlog import analyze, analyze_file
from uavlog.decoder import Log, Cancelled
from uavlog.export import export
from test_all import sample, rec, fmt
REAL="testdata/test.BIN"
@pytest.mark.parametrize("text,vehicle,version",[(b"ArduCopter V4.0.0","ArduCopter","4.0.0"),(b"ArduPlane V4.5.7","ArduPlane","4.5.7"),
 (b"APMrover2 V3.5.0","ArduRover","3.5.0"),(b"ArduSub V4.1.2","ArduSub","4.1.2"),(b"mystery",None,None)])
def test_firmware(text,vehicle,version):
    f=analyze(sample(vehicle=text))["firmware"]; assert (f["vehicle"],f["version"])==(vehicle,version)
def test_conflict_unknown_backwards_missing():
    r=analyze(sample()+rec(1,"Q64s",10,b"ArduPlane V4.5.7")+b"\xa3\x95\xfa1234")
    q=r["quality"]
    assert r["firmware"]["certainty"]=="conflicting" and r["firmware"]["vehicle"] is None
    assert q["unknown_ids"][250]["count"]==1 and q["backward_timestamps"]=={"MSG":1}
    assert "GPS" in r["missing_messages"]
def test_unsupported_format_keeps_raw():
    d=sample()+fmt(9,b"ODD",b"?","B",b"X")+rec(9,"B",7)
    log=Log(d); list(log.records())
    assert log.raw(*log.undecodable["ODD"][0])[-1]==7
def test_empty_and_cancel(tmp_path):
    (tmp_path/"e").write_bytes(b""); assert analyze_file(tmp_path/"e")["quality"]["status"]=="invalid"
    big=sample()+rec(3,"Qfff",4000000,1,1,1)*20000
    with pytest.raises(Cancelled): analyze(big,cancelled=lambda:True)
    p=tmp_path/"b.bin"; p.write_bytes(big)
    with pytest.raises(Cancelled): export(str(p),str(tmp_path/"x.db"),cancelled=lambda:True)
    assert not list(tmp_path.glob("x.db*"))
    seen=[]; export(str(p),str(tmp_path/"y.db"),progress=seen.append)
    assert seen[-1]==1 and sqlite3.connect(tmp_path/"y.db").execute("select count(*) from VIBE").fetchone()[0]==20001
def test_real_log_parity():
    ref=DFReader.DFReader_binary(REAL); log=Log(open(REAL,"rb").read())
    ours=(x for x in log.records() if x[0]!="FMT"); n=0
    while (m:=ref.recv_msg()):
        if m.get_type()=="FMT": continue
        name,row=next(ours); assert name==m.get_type(); n+=1
        for k,v in row.items():
            r=getattr(m,k)
            if isinstance(v,float): assert r==pytest.approx(v,nan_ok=True),(name,k)
            elif isinstance(v,(int,str)) and name!="MODE": assert r==v,(name,k)
    assert n>0 and next(ours,None) is None
