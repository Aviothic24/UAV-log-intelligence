# UI upgrade (0.7.0)
Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

## What was built (0.7.1)
- **Interactive graph cursor** (`Charts.kt`): touch or slide on a graph to move a vertical cursor shared by all graphs, with a marker on each signal and a compact tooltip showing only the time and the signal values (units shown when the log has them). Values come from the nearest recorded sample; nothing is interpolated. Horizontal drag = cursor (default) or pan (**Mode** button); vertical swipes still scroll. **Full-rate data** re-reads the original BIN for the visible window (max 120 s). Drawing is cached and reduced to one min/max pair per pixel column when dense.
- **UI** (`Ui.kt`): expandable `Section` cards, severity/status chips, new Overview and finding detail with key facts first.
- **Hand-drawn pen sketches** (`Sketches.kt`): low-contrast, wobbly double-stroke sketches (airframe, flight controller, motor/ESC/prop, battery/power, GNSS, RC transmitter) in the lower half of each page behind the content. Not on the Graphs page. No header banners.
- **Start-up** (`Intro.kt`, `Art.kt`): 7 s, tap to skip. Application name and author at the top; an original vector hexacopter with spinning rotors approaches; a second aircraft loses stability and falls toward a crashed airframe (open body, exposed board, battery pack, wires, snapped arms) lying at the bottom; an indeterminate loader with only the text "Loading…". All artwork is drawn in code; no photograph is used anywhere in the app.

## Changing the artwork
Drone and wreck: `drawDrone()` / `drawWreck()` in `Art.kt`. Sketches: `pen()` in `Sketches.kt` (sketch opacity: `0.15f`). Logo: `drawable-nodpi/logo.png` (+ `engine/uavlog/assets/*` for PDFs). Splash length: `INTRO_MS`.

## Not done / limitations
- The start-up illustration is a generic hexacopter drawing, not a depiction of the owner's specific aircraft (by request).
- No pinch zoom (zoom buttons and Pan mode remain). Cursor is shared across graphs; the tooltip on graphs not being touched shows the same time.
- Full-rate data is loaded on request, per visible window; zooming does not load it automatically.
- Not compiled or run on a device by the author of this change; see the build report.
