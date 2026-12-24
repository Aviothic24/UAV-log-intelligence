"""All logs here are SYNTHETIC. They test rule logic, not real-world diagnostic accuracy."""
import json, jsonschema, pathlib
from uavlog import analyze
from uavlog.decoder import CODE
from test_all import fmt, rec
SCHEMA=json.loads(pathlib.Path("schemas/analysis.schema.json").read_text())
def mk(t,n,f,c): return fmt(t,n.encode(),f.encode(),"".join(CODE[x] for x in f),c.encode())
def rw(t,f,*v): return rec(t,"".join(CODE[x] for x in f),*v)
DEFS=(mk(128,"FMT","BBnNZ","Type,Length,Name,Format,Columns")+mk(1,"MSG","QZ","TimeUS,Message")+mk(2,"PARM","QNf","TimeUS,Name,Value")
 +mk(3,"ARM","QB","TimeUS,ArmState")+mk(4,"VIBE","QBfffI","TimeUS,IMU,VibeX,VibeY,VibeZ,Clip")
 +mk(5,"ATT","Qffffff","TimeUS,DesRoll,Roll,DesPitch,Pitch,DesYaw,Yaw")+mk(6,"GPS","QBBBf","TimeUS,I,Status,NSats,HDop")
 +mk(7,"XKF4","QBffffI","TimeUS,C,SV,SP,SH,SM,FS")+mk(8,"BAT","QBff","TimeUS,Inst,Volt,Curr")
 +mk(9,"RCOU","Q"+"H"*12,"TimeUS,"+",".join(f"C{i}" for i in range(1,13)))+mk(10,"ERR","QBB","TimeUS,Subsys,ECode")
 +mk(11,"MAG","QBfff","TimeUS,I,MagX,MagY,MagZ")
 +mk(12,"RATE","Q"+"f"*12,"TimeUS,RDes,R,ROut,PDes,P,POut,YDes,Y,YOut,ADes,A,AOut")+mk(13,"CTUN","Qff","TimeUS,DAlt,Alt"))
U=lambda t:int(1e6*(1+t))
def gen(veh=b"ArduCopter V4.5.7",frame=1,imus=1,vib=lambda t:(8,8,8),clip=lambda t,i:0,att=lambda t:(0,0),gps=lambda t:(3,16,.9),
        ekf=lambda t:(.2,.2,.2,.2,0),volt=lambda t:24.,out=lambda t:[1500]*12,err=(),rate=None,alt=None):
    d=DEFS+rw(1,"QZ",U(0),veh)
    for k,v in dict(FRAME_CLASS=frame,MOT_PWM_MIN=1000,MOT_PWM_MAX=2000,BATT_LOW_VOLT=21,BATT_CRT_VOLT=19).items(): d+=rw(2,"QNf",U(0),k.encode(),v)
    ev=sorted([(5,"a"),(55,"b")]+[(e[0],"e",e) for e in err],key=lambda x:x[0]); ei=0
    for k in range(600):
        t=k/10; us=U(t)
        if t==5: d+=rw(3,"QB",us,1)
        if t==55: d+=rw(3,"QB",us,0)
        for e in err:
            if e[0]==t: d+=rw(10,"QBB",us,e[1],e[2])
        for i in range(imus): d+=rw(4,"QBfffI",us,i,*vib(t),clip(t,i))
        d+=rw(5,"Qffffff",us,0,att(t)[0],0,att(t)[1],0,0)
        s,n,h=gps(t); d+=rw(6,"QBBBf",us,0,s,n,h)
        d+=rw(7,"QBffffI",us,0,*ekf(t)); d+=rw(8,"QBff",us,0,volt(t),10.0)
        if rate: d+=rw(12,"Q"+"f"*12,us,*rate(t))
        if alt: d+=rw(13,"Qff",us,*alt(t))
        d+=rw(9,"Q"+"H"*12,us,*out(t)); d+=rw(11,"QBfff",us,0,200.,100.,300.)
    return d
def F(r,p): return [f for m in r["diagnostics"] for f in m["findings"] if f["rule_id"].startswith(p)]
def M(r,i): return {m["module"]:m for m in r["diagnostics"]}[i]
def run(**k):
    r=analyze(gen(**k)); jsonschema.validate(r,SCHEMA); return r
def test_normal_has_no_findings():
    r=run(); assert [f for m in r["diagnostics"] for f in m["findings"]]==[]
    assert all(m["status"]=="evaluated" for m in r["diagnostics"] if m["module"] not in ("control.oscillation","control.altitude"))
def test_vibration_levels_and_prearm_ignored():
    f=F(run(vib=lambda t:(45,8,8) if 20<t<30 else (8,8,8)),"IMU-VIB"); assert len(f)==1 and f[0]["severity"]=="medium" and f[0]["source_verified"]
    assert F(run(vib=lambda t:(70,8,8) if 20<t<30 else (8,8,8)),"IMU-VIB")[0]["severity"]=="high"
    assert F(run(vib=lambda t:(90,8,8) if t<4 else (8,8,8)),"IMU-VIB")==[]          # pre-arm only
def test_clipping_per_imu():
    r=run(imus=2,clip=lambda t,i:int(t*2) if i==1 and t>20 else 0); f=F(r,"IMU-CLIP")
    assert len(f)==1 and "IMU 1" in f[0]["title"] and f[0]["source_verified"] is False
def test_ekf_and_fault_status():
    r=run(ekf=lambda t:(.9,.2,.2,1.2,4) if 20<t<30 else (.2,.2,.2,.2,0))
    sv=F(r,"EKF-SV"); sm=F(r,"EKF-SM"); assert sv[0]["severity"]=="medium" and sm[0]["severity"]=="high" and F(r,"EKF-FS")
    assert M(r,"ekf.health")["measurements"]["threshold"]==0.8 and not M(r,"ekf.health")["measurements"]["threshold_from_recorded_parameter"]
