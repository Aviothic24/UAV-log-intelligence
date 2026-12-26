# UI upgrade (0.7.0)
Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

## What was built
- **Interactive graph cursor** (`Charts.kt`): touch or slide on a graph to move a vertical cursor shared by all graphs; each graph shows a highlighted marker per signal and a tooltip (time, signal, recorded value, unit). Values are always the *nearest recorded sample*; when it is not exactly at the cursor, the tooltip states the offset in ms and says "not interpolated". Units come from the log; if the log has none, the tooltip says "unit not in log". Tooltip is clamped to the graph. Horizontal drag = cursor (default) or pan (button "Mode"); vertical swipes still scroll the page. "Full-rate data" re-reads the original BIN for the visible window (max 120 s) so the cursor can select true recorded samples. Drawing is cached per window and reduced to one min/max pair per pixel column when dense.
- **UI** (`Ui.kt`): expandable `Section` cards (everything stays available), severity/status chips (critical, high, medium, low, grey = unavailable), new Overview with drone card, new finding detail with the key facts first and technical detail in expandable sections, blueprint-style schematic banners on every page except Graphs (airframe, flight controller, motor/ESC/prop, battery/power, GNSS/telemetry, RC transmitter; generic schematics, not drawings of specific products).
- **Start-up** (`Intro.kt`): 7 s sequence with the owner's drone approaching, a dimmed second copy of the same drone losing stability and falling, branding fading in, a timed progress bar (labelled as a timed animation, not data loading), fade into the dashboard, tap to skip. Android's native splash screen is unchanged.
- **Drone asset** `res/drawable-nodpi/drone.png`: made by `tools/process_drone.py` from the owner's background-removed photograph: crop, edge-colour clean-up, mild contrast/sharpness. No shape was redrawn, moved or removed.

## Replacing assets
- New drone image: run `python tools/process_drone.py <cutout.png> android/app/src/main/res/drawable-nodpi/drone.png` (input must already have a transparent background).
- Logo: replace `drawable-nodpi/logo.png` (and `engine/uavlog/assets/*` for PDF reports).
- Splash length: `INTRO_MS` in `Intro.kt`.

## Not done / limitations
- **Propeller spin is not animated**: the photograph has no separate propeller layers, and drawing fake discs would alter the aircraft's look. Needed: separate propeller images (or a short video of the drone) to animate rotors.
- The falling background drone is the same photograph tilted and dimmed, not a different model or a crash video.
- No pinch zoom (zoom buttons and Pan mode remain). Cursor is shared across graphs; the tooltip on graphs not being touched shows the same time.
- Full-rate data is loaded on request, per visible window; zooming does not load it automatically.
- Not compiled or run on a device by the author of this change; see the build report.
