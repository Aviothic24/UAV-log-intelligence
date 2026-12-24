# Diagnostic engine (ruleset 1.0, contract 1.2)
Doc ULI-DIA-001 | Rev A | 2026-12-21 | Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

Code: `engine/uavlog/diag.py`. Streaming: each module sees records once and keeps only counters and threshold episodes. Findings are anomalies only; plain statistics go in `measurements`. Missing data gives `unavailable`/`not_applicable` plus `limitations`.

| Rule | Vehicles | Logic | Threshold and source |
|---|---|---|---|
| IMU-VIB-* | Copter | VIBE VibeX/Y/Z >30 medium, >60 high (armed only) | ArduPilot docs, verified |
| IMU-CLIP-* | Copter | VIBE Clip or Clip0-2 counter increases, per IMU | zero clipping expected; not re-verified |
| EKF-SV/SP/SH/SM | Copter | XKF4/NKF4 test ratio over threshold for >=1 s; >=1.0 high | recorded FS_EKF_THRESH, else 0.8; not re-verified |
| EKF-FS | Copter | XKF4/NKF4 FS non-zero (bits not decoded) | none |
| GPS-FIX/HDOP/NSATS | Copter | Status<3; HDop>2.0; NSats<12 while armed | HDop and NSats verified; fix enumeration not |
| BAT-VOLT | all | Volt below recorded BATT_LOW_VOLT for >=2 s; high below BATT_CRT_VOLT | aircraft parameters; dwell is a heuristic |
| MOT-SAT / MOT-BAL | Copter | output at MOT_PWM_MAX; spread of mean outputs. Motors from SERVOn_FUNCTION, else FRAME_CLASS | project heuristics; MOT-BAL is informational, low confidence |
| ATT-TRK-* | Copter | desired vs actual >15 deg for >=1 s | project heuristic |
| ERR-n | by table | firmware ERR events with resolution time | ERR table, verified where retrieved |

Confidence (`conf_v1`) is separate from severity: points for >=50 samples, >=1 s duration, corroboration, or a firmware-logged event; minus for degraded log quality or contradictory evidence. Findings list `temporally_coincident` ids from other categories within 5 s: coincidence, not causation.

## Not implemented
Accel/gyro anomalies, multi-IMU/GPS/compass comparison, EKF innovations/resets, GPS jumps, compass interference vs throttle, ESC telemetry, motor response, rate/PID analysis, oscillation/overshoot, RSSI/GCS link, unexpected mode transitions, flight phases beyond prearm/armed/disarmed, Plane/Rover/Sub/VTOL rules, cell voltage, capacity.

## Validation status
Synthetic logs only (`tests/test_diag.py`); no real Copter log has been analysed. Plan: collect labelled real logs per fault, measure false-positive and miss rates per rule, and calibrate heuristics before any severity change.