def test_gps_degradation():
    r=run(gps=lambda t:(2,8,3.5) if 20<t<30 else (3,16,.9))
    assert F(r,"GPS-FIX")[0]["severity"]=="high" and F(r,"GPS-HDOP") and F(r,"GPS-NSATS")
def test_compass_measurements_only():
    c=M(run(),"compass.field"); assert c["findings"]==[] and abs(c["measurements"]["instance0"]["mean_field"]-374.1657)<1e-3
def test_battery_sag():
    r=run(volt=lambda t:18. if 20<t<30 else 24.); f=F(r,"BAT-VOLT")
    assert f[0]["severity"]=="high" and f[0]["measured"]["value"]==18.0 and M(r,"battery.power")["measurements"]["voltage_drop_first_to_min"]==6.0
def test_motor_saturation_and_balance_never_accuses():
    r=run(out=lambda t:[2000]+[1500]*11 if 20<t<30 else [1500]*12); assert F(r,"MOT-SAT")[0]["severity"]=="medium"
    b=F(run(out=lambda t:[1500,1500,1700,1500]+[1500]*8),"MOT-BAL")[0]
    assert b["severity"]=="informational" and b["confidence"]["level"]=="low" and "NOT" in b["explanation"] and len(b["alternative_explanations"])>=2
def test_attitude_tracking():
    f=F(run(att=lambda t:(30,0) if 20<t<30 else (0,0)),"ATT-TRK-Roll"); assert f[0]["measured"]["value"]==30.0 and f[0]["heuristic"]
def test_rc_failsafe_with_resolution_and_direct_confidence():
    f=F(run(err=[(20.0,5,1),(25.0,5,0)]),"ERR-5")[0]
    assert f["severity"]=="high" and f["end_us"]-f["start_us"]==5_000_000 and f["phase"]=="armed" and "firmware-logged" in " ".join(f["confidence"]["reasons"])
def test_multiple_simultaneous_and_coincidence_not_causation():
    r=run(vib=lambda t:(70,70,70) if 20<t<30 else (8,8,8),ekf=lambda t:(1.1,.2,.2,.2,0) if 21<t<29 else (.2,.2,.2,.2,0),att=lambda t:(25,0) if 22<t<28 else (0,0),err=[(24.0,17,1)])
    assert {f["category"] for m in r["diagnostics"] for f in m["findings"]}>={"imu","ekf","attitude"}
    v=F(r,"IMU-VIB-VibeX")[0]; assert any(i.startswith("EKF") for i in v["temporally_coincident"]) and "cause" not in v["title"].lower()
def test_missing_messages_and_vehicles():
    only=DEFS+rw(1,"QZ",1000000,b"ArduCopter V4.5.7"); r=analyze(only); jsonschema.validate(r,SCHEMA)
    assert M(r,"imu.vibration_clipping")["status"]=="unavailable" and M(r,"motor.outputs")["status"]=="unavailable"
    p=run(veh=b"ArduPlane V4.5.7"); assert M(p,"imu.vibration_clipping")["status"]=="not_applicable"
    assert F(run(veh=b"ArduPlane V4.5.7",err=[(20.0,5,1)]),"ERR-5")
def test_unknown_vehicle_and_no_params_reports_limitations():
    d=gen(); r=analyze(d.replace(b"ArduCopter V4.5.7",b"mystery v0.0.0 xx")); assert M(r,"imu.vibration_clipping")["status"]=="not_applicable"
    nm=DEFS+rw(1,"QZ",1000000,b"ArduCopter V4.5.7")+rw(9,"Q"+"H"*12,1000000,*[1500]*12)
    assert any("cannot be identified" in x for x in M(analyze(nm),"motor.outputs")["limitations"])
def test_truncated_and_corrupted_logs_do_not_crash():
    d=gen(vib=lambda t:(45,8,8)); r=analyze(b"JUNK"+d[:len(d)//2]+b"\xa3\x95\xee\x01\x02"+d[len(d)//2+777:])
    assert r["quality"]["skipped_bytes"]>0 and any("bytes skipped" in w for w in r["quality"]["warnings"]); jsonschema.validate(r,SCHEMA)
def test_old_clip_fields_and_unknown_message():
    d=(mk(128,"FMT","BBnNZ","Type,Length,Name,Format,Columns")+mk(1,"MSG","QZ","TimeUS,Message")+mk(4,"VIBE","QfffIII","TimeUS,VibeX,VibeY,VibeZ,Clip0,Clip1,Clip2")
       +mk(40,"ZZZ","QB","TimeUS,X")+rw(1,"QZ",1000000,b"ArduCopter V3.6.0")+rw(4,"QfffIII",2000000,1,1,1,0,0,0)+rw(40,"QB",2500000,1)+rw(4,"QfffIII",3000000,1,1,1,0,5,0))
    r=analyze(d); assert [f["rule_id"] for f in F(r,"IMU-CLIP")]==["IMU-CLIP-0-Clip1"] and r["messages"]["ZZZ"]==1
def test_dodecacopter_twelve_motors():
    r=run(frame=12); assert M(r,"motor.outputs")["measurements"]["motor_channels"]==list(range(1,13))
def test_deterministic():
    k=dict(vib=lambda t:(45,8,8) if 20<t<30 else (8,8,8)); assert json.dumps(analyze(gen(**k)))==json.dumps(analyze(gen(**k)))
def test_real_plane_log_runs():
    r=analyze(open("testdata/test.BIN","rb").read()); jsonschema.validate(r,SCHEMA)
    assert M(r,"imu.vibration_clipping")["status"]=="not_applicable"
