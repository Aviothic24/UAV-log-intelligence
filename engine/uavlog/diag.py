"""Deterministic streaming diagnostics. Findings = detected anomalies only; plain statistics go in 'measurements'.
Confidence (conf_v1) is not a probability: points for sample count (>=50), episode length (>=1 s), independent
corroboration, or a firmware-logged event; minus for degraded log quality and for contradictory evidence."""
import math, collections
SEV=["critical","high","medium","low","informational","insufficient_data"]
DOC="ArduPilot Copter docs, 'Diagnosing some common problems using Logs'"
class Ctx:
    def __init__(s): s.p={}; s.armed=None; s.q="good"; s.arms=[]
    def phase(s,t):
        if not s.arms: return "unknown"
        if t<s.arms[0][0]: return "prearm"
        return "armed" if any(a<=t<=(b if b is not None else 1e30) for a,b in s.arms) else "disarmed"
class Watch:
    """Streaming threshold episodes; gap/min_us in microseconds."""
    def __init__(s,limit,gap=1e6,min_us=0,low=False): s.l=limit;s.g=gap;s.m=min_us;s.low=low;s.c=None;s.e=[]
    def add(s,t,v):
        bad=v<s.l if s.low else v>s.l; c=s.c
        if bad:
            if c and t-c["t1"]<=s.g:
                c["t1"]=t; c["n"]+=1
                if (v<c["pv"]) if s.low else (v>c["pv"]): c["pv"]=v; c["pt"]=t
            else: s.close(); s.c={"t0":t,"t1":t,"n":1,"pv":v,"pt":t}
        elif c and t-c["t1"]>s.g: s.close()
    def close(s):
        if s.c: s.e.append(s.c); s.c=None
    def top(s,k=10):
        s.close(); e=[x for x in s.e if x["t1"]-x["t0"]>=s.m]
        e=sorted(e,key=lambda x:(x["pv"] if s.low else -x["pv"],x["t0"]))[:k]
        return sorted(e,key=lambda x:x["t0"])
def conf(q,n,dur,corro,contra,cap=None,direct=False):
    pts=0; why=[]
    for ok,y,no in((n>=50,f"{n} samples (>=50)",f"only {n} sample(s)"),(dur>=1e6,"episode >= 1 s","episode < 1 s"),
                   (corro,"independent corroborating evidence","no independent corroboration")):
        pts+=ok; why.append(y if ok else no)
    if direct: pts+=2; why.append("firmware-logged event (direct record)")
    if q!="good": pts-=1; why.append(f"log quality is {q}")
    if contra: pts-=1; why.append("contradictory evidence present")
    lvl="high" if pts>=3 else "medium" if pts==2 else "low"
    if cap: lvl=cap; why.append(f"capped at {cap}: cause cannot be determined from the log")
    return {"level":lvl,"reasons":why,"method":"conf_v1"}

