"""Single-pass data bundle for the Android UI; unit and field availability come from the log itself."""
import json
from array import array
from .analysis import analyze_file
PIDF=("Tar","Act","Des","Err","P","I","D","FF","AFF","Dmod")
GROUPS={"Roll":[("ATT","DesRoll"),("ATT","Roll")],"Pitch":[("ATT","DesPitch"),("ATT","Pitch")],
 "Yaw":[("ATT","DesYaw"),("ATT","Yaw")],
 "Roll rate":[("RATE","RDes"),("RATE","R")],"Pitch rate":[("RATE","PDes"),("RATE","P")],"Yaw rate":[("RATE","YDes"),("RATE","Y")],
 "Rate tracking error":[],"Rate controller output":[("RATE","ROut"),("RATE","POut"),("RATE","YOut")],
 "PID roll":[("PIDR",f) for f in PIDF],"PID pitch":[("PIDP",f) for f in PIDF],"PID yaw":[("PIDY",f) for f in PIDF],
 "Altitude":[("CTUN","DAlt"),("CTUN","Alt"),("BARO","Alt")],
 "Climb rate":[("CTUN","DCRt"),("CTUN","CRt"),("BARO","CRt")],"GPS speed":[("GPS","Spd")],
 "GPS satellites":[("GPS","NSats")],"GPS HDop":[("GPS","HDop")],
 "Battery voltage":[("BAT","Volt"),("CURR","Volt")],"Current":[("BAT","Curr"),("CURR","Curr")],
 "Motor / servo outputs":[("RCOU",f"C{i}") for i in range(1,15)],
 "Vibration":[("VIBE",a) for a in ("VibeX","VibeY","VibeZ")],
 "EKF test ratios":[(m,f) for m in("XKF4","NKF4") for f in("SV","SP","SH","SM")]}
COMPUTED={"Rate tracking error":("RATE",(("RDes","R"),("PDes","P"),("YDes","Y")))}
def inst_of(name,row): return 0 if name.startswith("PID") else row.get("I",row.get("Instance",row.get("C",0)))
def thin(t,v,n=1000):
    """Keep each bucket's min and max so spikes survive."""
    if len(t)<=2*n: return list(t),list(v)
    step=len(t)//n+1; keep=[]
    for i in range(0,len(t),step):
        r=range(i,min(i+step,len(t)))
        keep+=sorted({min(r,key=v.__getitem__),max(r,key=v.__getitem__)})
    return [t[i] for i in keep],[v[i] for i in keep]
def build(path,listener=None):
    want={}
    for g,l in GROUPS.items():
        for m,f in l: want.setdefault(m,[]).append((g,f))
    data={}; texts=[]
    def add(g,label,t,v):
        a=data.setdefault((g,label),(array("d"),array("d"))); a[0].append(t/1e6); a[1].append(v)
    def sink(name,row):
        t=row.get("TimeUS")
        if t is None: return
        if name=="MSG": texts.append((t,row.get("Message","")))
        i=inst_of(name,row); sfx=f" #{i}" if i else ""
        for g,f in want.get(name,()):
            v=row.get(f)
            if isinstance(v,(int,float)): add(g,f"{name}.{f}{sfx}",t,v)
        for g,(m,prs) in COMPUTED.items():
            if name==m:
                for a,b in prs:
                    if isinstance(row.get(a),(int,float)) and isinstance(row.get(b),(int,float)): add(g,f"{m}.{a}-{b}{sfx}",t,row[a]-row[b])
    kw={"progress":listener.progress,"cancelled":listener.cancelled} if listener else {}
    r=analyze_file(path,sink=sink,**kw); defs=r.pop("definitions")
    ev=[(e["time_us"],e["type"].title()) for e in r["events"]]
    ev+=[(m["time_us"],f"Mode: {m['name'] or m['number']}") for m in r["modes"]]
    ev+=[(e["time_us"],f"ERR subsystem {e['subsystem']} code {e['code']}") for e in r["errors"]]
    ev+=texts
    t0=min([a[0][0] for a in data.values()]+[t/1e6 for t,_ in ev],default=0)
    def unit(label):
        m,_,f=label.split(" #")[0].partition("."); f=f.split("-")[0]
        return defs.get(m,{}).get("units",{}).get(f)
    ch={}
    for (g,label),(t,v) in data.items():
        x,y=thin(t,v)
        ch.setdefault(g,[]).append({"name":label,"t":[round(i-t0,3) for i in x],"v":y,"min":min(v),"max":max(v),"unit":unit(label)})
    miss={}
    for g in GROUPS:
        if g in ch: continue
        msgs=sorted({m for m,_ in GROUPS[g]}|({COMPUTED[g][0]} if g in COMPUTED else set()))
        miss[g]=(f"message {'/'.join(msgs)} not present in this log" if all(m not in r["messages"] for m in msgs)
                 else "message present, but the mapped fields are not logged by this firmware")
    return json.dumps({"report":r,"channels":{g:ch[g] for g in GROUPS if g in ch},"missing":miss,"t0_s":t0,
        "timeline":[{"t":round(t/1e6-t0,3),"text":s} for t,s in sorted(ev)]})
def full_series(path,group,t0_s,start,end):
    """Full-resolution samples for one group and time window (seconds on the app's axis)."""
    import mmap
    from .decoder import Log
    want={}
    for m,f in GROUPS[group]: want.setdefault(m,[]).append(f)
    comp=COMPUTED.get(group); out={}
    with open(path,"rb") as fh, mmap.mmap(fh.fileno(),0,access=mmap.ACCESS_READ) as mm:
        for name,row in Log(mm).records():
            t=row.get("TimeUS")
            if t is None or (name not in want and not(comp and name==comp[0])): continue
            rel=t/1e6-t0_s
            if not start<=rel<=end: continue
            i=inst_of(name,row); sfx=f" #{i}" if i else ""
            def put(label,v):
                s=out.setdefault(label,{"t":[],"v":[]}); s["t"].append(round(rel,3)); s["v"].append(v)
            for f in want.get(name,()):
                if row.get(f) is not None: put(f"{name}.{f}{sfx}",row[f])
            if comp and name==comp[0]:
                for a,b in comp[1]:
                    if row.get(a) is not None and row.get(b) is not None: put(f"{name}.{a}-{b}{sfx}",row[a]-row[b])
    return json.dumps(out)
