"""Streaming pure-stdlib DataFlash reader. Accepts bytes or mmap."""
import struct, math
HEAD=b"\xa3\x95"
CODE={'a':'64s','b':'b','B':'B','h':'h','H':'H','i':'i','I':'I','f':'f','d':'d','n':'4s','N':'16s','Z':'64s',
      'c':'h','C':'H','e':'i','E':'I','L':'i','M':'B','q':'q','Q':'Q','g':'e'}
SCALE={'c':.01,'C':.01,'e':.01,'E':.01,'L':1e-7}
class Cancelled(Exception): pass
def _s(b): return b.split(b"\0")[0].decode("ascii","replace")

class Log:
    def __init__(self,data,progress=None,cancelled=None):
        self.data=data; self.progress=progress; self.cancelled=cancelled
        self.bad_bytes=0; self.truncated=False
        self.unknown={}        # msg id -> {count, first_offset}
        self.undecodable={}    # name -> [(offset,length)], raw bytes stay reachable
        self.formats={}; self._c={}
        self._define(128,"FMT",89,"BBnNZ",["Type","Length","Name","Format","Columns"])
    def _define(self,t,name,length,fmt,cols):
        if t!=128 and name=="FMT": name=f"FMT_{t}"  # only type 128 describes formats
        self.formats[t]=(name,length,fmt,cols)
        try:
            s=struct.Struct("<"+"".join(CODE[c] for c in fmt))
            self._c[t]=s if s.size==length-3 and len(cols)==len(fmt) else None
        except (KeyError,struct.error): self._c[t]=None
    def raw(self,offset,length): return bytes(self.data[offset:offset+length])
    def records(self):
        d=self.data; i=0; n=len(d); k=0
        while i+3<=n:
            f=self.formats.get(d[i+2]) if d[i:i+2]==HEAD else None
            if not f:
                if d[i:i+2]==HEAD:
                    u=self.unknown.setdefault(d[i+2],{"count":0,"first_offset":i}); u["count"]+=1
                j=d.find(HEAD,i+1); j=n if j<0 else j
                self.bad_bytes+=j-i; i=j; continue
            name,length,fmt,cols=f; t=d[i+2]
            if i+length>n: self.truncated=True; break
            k+=1
            if not k%5000:
                if self.cancelled and self.cancelled(): raise Cancelled()
                if self.progress: self.progress(i/n)
            s=self._c[t]
            if s is None:
                self.undecodable.setdefault(name,[]).append((i,length)); i+=length; continue
            row={}
            for c,key,v in zip(fmt,cols,s.unpack_from(d,i+3)):
                if c in "nNZ": v=_s(v)
                elif c=='a': v=list(struct.unpack("<32h",v))
                elif c in SCALE: v=v*SCALE[c]
                elif c in "fdg" and not math.isfinite(v): v=None
                row[key]=v
            if t==128 and row["Type"]!=128 and row["Length"]>=3:
                self._define(row["Type"],row["Name"],row["Length"],row["Format"],row["Columns"].split(","))
            yield name,row
            i+=length
        if self.progress: self.progress(1.0)