class Module:
    ID=CAT=""; VEH=set(); MSGS=set(); NEED=set(); ERRS={}
    def __init__(s,ctx): s.ctx=ctx; s.n=collections.Counter(); s.out=[]; s.meas={}; s.lim=[]; s.errs=[]
    def feed(s,name,row):
        t=row.get("TimeUS")
        if t is None: return
        s.n[name]+=1
        if name=="ERR": s.errs.append((t,row.get("Subsys"),row.get("ECode")))
        else: s.on(name,row,t)
    def F(s,rid,title,sev,t0,t1,val,unit,crit,src,msg,field,n,causes,alts,action,valid,expl,contra=None,corro=False,
          cap=None,ver=False,heur=False,pt=None,ev=(),direct=False,extra_msgs=()):
        return {"rule_id":rid,"rule_version":"1.0","category":s.CAT,"title":title,"explanation":expl,"severity":sev,
          "measured":{"value":val,"unit":unit},"criterion":crit,"threshold_source":src,"source_verified":ver,"heuristic":heur,
          "start_us":t0,"end_us":t1,"messages":sorted({msg,*extra_msgs}),"fields":[field],
          "evidence":[{"message":msg,"field":field,"value":val,"unit":unit,"time_us":pt if pt is not None else t0}]+list(ev),
          "samples":n,"potential_causes":causes,"alternative_explanations":alts,
          "contradictory_evidence":contra or ["None found in the messages analysed (see module limitations)"],
          "confidence":conf(s.ctx.q,n,(t1-t0) if t1 else 0,corro,bool(contra),cap,direct),
          "recommended_action":action,"validation_procedure":valid}
    def errfind(s):
        open_={}
        for t,k,c in s.errs:
            e=s.ERRS.get(k)
            if not e: continue
            if c==0:
                o=open_.pop(k,None)
                if o: o["end_us"]=t; o["explanation"]=o["explanation"].replace("A resolution (ECode 0) was not recorded.","The firmware later logged a resolution (ECode 0).")
            elif k not in open_:
                name,sev,codes,ver=e; known=codes is None or c in codes
                f=s.F(f"ERR-{k}",f"{name}"+("" if known else f" (ECode {c} not documented in the retrieved table)"),
                  sev if known else "low",t,None,c,"code","ERR Subsys=%s with ECode != 0"%k,DOC+" (ERR subsystem/ECode table)",
                  "ERR","ECode",1,["Condition reported by the flight controller itself; the log does not say why it occurred"],
                  ["Correlate with the sensor/control findings around this time before assigning a cause"],
                  "Inspect the subsystem named in the title and the events immediately before it.",
                  "Repeat the flight and confirm the ERR is absent; if it recurs, capture the preceding 30 s of data.",
                  f"The firmware logged ERR subsystem {k} code {c}. A resolution (ECode 0) was not recorded." ,
                  ver=ver,direct=True,heur=False)
                s.out.append(f); open_[k]=f
        if s.errs: s.lim.append("ERR codes interpreted only where the ArduPilot table was retrieved; others reported raw")
    def finish(s):
        s.fin(); s.errfind()
        status="unavailable" if s.NEED and not any(s.n[m] for m in s.NEED) else "evaluated"
        s.out.sort(key=lambda f:(f["start_us"],f["rule_id"]))
        return {"module":s.ID,"category":s.CAT,"status":status,
          "reason":f"no {'/'.join(sorted(s.NEED))} data" if status=="unavailable" else None,
          "findings":s.out,"measurements":s.meas,"limitations":s.lim}

class Imu(Module):
    ID="imu.vibration_clipping";CAT="imu";VEH={"ArduCopter"};MSGS={"VIBE"};NEED={"VIBE"}
    def __init__(s,c): super().__init__(c); s.w={a:Watch(30) for a in("VibeX","VibeY","VibeZ")}; s.mx={}; s.clip={}
    def on(s,n,r,t):
        if s.ctx.armed is not False:
            for a,w in s.w.items():
                v=r.get(a)
                if v is not None: w.add(t,v); s.mx[a]=max(s.mx.get(a,v),v)
        for k in("Clip","Clip0","Clip1","Clip2"):
            v=r.get(k)
            if v is None: continue
            c=s.clip.setdefault((r.get("IMU",0),k),{"v0":v,"v":v,"t0":None,"t1":None})
            if v>c["v"]: c["t0"]=c["t0"] or t; c["t1"]=t
            c["v"]=v
    def fin(s):
        s.meas={"peak_vibration_m_s2":s.mx,"clip_counter_increase":{f"IMU{i}.{k}":c["v"]-c["v0"] for (i,k),c in s.clip.items()}}
        if not s.ctx.arms: s.lim.append("no arm/disarm event recorded (or log cannot record arming): armed-only filtering could not be applied as described in each rule")
        s.lim.append("accelerometer/gyro anomaly checks and multi-IMU comparison are not implemented")
        for a,w in s.w.items():
            for e in w.top():
                s.out.append(s.F(f"IMU-VIB-{a}",f"Elevated vibration on {a}","high" if e["pv"]>60 else "medium",e["t0"],e["t1"],
                  round(e["pv"],2),"m/s/s",">30 m/s/s (medium); >60 m/s/s (high); peak value in episode",
                  DOC+": below 30 normally acceptable, above 60 nearly always causes position/altitude-hold problems","VIBE",a,e["n"],
                  ["Unbalanced propellers or motors","Loose or stiff autopilot mounting","Frame resonance","Bent motor shaft or damaged bearing"],
                  ["Aggressive manoeuvring or ground contact can raise peaks briefly","Sensor fault or logging artefact"],
                  "Inspect props, motors and autopilot damping; compare with a hover-only flight.",
                  "Fly a short hover and confirm VibeX/Y/Z stay below 30 m/s/s.",
                  f"{a} exceeded the documented 30 m/s/s level; this is a peak, not necessarily sustained throughout.",
                  ver=True,pt=e["pt"]))
        for (i,k),c in sorted(s.clip.items()):
            if c["t0"] is not None:
                s.out.append(s.F(f"IMU-CLIP-{i}-{k}",f"Accelerometer clipping counter increased (IMU {i}, {k})","medium",c["t0"],c["t1"],
                  c["v"]-c["v0"],"count","counter increased during the log","ArduPilot Copter vibration documentation: clipping should stay at zero (not re-verified this session)",
                  "VIBE",k,c["v"]-c["v0"],["Vibration large enough to saturate the accelerometer range"],["Hard landing or impact"],
                  "Treat as a vibration problem; inspect mounting and rotating parts.","Re-fly and confirm the counter stays constant.",
                  "The recorded clip counter went up, meaning accelerometer samples hit the sensor limit.",ver=False))

