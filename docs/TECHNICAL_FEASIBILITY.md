# Technical feasibility
Doc ULI-FEA-001 | Rev A | 2026-12-21 | Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

**Verdict: feasible.**
- BIN is self-describing (`0xA3 0x95`, id, payload; `FMT` defines layouts).
- Firmware is read from `MSG` text; `VER` support still to add.
- Parameters come from `PARM`. Metadata source to verify: autotest.ardupilot.org per-vehicle `apm.pdef` files; historical version coverage is a gap.
- Chaquopy 17.2.0 (Oct 2026) offers NumPy/SciPy/Pandas, but the core avoids them. pymavlink on Chaquopy is unverified and not needed.

| Risk | Mitigation |
|---|---|
| Large logs exhaust phone memory (engine reads whole file) | mmap, streaming, downsampling |
| Own decoder diverges from pymavlink | parity tests on real logs |
| Thresholds misapplied | per-vehicle rules, cited, engineer review |
| No validated log set | you supply labelled logs |
| pymavlink is LGPL | test-only dependency |

Not yet done: full review of the supplied documentation links; units (`FMTU`/`MULT`); instance fields.
