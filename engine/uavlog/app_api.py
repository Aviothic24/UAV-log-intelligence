"""Single-pass data bundle for the Android UI."""
import json
from array import array
from .analysis import analyze_file
GROUPS={"Roll":[("ATT","DesRoll"),("ATT","Roll")],"Pitch":[("ATT","DesPitch"),("ATT","Pitch")],
 "Yaw":[("ATT","DesYaw"),("ATT","Yaw")],"Altitude":[("CTUN","DAlt"),("CTUN","Alt"),("BARO","Alt")],
 "Climb rate":[("CTUN","DCRt"),("CTUN","CRt"),("BARO","CRt")],"GPS speed":[("GPS","Spd")],
 "GPS satellites":[("GPS","NSats")],"GPS HDop":[("GPS","HDop")],
 "Battery voltage":[("BAT","Volt"),("CURR","Volt")],"Current":[("BAT","Curr"),("CURR","Curr")],
 "Motor / servo outputs":[("RCOU",f"C{i}") for i in range(1,15)],
 "Vibration":[("VIBE",a) for a in ("VibeX","VibeY","VibeZ")]}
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
    def sink(name,row):
        t=row.get("TimeUS")
        if t is None: return
        if name=="MSG": texts.append((t,row.get("Message","")))
        inst=row.get("I",row.get("Instance",0))
        for g,f in want.get(name,()):
            v=row.get(f)
            if v is not None:
                a=data.setdefault((g,f"{name}.{f}"+(f" #{inst}" if inst else "")),(array("d"),array("d")))
                a[0].append(t/1e6); a[1].append(v)
    kw={"progress":listener.progress,"cancelled":listener.cancelled} if listener else {}
    r=analyze_file(path,sink=sink,**kw); r.pop("definitions")
    ev=[(e["time_us"],e["type"].title()) for e in r["events"]]
    ev+=[(m["time_us"],f"Mode: {m['name'] or m['number']}") for m in r["modes"]]
    ev+=[(e["time_us"],f"ERR subsystem {e['subsystem']} code {e['code']}") for e in r["errors"]]
    ev+=texts
    t0=min([a[0][0] for a in data.values()]+[t/1e6 for t,_ in ev],default=0)
    ch={}
    for (g,label),(t,v) in data.items():
        x,y=thin(t,v)
        ch.setdefault(g,[]).append({"name":label,"t":[round(i-t0,3) for i in x],"v":y,"min":min(v),"max":max(v)})
    return json.dumps({"report":r,"channels":{g:ch[g] for g in GROUPS if g in ch},
        "t0_s":t0,"timeline":[{"t":round(t/1e6-t0,3),"text":s} for t,s in sorted(ev)]})

def full_series(path,group,t0_s,start,end):
    """Full-resolution samples for one group and time window (seconds on the app's axis)."""
    import mmap
    from .decoder import Log
    want={}
    for m,f in GROUPS[group]: want.setdefault(m,[]).append(f)
    out={}
    with open(path,"rb") as fh, mmap.mmap(fh.fileno(),0,access=mmap.ACCESS_READ) as mm:
        for name,row in Log(mm).records():
            t=row.get("TimeUS")
            if t is None or name not in want: continue
            rel=t/1e6-t0_s
            if not start<=rel<=end: continue
            inst=row.get("I",row.get("Instance",0))
            for f in want[name]:
                v=row.get(f)
                if v is not None:
                    s=out.setdefault(f"{name}.{f}"+(f" #{inst}" if inst else ""),{"t":[],"v":[]})
                    s["t"].append(round(rel,3)); s["v"].append(v)
    return json.dumps(out)
