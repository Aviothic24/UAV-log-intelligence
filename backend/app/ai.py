"""Claude explanation layer. Receives findings/evidence only (never the BIN). Consent required; deterministic fallback."""
import os, re, json
URL="https://api.anthropic.com/v1/messages"
SYSTEM=("You are an engineering assistant explaining results of a deterministic ArduPilot log analysis. Use ONLY the supplied JSON. "
 "Cite findings as [ID] using ids exactly as given. Never invent measurements, messages, parameters or values. Never call a cause confirmed unless its label is "
 "confirmed_by_recorded_evidence. Always include contradicting evidence and missing information. Never say the flight or aircraft was safe. If data is insufficient, say so. Mark your text as AI-generated interpretation.")
def payload_for_ai(r):
    fs=[f for m in r["diagnostics"] for f in m["findings"]]
    return {"firmware":r["firmware"],"data_quality":r["quality"]["status"],"findings":[{k:f[k] for k in("id","title","severity","measured","criterion","messages","fields","phase","start_s","confidence","potential_causes","alternative_explanations","contradictory_evidence")} for f in fs],
      "investigations":r.get("investigations",[]),"module_status":{m["module"]:m["status"] for m in r["diagnostics"]},"limitations":{m["module"]:m["limitations"] for m in r["diagnostics"]}}
def deterministic_summary(p):
    c={}
    for f in p["findings"]: c[f["severity"]]=c.get(f["severity"],0)+1
    L=[f"Deterministic summary (not AI). Findings: {len(p['findings'])} {c}. Data quality: {p['data_quality']}."]
    L+=[f"- [{f['id']}] {f['severity']}: {f['title']} ({f['measured']['value']} {f['measured']['unit']})" for f in p["findings"][:15]]
    L+=[f"- {i['id']}: {i['title']}; top hypothesis: {i['hypotheses'][0]['hypothesis']} [{i['hypotheses'][0]['label']}]" for i in p["investigations"]]
    return "\n".join(L)
def validate(text,p):
    ids={f["id"] for f in p["findings"]}; bad=[]
    bad+=[f"cites unknown id [{i}]" for i in re.findall(r"\[([A-Za-z0-9_.\-]+#\d+)\]",text) if i not in ids]
    if re.search(r"\bconfirmed\b",text,re.I) and not any(h["label"]=="confirmed_by_recorded_evidence" for i in p["investigations"] for h in i["hypotheses"]) and not any(e for i in p["investigations"] for e in i.get("recorded_events",[])): bad.append("uses 'confirmed' without a confirmed label")
    if re.search(r"(was|is|are) (safe|healthy)|safe to fly",text,re.I): bad.append("makes a safety/health claim")
    return bad
def post(url,headers,body):
    import httpx; r=httpx.post(url,headers=headers,json=body,timeout=60); r.raise_for_status(); return r.json()
POST=post
def explain(report,question,consent):
    if consent is not True: raise PermissionError("explicit consent required")
    p=payload_for_ai(report); key=os.environ.get("ANTHROPIC_API_KEY")
    if not key: return {"ai_available":False,"ai_generated":False,"text":deterministic_summary(p),"note":"cloud AI not configured"}
    try:
        model=os.environ.get("CLAUDE_MODEL","claude-sonnet-5-5")
        d=POST(URL,{"x-api-key":key,"anthropic-version":"2023-06-01","content-type":"application/json"},
          {"model":model,"max_tokens":1500,"system":SYSTEM,"messages":[{"role":"user","content":f"Analysis JSON:\n{json.dumps(p)}\n\nTask: {question or 'Summarise the flight and explain the findings and competing explanations.'}"}]})
        t="".join(b.get("text","") for b in d["content"] if b.get("type")=="text")
        return {"ai_available":True,"ai_generated":True,"model":model,"text":t,"grounding_warnings":validate(t,p)}
    except Exception:
        return {"ai_available":False,"ai_generated":False,"text":deterministic_summary(p),"note":"cloud AI unavailable; deterministic result shown"}
