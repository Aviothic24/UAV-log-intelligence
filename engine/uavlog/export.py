"""Time series to SQLite: one table per message type."""
import json, sqlite3, os
from .analysis import analyze_file
def _q(s): return '"'+s.replace('"','""')+'"'
def _v(v):
    if isinstance(v,list): return json.dumps(v)
    return str(v) if isinstance(v,int) and v>2**63-1 else v
def export(path,db,**kw):
    tmp=db+".part"
    if os.path.exists(tmp): os.remove(tmp)
    con=sqlite3.connect(tmp); tables={}; seen=set()
    def sink(name,row):
        key=(name,tuple(row))
        if key not in tables:
            t=name
            while t.lower() in seen: t+="_"
            seen.add(t.lower()); cols=[]; low=set()
            for c in row:
                while c.lower() in low: c+="_"
                low.add(c.lower()); cols.append(c)
            con.execute(f"CREATE TABLE {_q(t)} ({','.join(map(_q,cols))})")
            tables[key]=f"INSERT INTO {_q(t)} VALUES ({','.join('?'*len(cols))})"
        con.execute(tables[key],[_v(v) for v in row.values()])
    try:
        report=analyze_file(path,sink=sink,**kw); con.commit(); con.close(); os.replace(tmp,db)
        return report
    finally:
        con.close()
        if os.path.exists(tmp): os.remove(tmp)
