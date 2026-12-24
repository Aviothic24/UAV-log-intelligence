# Engineering analysis layer
Doc ULI-ENG-001 | Rev A | 2026-12-23 | Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

**Root cause** (`rootcause.py`): INV-VIB, INV-BAT, INV-NAV group findings, build a timeline (findings, modes, arm events, ERR) within 5 s of the trigger span, and rank hypotheses by evidence. A finding that starts more than 1 s before the proposed cause counts as contradicting. Labels (`LABELS`): confirmed_by_recorded_evidence (firmware-logged events only), strongly_supported (>=3 supports, 0 contradictions), suspected, possible, insufficient_evidence. Load/depletion split in INV-BAT uses a 50%/80% current heuristic. EKF innovations, per-IMU comparison, RPM/ESC and cell data are not analysed and appear as missing information.

**Recommendations** (`recommend.py`): grouped by finding family; each has addresses, reason, evidence, expected result, risk, verification, specialist flag. Never a proposed parameter value.

**Parameters** (`params.py`): recorded values come from PARM. Metadata is "verified" only when an official pdef file for that vehicle and firmware version has been loaded; none is bundled, so all lookups currently return `unverified`. The loader's expected file layout is an assumption, tested only with a synthetic fixture.

**AI** (`backend/app/ai.py`, `POST /v1/explain`): explicit consent required; sends findings, investigations and limitations only (no BIN, no file hash); key from `ANTHROPIC_API_KEY` on the server; output checked for unknown ids, "confirmed" without a confirmed label and safety claims; deterministic summary if the API is missing or fails. Never run against the real API in this project; tested with a fake transport. The Android app has no AI screen yet.

**Report** (`report.py`): offline dependency-free PDF writer. **Compare** (`compare.py`): refuses different vehicles or motor configurations; marks firmware/parameter differences as limited.

**Data handling:** the app keeps the BIN copy, `result.json` and earlier `result.<time>.json` analyses in private app storage (not separately encrypted yet). Nothing leaves the device unless the user exports a PDF or, in future, consents to cloud AI. Backend must not log request bodies.

**Not implemented:** Android screens for AI assistant, settings/consent, flight comparison and per-flight report history; Room database; detail view per finding beyond the card; related-graph auto-selection; official parameter metadata download.

## Task 6 additions (v0.6.0)
- **Author:** Rohit Kumar Rathore, RohitRathore.uavision@gmail.com (app, reports, docs). Office logo: `android/.../res/drawable-nodpi/logo.png` (unmodified) and `engine/uavlog/assets` (same pixels, for the PDF).
- **Report format** measured from the supplied office .docx: A4; margins L/R 45.35 pt, top 76.55 pt, bottom 65.2 pt; header = logo + company + title/date with a 1 pt navy (1F2A44) rule; footer = rule + company/prepared-by/document number + page number. Georgia is not embeddable, so headings use Times-Bold; body is Times. The template's body styles and tables were not specified (it is a header/footer template with one title line), so section numbering and table styling are this project's own, in the template's colours.
- **RATE/PID graphs:** field mappings are read from the log itself; absent fields are not drawn and listed as unavailable. Units come from the log's FMTU; when absent they are shown as "unit not recorded in log" (the supplied real log has none). Mapping validated structurally on the real ArduPlane 3.8 log (RATE and PIDR/P/Y definitions); not checked against other firmware.
- **New rules:** OSC-Roll/Pitch/Yaw (rate-error sign changes) and ALT-TRK (altitude tracking): both project heuristics, Copter only, synthetic tests only.
- **Not done:** per-IMU comparison, overshoot/response delay, attitude/position drift, compass and ESC rules, official parameter metadata, full-resolution fetch from the Android UI (engine function exists), selected-graph export from the UI (engine supports it), splash animation execution test (static checks only), an AI screen.