class Ekf(Module):
    ID="ekf.health";CAT="ekf";VEH={"ArduCopter"};MSGS={"XKF4","NKF4","ERR"};NEED={"XKF4","NKF4"}
    ERRS={16:("EKF check: bad variance reported","medium",{2},True),17:("EKF failsafe triggered","high",{1},True),
          24:("EKF primary lane changed","low",None,True)}
    def __init__(s,c): super().__init__(c); s.th=None; s.w={}; s.fs={}
    def on(s,n,r,t):
        if s.th is None: s.th=s.ctx.p.get("FS_EKF_THRESH"); s.rec=s.th is not None; s.th=s.th if s.rec else 0.8
        if s.ctx.armed is False: return
        for f in("SV","SP","SH","SM"):
            v=r.get(f)
            if v is not None and s.th>0: s.w.setdefault((n,r.get("C",0),f),Watch(s.th,1e6,1e6)).add(t,v)
        if r.get("FS"):
            x=s.fs.setdefault((n,r.get("C",0)),[t,t,0,r["FS"]]); x[1]=t; x[2]+=1
    def fin(s):
        if s.th is None: return
        s.meas={"threshold":s.th,"threshold_from_recorded_parameter":s.rec}
        if s.th<=0: s.lim.append("FS_EKF_THRESH is 0 (EKF failsafe disabled): test ratios were not checked against a threshold")
        s.lim.append("innovation values, EKF resets, yaw/position anomalies and AHRS-EKF comparison are not implemented")
        src="Recorded FS_EKF_THRESH" if s.rec else "EKF failsafe default 0.8 (ArduPilot Copter EKF failsafe docs; not re-verified; FS_EKF_THRESH not recorded)"
        for (n,c,f),w in sorted(s.w.items()):
            for e in w.top(5):
                s.out.append(s.F(f"EKF-{f}",f"EKF {f} test ratio above failsafe threshold ({n} core {c})","high" if e["pv"]>=1.0 else "medium",
                  e["t0"],e["t1"],round(e["pv"],3),"ratio",f">{s.th} sustained >=1 s; >=1.0 reported as high",src,n,f,e["n"],
                  ["Vibration","GPS or compass problems","Poor sensor data feeding the filter"],["Brief manoeuvre or transient","Core not primary"],
                  "Check the GPS, compass and vibration findings for the same interval.","Confirm test ratios stay below the threshold in a hover.",
                  f"{f} (velocity/position/height/magnetometer test ratio) exceeded the threshold for at least 1 s.",ver=False,pt=e["pt"]))
        for (n,c),(a,b,k,v) in sorted(s.fs.items()):
            s.out.append(s.F("EKF-FS",f"EKF filter fault status non-zero ({n} core {c})","high",a,b,v,"bitmask","FS != 0",
              "Field exists in XKF4/NKF4; bit meanings not decoded here",n,"FS",k,["Filter fault flagged by the EKF"],["Field semantics differ by firmware"],
              "Decode the FS bits for this firmware and check related sensors.","Confirm FS stays zero in a repeat flight.",
              "The EKF reported a non-zero filter fault status.",ver=False))

