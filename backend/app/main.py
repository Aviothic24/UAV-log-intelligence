from fastapi import FastAPI, UploadFile, HTTPException
from uavlog import analyze
MAX=200*1024*1024
app=FastAPI(title="UAV Log Intelligence API",version="0.1.0")
@app.get("/v1/health")
def health(): return {"status":"ok"}
@app.post("/v1/analyses")
def create(file: UploadFile):
    """Development only: synchronous, unauthenticated, nothing stored."""
    data=file.file.read(MAX+1)
    if len(data)>MAX: raise HTTPException(413,"file too large")
    if data[:2]!=b"\xa3\x95": raise HTTPException(422,"not a DataFlash BIN")
    return analyze(data)

from pydantic import BaseModel
from . import ai
class ExplainIn(BaseModel):
    report: dict
    question: str = ""
    consent: bool = False
@app.post("/v1/explain")
def explain(b: ExplainIn):
    """Findings JSON only. Request bodies are never logged."""
    try: return ai.explain(b.report,b.question,b.consent)
    except PermissionError: raise HTTPException(403,"explicit user consent required")
