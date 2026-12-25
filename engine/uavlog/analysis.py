import hashlib, json, re, mmap, os, collections
from .decoder import Log
from .diag import Ctx, build, finalize
from .rootcause import investigate
from .recommend import recommend
from .engsum import engineering_summary
FW=re.compile(r"(ArduCopter|APM:Copter|ArduPlane|ArduRover|APMrover2|ArduSub|AntennaTracker|ArduBlimp|Blimp)\s+[Vv](\d+\.\d+(?:\.\d+)?[\w\-]*)")
ALIAS={"APM:Copter":"ArduCopter","APMrover2":"ArduRover","Blimp":"ArduBlimp"}
EXPECTED="FMT FMTU PARM MSG ERR EV MODE ATT RATE PID IMU VIBE GPS GPA BAT POWR MOT RCOU RCIN CTUN NTUN XKF NKF PM DSF".split()
SENSORS={"imu":"IMU","gps":"GPS","compass":"MAG","barometer":"BARO","battery":"BAT","esc":"ESC","rc_input":"RCIN"}
from importlib.resources import files
MODES=json.loads(files("uavlog").joinpath("modes.json").read_text())

def analyze(data,progress=None,cancelled=None,sink=None):
    from . import ENGINE_VERSION as E, RULESET_VERSION as R
    log=Log(data,progress,cancelled)
    counts=collections.Counter(); series=collections.defaultdict(list)
    params={}; found=set(); frames=set(); events=[]; modes=[]; errors=[]
    units={}; mults={}; fmtu={}; last={}; back=collections.Counter(); gaps=0
    lo=hi=prev=None; untimed=damaged=0
    ctx=Ctx(); mods,route=build(ctx)
    for name,row in log.records():
        if name=="PARM" and not (isinstance(row.get("Name"),str) and "Value" in row and isinstance(row["Value"],(int,float,type(None)))):
            damaged+=1; continue
        counts[name]+=1
        if sink: sink(name,row)
        t=row.get("TimeUS")
        if t is None and name in ("ARM","EV","MODE","ERR"):  # damaged record: no timestamp to place it
            untimed+=1; continue
        if t is not None and name not in ("FMTU","UNIT","MULT","PARM"):
            key=(name,None if name.startswith("PID") else row.get("I",row.get("Instance",row.get("C"))))
            if t<last.get(key,0): back[name]+=1
            last[key]=t
            if prev is not None and t-prev>10e6: gaps+=1
            prev=t; lo=t if lo is None else min(lo,t); hi=t if hi is None else max(hi,t)
        if name=="UNIT": units[chr(row["Id"]&255)]=row["Label"]
        elif name=="MULT": mults[chr(row["Id"]&255)]=row["Mult"]
        elif name=="FMTU": fmtu[row["FmtType"]]=(row["UnitIds"],row["MultIds"])
        elif name=="PARM":
            p=params.get(row["Name"]); v=row["Value"]
            if p is None: p=params[row["Name"]]={"value":v,"first_value":v,"time_us":t,"changes":0,"recorded_default":row.get("Default")}
            elif v!=p["value"]: p.update(value=v,time_us=t,changes=p["changes"]+1)
        elif name=="MSG":
            s=row.get("Message","")
            if m:=FW.search(s): found.add((ALIAS.get(m[1],m[1]),m[2]))
            if s.startswith("Frame:"): frames.add(s[6:].strip())
        elif name=="MODE": modes.append({"time_us":t,"number":row.get("ModeNum",row.get("Mode"))})
        elif name=="ARM": events.append({"time_us":t,"type":"armed" if row.get("ArmState") else "disarmed","source":"ARM"})
        elif name=="EV" and row.get("Id") in (10,11):
            events.append({"time_us":t,"type":"armed" if row["Id"]==10 else "disarmed","source":"EV"})
        elif name=="ERR": errors.append({"time_us":t,"subsystem":row.get("Subsys"),"code":row.get("ECode")})
        if name=="PARM": ctx.p[row["Name"]]=row["Value"]
        if events: ctx.armed=events[-1]["type"]=="armed"
        elif name=="FMT" and row["Name"] in ("ARM","EV") and ctx.armed is None: ctx.armed=False   # log can record arming: disarmed until first arm event
        for m in route.get(name,()): m.feed(name,row)
    vehicles={v for v,_ in found}; versions={x for _,x in found}
    fw={"vehicle":vehicles.pop() if len(vehicles)==1 else None,
        "version":versions.pop() if len(versions)==1 else None,
        "certainty":"recorded" if len(found)==1 else "conflicting" if found else "unknown",
        "candidates":sorted(map(list,found)),"frame":sorted(frames)}
    names={}
    for a,b in MODES.get(fw["vehicle"],{}).items():
        num,label=(a,b) if str(a).isdigit() else (b,a); names[int(num)]=label
    for m in modes: m["name"]=names.get(m["number"])
    definitions={}
    for t,(name,length,fmt,cols) in log.formats.items():
        u,mu=fmtu.get(t,("",""))
        definitions[name]={"type":t,"length":length,"format":fmt,"fields":cols,
          "units":{c:units.get(x) for c,x in zip(cols,u)},"multipliers":{c:mults.get(x) for c,x in zip(cols,mu)}}
    has=lambda p: any(n.startswith(p) for n in counts)
    missing=[x for x in EXPECTED if not (has(x) if x in("PID","XKF","NKF") else x in counts)]
    warnings=[]
    if log.bad_bytes: warnings.append(f"{log.bad_bytes} bytes skipped")
    if log.truncated: warnings.append("final record truncated")
    if log.unknown: warnings.append("records with undefined message IDs (bytes remain in original file)")
    if log.undecodable: warnings.append("some defined formats could not be decoded")
    if untimed: warnings.append(f"{untimed} event records without a timestamp skipped")
    if damaged: warnings.append(f"{damaged} damaged parameter records skipped")
    if back: warnings.append("timestamps go backwards")
    if gaps: warnings.append(f"{gaps} time gaps over 10 s")
    size=len(data)
    status="invalid" if not counts else "degraded" if (log.truncated or log.bad_bytes>size*.001 or back or log.undecodable) else "good"
    ctx.q=status; diags=finalize(mods,ctx,fw["vehicle"],events,lo)
    res={"contract_version":"1.3","engine_version":E,"ruleset_version":R,
      "file":{"sha256":hashlib.sha256(data).hexdigest(),"size_bytes":size},
      "firmware":fw,
      "quality":{"status":status,"records":sum(counts.values()),"skipped_bytes":log.bad_bytes,"truncated":log.truncated,
        "unknown_ids":log.unknown,"undecodable":{k:len(v) for k,v in log.undecodable.items()},
        "backward_timestamps":dict(back),"time_gaps":gaps,"warnings":warnings,"checksum_available":False},
      "duration_s":(hi-lo)/1e6 if lo is not None else None,
      "events":events,"modes":modes,"errors":errors,
      "sensors":{k:has(v) for k,v in SENSORS.items()},
      "messages":dict(counts),"missing_messages":missing,"definitions":definitions,
      "parameters":{"source":"recorded_in_log","values":{k:v["value"] for k,v in params.items()},
        "records":params,"metadata_status":"not_available"},
      "diagnostics":diags}
    res["investigations"]=investigate(res); res["recommendations"],res["parameter_observations"]=recommend(res)
    res["engineering_summary"]=engineering_summary(res)
    return res

def analyze_file(path,**kw):
    with open(path,"rb") as f:
        if os.fstat(f.fileno()).st_size==0: return analyze(b"",**kw)
        with mmap.mmap(f.fileno(),0,access=mmap.ACCESS_READ) as m: return analyze(m,**kw)
def analyze_json(path): return json.dumps(analyze_file(path))