class Gps(Module):
    ID="gps.quality";CAT="gps";VEH={"ArduCopter"};MSGS={"GPS","ERR"};NEED={"GPS"}
    ERRS={11:("GPS glitch occurred","medium",{2},True)}
    def __init__(s,c): super().__init__(c); s.w={}; s.mn={}; s.mxh={}
    def on(s,n,r,t):
        if s.ctx.armed is False: return
        i=r.get("I",0)
        for k,lim,gap,mn,low in(("Status",3,1e6,1e6,True),("HDop",2.0,1e6,2e6,False),("NSats",12,1e6,2e6,True)):
            v=r.get(k)
            if v is not None: s.w.setdefault((i,k),Watch(lim,gap,mn,low)).add(t,v)
        if r.get("NSats") is not None: s.mn[i]=min(s.mn.get(i,99),r["NSats"])
        if r.get("HDop") is not None: s.mxh[i]=max(s.mxh.get(i,0),r["HDop"])
    def fin(s):
        s.meas={"min_satellites":s.mn,"max_hdop":s.mxh}
        s.lim.append("position/velocity jump detection and multi-receiver comparison are not implemented")
        for (i,k),w in sorted(s.w.items()):
            for e in w.top(5):
                if k=="Status": a=("GPS-FIX","No 3D fix while armed","high","Status < 3","status",["Poor sky view or antenna problem","Interference"],"Fix type 3 = 3D (assumed MAVLink enumeration; not re-verified)",False)
                elif k=="HDop": a=("GPS-HDOP","High HDOP while armed","low","HDop > 2.0","HDOP",["Few or poorly spread satellites","Interference","Obstructed antenna"],DOC+": over 2.0 could indicate poor positions",True)
                else: a=("GPS-NSATS","Low satellite count while armed","low","NSats < 12","satellites",["Obstructed antenna","Interference","Receiver limitation"],DOC+": falling below 12 is bad",True)
                s.out.append(s.F(a[0],f"{a[1]} (GPS {i})",a[2],e["t0"],e["t1"],round(e["pv"],2),a[4],a[3]+" for >=1-2 s",a[6],"GPS",k,e["n"],a[5],
                  ["Receivers with fewer constellations can report lower counts normally"],"Check antenna placement and look at the EKF and failsafe events at the same time.",
                  "Fly in open sky and confirm HDop < 2.0 and satellites >= 12.",f"{k} crossed the documented indicator level.",ver=a[7],pt=e["pt"]))

class Compass(Module):
    ID="compass.field";CAT="compass";VEH={"ArduCopter"};MSGS={"MAG","COMPASS","ERR"};NEED={"MAG","COMPASS"}
    ERRS={3:("Compass failed to initialise","high",{1},True)}
    def __init__(s,c): super().__init__(c); s.a={}
    def on(s,n,r,t):
        if s.ctx.armed is False or None in(r.get("MagX"),r.get("MagY"),r.get("MagZ")): return
        L=math.sqrt(r["MagX"]**2+r["MagY"]**2+r["MagZ"]**2); a=s.a.setdefault(r.get("I",0),[0,0.0,0.0,L,L])
        a[0]+=1; d=L-a[1]; a[1]+=d/a[0]; a[2]+=d*(L-a[1]); a[3]=min(a[3],L); a[4]=max(a[4],L)
    def fin(s):
        s.meas={f"instance{i}":{"samples":a[0],"mean_field":a[1],"std":math.sqrt(a[2]/a[0]),"min":a[3],"max":a[4],"units":"as logged"} for i,a in s.a.items()}
        s.lim.append("measurements only: no documented numeric interference threshold was retrieved; throttle correlation, offsets and instance comparison are not implemented")

