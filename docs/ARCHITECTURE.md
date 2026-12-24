# Architecture
Doc ULI-ARC-001 | Rev A | 2026-12-21 | Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

- **Android:** Compose UI → ViewModel → repository (Room, later) → Chaquopy → `engine/uavlog`. WorkManager for long imports.
- **Backend:** FastAPI → job queue → worker running the same engine; PostgreSQL; S3-compatible object storage.
- **Parity:** one engine, one contract (`schemas/analysis.schema.json`), versioned engine and ruleset.
- **Decoder:** own pure-Python reader; pymavlink is the test reference. Raw BIN is never modified.
- **Diagnostics:** one module each, with vehicle applicability; missing data = `unavailable`.
- **Root cause (planned):** timestamped events + evidence graph; confirmed / suspected / contributing / hypothesis.
- **Parameters (planned):** metadata keyed by vehicle+version; recommendation needs recorded value, evidence, official reference and human approval. Read-only to the flight controller. Defaults are never shown as configured values.
- **AI/RAG (planned):** backend only. Sends findings, evidence and retrieved official docs (never the BIN) to the Claude API (`claude-sonnet-5-5`, configurable), after consent. PostgreSQL + pgvector; output must cite evidence IDs.
- **Database:** users, organisations, vehicles, configurations, flights, log_files, analysis_runs, parameter_snapshots, events, findings, evidence, root_causes, recommendations, parameter_metadata, knowledge_documents, reports.
- **Screens:** dashboard, import, validation, overview, timeline, graphs, 3D replay, findings, root cause, recommendations, assistant, reports, fleet, settings.
- **PDF (planned):** Android `PdfDocument` offline; server renderer in cloud; same report model.
- **Security (planned):** TLS, token auth, roles, per-organisation isolation, server-side API keys, Keystore, size limits, audit log, retention and deletion.
