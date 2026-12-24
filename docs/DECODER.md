# DataFlash decoder
Doc ULI-DEC-001 | Rev A | 2026-12-21 | Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

Run: `PYTHONPATH=engine python3 -m uavlog flight.bin --json out.json --db series.db`

- `decoder.py`: streaming reader over mmap; progress and cancel callbacks; resynchronises after damage. `Log.raw(offset,length)` reads original bytes.
- `analysis.py`: contract 1.1 (firmware, events, modes, sensors, parameters, definitions, quality).
- `export.py`: SQLite, one table per message type.
- `modes.json`: generated from pymavlink's mode tables.

## Known limitations
- Real-log validation is one 64 KB, ~1 s ArduPlane 3.8.2-dev excerpt (pymavlink `tests/test.BIN`, LGPL project). No Copter, VTOL, Rover or Sub real logs yet.
- BIN has no checksum, so silent value corruption cannot be detected.
- Undefined message IDs have unknown length: counted with first offset, not decoded.
- Firmware comes from `MSG` text only (`VER` not used). Parameter units and metadata are not available yet.
- Duration is log time span, not flight time.
- Instances are detected by field name (`I`, `Instance`, `C`), not FMTU.
- Progress and cancel are not yet wired into the Android UI or the API; neither runs a background job queue.