class Motor(Module):
    ID="motor.outputs";CAT="motor";VEH={"ArduCopter"};MSGS={"RCOU"};NEED={"RCOU"}
    FN=set(range(33,41))|set(range(82,86))|set(range(160,180)); FC={1:4,2:6,3:8,4:8,5:6,7:3,12:12,14:10}
    def __init__(s,c): super().__init__(c); s.m=None; s.n_=0; s.sat=0; s.air=0; s.sum=[]; s.ts=[None,None]
    def setup(s):
        p=s.ctx.p; ch=[n for n in range(1,33) if p.get(f"SERVO{n}_FUNCTION") in s.FN]; s.how="SERVOn_FUNCTION"
        if not ch and p.get("FRAME_CLASS") in s.FC: ch=list(range(1,s.FC[p["FRAME_CLASS"]]+1)); s.how="FRAME_CLASS (assumed channel order 1..N)"
        s.m=[c for c in ch if c<=14]; s.sum=[0.0]*len(s.m)
        if len(s.m)<len(ch): s.lim.append("motor channels above 14 are not in RCOU and were not analysed")
        s.lo=p.get("MOT_PWM_MIN"); s.hi=p.get("MOT_PWM_MAX")
        if not s.m: s.lim.append("motor outputs cannot be identified (no SERVOn_FUNCTION or known FRAME_CLASS recorded)")
        if not(s.lo and s.hi and s.hi>s.lo): s.lim.append("MOT_PWM_MIN/MAX not recorded: saturation and imbalance not evaluated"); s.hi=None
    def on(s,n,r,t):
        if s.m is None: s.setup()
        if not s.m or s.hi is None or s.ctx.armed is False: return
        v=[r.get(f"C{c}") for c in s.m]
        if None in v: return
        s.n_+=1; s.ts[0]=s.ts[0] or t; 
        if max(v)>=s.hi-1: s.sat+=1; s.ts[1]=t; s.t0s=getattr(s,"t0s",t)
        if sum(v)/len(v)>=s.lo+0.2*(s.hi-s.lo):
            s.air+=1
            for i,x in enumerate(v): s.sum[i]+=x
    def fin(s):
        if s.m is None: s.setup()
        s.meas={"motor_channels":s.m,"identified_from":getattr(s,"how",None)}
        if not s.m or s.hi is None or not s.n_: return
        R=s.hi-s.lo; fr=s.sat/s.n_
        s.meas.update(armed_samples=s.n_,saturated_fraction=fr,loaded_samples=s.air)
        s.lim.append("ESC telemetry, response analysis and manoeuvre-aware comparison are not implemented; 'loaded' = mean output >= MIN+20% of range (project heuristic)")
        if fr>=0.01:
            s.out.append(s.F("MOT-SAT","A motor output reached MOT_PWM_MAX","medium" if fr>=0.10 else "low",s.t0s,s.ts[1],round(100*fr,2),"% of armed samples",
              ">=1% of armed samples with any motor at MOT_PWM_MAX (low); >=10% (medium)","Project heuristic, not an ArduPilot threshold; needs calibration on real logs","RCOU","C1..C14",s.sat,
              ["Thrust demand beyond capability (weight, battery sag)","Large attitude/yaw correction demand","Poor tuning"],["Aggressive manoeuvre","Low battery voltage"],
              "Review battery, payload and control-limit findings for the same time.","Re-fly with lighter load or fresh battery; confirm saturation disappears.",
              "At least one motor output was at the configured maximum for part of the flight.",heur=True,extra_msgs=("PARM",)))
        if s.air>=50:
            mean=[x/s.air for x in s.sum]; sp=(max(mean)-min(mean))/R; s.meas["mean_output_spread_fraction_of_range"]=sp
            if sp>=0.10:
                s.out.append(s.F("MOT-BAL","Unequal average motor outputs","informational",s.ts[0],None,round(100*sp,2),"% of output range",
                  "spread of per-motor mean output >=10% of range","Project heuristic, not an ArduPilot threshold","RCOU","C1..C14",s.air,
                  ["Centre of gravity offset","Frame/arm or motor-mount geometry","Propeller or motor differences","Yaw trim or control allocation"],
                  ["Normal for asymmetric frames or payloads","Manoeuvres bias the average"],
                  "Compare against CG and payload layout before suspecting any motor.","Hover test with balanced payload and compare per-motor outputs.",
                  "Per-motor mean outputs differ. This does NOT show a defective motor; more evidence is needed (CG, ESC telemetry, thrust tests).",
                  cap="low",heur=True,extra_msgs=("PARM",)))

