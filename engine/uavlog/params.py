"""Parameter metadata: only entries loaded from a supplied official pdef file (per vehicle+version) are 'verified'."""
class PdefStore:
    def __init__(s): s.d={}
    def load(s,data,vehicle,version,source):
        found={}
        def walk(x):
            for k,v in x.items():
                if isinstance(v,dict):
                    if "Description" in v: found[k.split(":")[-1]]=v
                    else: walk(v)
        walk(data); s.d[(vehicle,version)]={"source":source,"params":found}; return len(found)
    def lookup(s,name,vehicle,version):
        e=s.d.get((vehicle,version))
        if not e: return {"status":"unverified","reason":f"no official metadata loaded for {vehicle} {version}"}
        p=e["params"].get(name)
        if not p: return {"status":"not_in_metadata","reason":f"{name} not listed for {vehicle} {version}; may be deprecated, renamed or unsupported","source":e["source"]}
        rg=p.get("Range") or {}
        return {"status":"verified","description":p.get("Description"),"units":p.get("Units"),"range":[rg.get("low"),rg.get("high")] if rg else None,"values":p.get("Values"),"source":e["source"]}
STORE=PdefStore()