class Battery(Module):
    ID="battery.power";CAT="battery";VEH={"ArduCopter","ArduPlane","ArduRover","ArduSub"};MSGS={"BAT","CURR","ERR"};NEED={"BAT","CURR"}
    ERRS={6:("Battery failsafe",  "high",None,False)}
    def __init__(s,c): super().__init__(c); s.w=None; s.v0=None; s.vmin=None; s.cur=None; s.tot=None; s.cmax=None
    def on(s,n,r,t):
        if r.get("Inst",r.get("I",0))!=0 or s.ctx.armed is False: return
        v=r.get("Volt"); 
        if v is None: return
        if s.w is None:
            lo=s.ctx.p.get("BATT_LOW_VOLT"); s.low=lo if lo and lo>0 else None; s.w=Watch(s.low or 0,1e6,2e6,True)
        if s.v0 is None: s.v0=v
        c=r.get("Curr")
        if c is not None and (s.cmax is None or c>s.cmax): s.cmax=c
        if s.vmin is None or v<s.vmin: s.vmin=v; s.cur=r.get("Curr"); s.vt=t
        s.tot=r.get("CurrTot",s.tot)
        if s.low: s.w.add(t,v)
    def fin(s):
        if s.vmin is None: return
        s.meas={"first_voltage":s.v0,"min_voltage":s.vmin,"current_at_min_voltage":s.cur,"max_current":s.cmax,"recorded_CurrTot":s.tot,
                "voltage_drop_first_to_min":s.v0-s.vmin,"note":"drop is informational; no documented sag threshold used; capacity not estimated"}
        if not s.low: s.lim.append("BATT_LOW_VOLT not recorded or zero: voltage-threshold rule not evaluated"); return
        crt=s.ctx.p.get("BATT_CRT_VOLT") or 0
        for e in s.w.top(5):
            s.out.append(s.F("BAT-VOLT","Battery voltage below configured low threshold","high" if crt and e["pv"]<crt else "medium",e["t0"],e["t1"],
              round(e["pv"],2),"V",f"Volt < recorded BATT_LOW_VOLT ({s.low}) for >=2 s; high if below BATT_CRT_VOLT ({crt})","Thresholds are the aircraft's own recorded parameters; the 2 s dwell is a project heuristic",
              "BAT","Volt",e["n"],["Battery nearly depleted","Voltage sag under high current","Degraded cells or connectors"],["Voltage sensor calibration error","Brief transient"],
              "Check the pack's cell health and connections; compare against current draw.","Repeat with a fully charged known-good pack and compare minimum voltage at similar load.",
              "Measured voltage stayed below the configured low-voltage level.",heur=True,pt=e["pt"],extra_msgs=("PARM",)))

class Attitude(Module):
    ID="attitude.tracking";CAT="attitude";VEH={"ArduCopter"};MSGS={"ATT"};NEED={"ATT"}
    def __init__(s,c): super().__init__(c); s.w={a:Watch(15,1e6,1e6) for a in("Roll","Pitch","Yaw")}; s.sq={}; s.mx={}
    def on(s,n,r,t):
        if s.ctx.armed is False: return
        for a in s.w:
            d,v=r.get("Des"+a),r.get(a)
            if d is None or v is None: continue
            e=abs((v-d+180)%360-180) if a=="Yaw" else abs(v-d); s.w[a].add(t,e)
            q=s.sq.setdefault(a,[0,0.0]); q[0]+=1; q[1]+=e*e; s.mx[a]=max(s.mx.get(a,0),e)
    def fin(s):
        s.meas={a:{"rms_deg":math.sqrt(q[1]/q[0]),"max_deg":s.mx[a],"samples":q[0]} for a,q in s.sq.items()}
        s.lim.append("rate-loop, PID, oscillation and overshoot analysis are not implemented")
        for a,w in s.w.items():
            for e in w.top(5):
                s.out.append(s.F(f"ATT-TRK-{a}",f"Sustained {a.lower()} tracking error","medium",e["t0"],e["t1"],round(e["pv"],1),"deg",
                  "|desired - actual| > 15 deg for >= 1 s (peak reported)","Project heuristic, not an ArduPilot threshold","ATT",a,e["n"],
                  ["Mechanical failure or thrust loss","Control saturation","Strong wind","Poor tuning"],
                  ["Deliberate fast command change","Wind gusts"],"Check motor outputs and vibration at the same time.","Hover and gentle step inputs; confirm actual follows desired.",
                  f"Actual {a.lower()} differed from the commanded value for an extended period. The cause is not identified here.",heur=True,pt=e["pt"],extra_msgs=("ATT",)))

class Rc(Module):
    ID="rc.link";CAT="rc";VEH={"ArduCopter","ArduPlane","ArduRover"};MSGS={"RCIN","ERR"}
    ERRS={2:("Radio: late frame (no receiver update for 2 s)","medium",{2},True),5:("Radio failsafe","high",None,False),8:("GCS failsafe","medium",None,False)}
    def __init__(s,c): super().__init__(c); s.r={}
    def on(s,n,r,t):
        for k in("C1","C2","C3","C4"):
            if r.get(k) is not None: a=s.r.setdefault(k,[r[k],r[k]]); a[0]=min(a[0],r[k]); a[1]=max(a[1],r[k])
    def fin(s):
        s.meas={"rcin_ranges":s.r}; s.lim.append("RSSI/link quality and GCS interruptions are not analysed; absence of ERR cannot prove a healthy link")
        if not s.r: s.lim.append("no RCIN messages in log")

class Events(Module):
    ID="events.failsafe";CAT="events";VEH={"ArduCopter","ArduPlane","ArduRover"};MSGS={"ERR","MODE"}
    ERRS={9:("Fence failsafe","medium",None,False),10:("Flight mode change failed","medium",None,False),12:("Crash check: crash detected","critical",{1},True),
          18:("Barometer error","medium",None,False),19:("CPU load watchdog","medium",None,False),25:("Thrust loss check","high",None,False),29:("Vibration failsafe","high",None,False)}
    def __init__(s,c): super().__init__(c); s.modes=0
    def on(s,n,r,t): s.modes+=1
    def fin(s): s.meas={"mode_records":s.modes}; s.lim.append("unexpected mode-transition detection is not implemented; flight phases beyond prearm/armed/disarmed are not identified")

class Oscillation(Module):
    ID="control.oscillation";CAT="oscillation";VEH={"ArduCopter"};MSGS={"RATE"};NEED={"RATE"}
    AX=(("Roll","RDes","R"),("Pitch","PDes","P"),("Yaw","YDes","Y")); H=2.0; A=10.0
    def __init__(s,c):
        super().__init__(c); s.st={a:{"sg":0,"x":collections.deque(),"pk":0.0,"pt":0,"w":Watch(5,1e6,1e6),"mx":0} for a,_,_ in s.AX}
    def on(s,n,r,t):
        if s.ctx.armed is False: return
        for a,d,v in s.AX:
            if r.get(d) is None or r.get(v) is None: continue
            e=r[d]-r[v]; st=s.st[a]; sg=1 if e>s.H else -1 if e<-s.H else 0
            if sg and st["sg"] and sg!=st["sg"]: st["x"].append(t)
            if sg: st["sg"]=sg
            while st["x"] and t-st["x"][0]>2e6: st["x"].popleft()
            if abs(e)>=st["pk"] or t-st["pt"]>2e6: st["pk"]=abs(e); st["pt"]=t
            st["mx"]=max(st["mx"],abs(e)); st["w"].add(t,len(st["x"]) if st["pk"]>=s.A else 0)
    def fin(s):
        s.meas={a:{"max_abs_rate_error":st["mx"],"unit":"deg/s (assumed; unit metadata is not in the log)"} for a,st in s.st.items() if st["mx"]}
        s.lim.append("indicator = sign changes of (desired - actual rate) inside a 2 s window; no spectrum/frequency analysis; cause is never inferred here")
        for a,st in s.st.items():
            for e in st["w"].top(5):
                s.out.append(s.F(f"OSC-{a}",f"Rate-loop oscillation indicator on {a.lower()} axis","medium",e["t0"],e["t1"],e["pv"],"sign changes in 2 s",
                  ">=6 sign changes of rate error within 2 s with |error| >= 10 deg/s, sustained >=1 s (deadband 2 deg/s)","Project heuristic, not an ArduPilot threshold; needs calibration on real logs",
                  "RATE",{"Roll":"RDes/R","Pitch":"PDes/P","Yaw":"YDes/Y"}[a],e["n"],
                  ["Excessive gains or tuning","Vibration or noise entering the rate loop","Actuator saturation or ESC/motor response limits","Mechanical looseness"],
                  ["Deliberate rapid commands","Wind gusts","Logging rate aliasing"],"Review vibration and motor-saturation findings for the same interval; inspect mechanics before any tuning change.",
                  "Fly a gentle hover and confirm the rate error stays small without repeated sign changes.",
                  f"The {a.lower()} rate error changed sign repeatedly. This describes the observed behaviour only; the cause is not established.",heur=True,pt=e["pt"],ev=[]))
class AltTrack(Module):
    ID="control.altitude";CAT="drift";VEH={"ArduCopter"};MSGS={"CTUN"};NEED={"CTUN"}
    def __init__(s,c): super().__init__(c); s.w=Watch(2.0,1e6,3e6); s.mx=0
    def on(s,n,r,t):
        if s.ctx.armed is False or r.get("DAlt") is None or r.get("Alt") is None: return
        e=abs(r["DAlt"]-r["Alt"]); s.mx=max(s.mx,e); s.w.add(t,e)
    def fin(s):
        s.meas={"max_altitude_error_m":s.mx}; s.lim.append("position, attitude and estimator-based drift analysis are not implemented; altitude error does not separate commanded movement from drift")
        for e in s.w.top(5):
            s.out.append(s.F("ALT-TRK","Sustained altitude tracking error","medium",e["t0"],e["t1"],round(e["pv"],2),"m","|desired - actual altitude| > 2 m for >= 3 s",
              "Project heuristic, not an ArduPilot threshold","CTUN","DAlt/Alt",e["n"],["Insufficient thrust or battery sag","Barometer or vibration problems","Poor altitude-control tuning"],
              ["Large deliberate altitude command","Barometer drift from temperature/airflow"],"Check battery, vibration and barometer-related findings at the same time.",
              "Hover at constant altitude and confirm actual altitude follows desired.","Actual altitude stayed away from the desired value for an extended period; commanded changes are not excluded.",heur=True,pt=e["pt"],extra_msgs=("CTUN",)))

MODS=[Imu,Ekf,Gps,Compass,Motor,Battery,Attitude,Oscillation,AltTrack,Rc,Events]
GRAPHS=[("IMU-",["Vibration"]),("EKF-",["EKF test ratios"]),("GPS-",["GPS satellites","GPS HDop"]),("BAT-",["Battery voltage","Current"]),("MOT-",["Motor / servo outputs"]),
 ("ATT-TRK-Roll",["Roll"]),("ATT-TRK-Pitch",["Pitch"]),("ATT-TRK-Yaw",["Yaw"]),("OSC-Roll",["Roll rate","Rate tracking error"]),("OSC-Pitch",["Pitch rate","Rate tracking error"]),
 ("OSC-Yaw",["Yaw rate","Rate tracking error"]),("ALT-TRK",["Altitude"])]
def build(ctx):
    mods=[M(ctx) for M in MODS]; route={}
    for m in mods:
        for k in m.MSGS: route.setdefault(k,[]).append(m)
    return mods,route
def finalize(mods,ctx,vehicle,events,lo):
    a=None
    for e in sorted(events,key=lambda e:e["time_us"]):
        if e["type"]=="armed" and a is None: a=e["time_us"]
        elif e["type"]=="disarmed" and a is not None: ctx.arms.append((a,e["time_us"])); a=None
    if a is not None: ctx.arms.append((a,None))
    res=[]
    for m in mods:
        if vehicle in m.VEH: res.append(m.finish())
        else: res.append({"module":m.ID,"category":m.CAT,"status":"not_applicable","reason":"vehicle not supported or unknown","findings":[],"measurements":{},"limitations":[]})
    allf=[f for r in res for f in r["findings"]]; cnt=collections.Counter()
    for f in sorted(allf,key=lambda f:(f["start_us"],f["rule_id"])):
        cnt[f["rule_id"]]+=1; f["id"]=f'{f["rule_id"]}#{cnt[f["rule_id"]]}'
        f["start_s"]=round((f["start_us"]-lo)/1e6,3) if lo is not None else None
        f["end_s"]=round((f["end_us"]-lo)/1e6,3) if lo is not None and f["end_us"] else None
        f["phase"]=ctx.phase(f["start_us"])
        f["graph_groups"]=next((g for p,g in GRAPHS if f["rule_id"].startswith(p)),[])
    for f in allf:
        f["temporally_coincident"]=sorted(g["id"] for g in allf if g is not f and g["category"]!=f["category"] and
          g["start_us"]-5e6<=(f["end_us"] or f["start_us"]) and f["start_us"]<=(g["end_us"] or g["start_us"])+5e6)
    return res
