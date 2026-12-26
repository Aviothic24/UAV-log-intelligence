"""Static checks for the UI upgrade. The Kotlin code is NOT compiled or executed by these tests."""
import pathlib, re
K=pathlib.Path("android/app/src/main/java/com/yottec/uavlog"); RES=pathlib.Path("android/app/src/main/res")
def src(n): return (K/n).read_text()
def allkt(): return "\n".join(p.read_text() for p in K.glob("*.kt"))
def test_owner_drone_photo_removed_everywhere():
    assert not (RES/"drawable-nodpi/drone.png").exists() and "R.drawable.drone" not in allkt() and not pathlib.Path("tools/process_drone.py").exists()
def test_cursor_readout_is_time_and_values_only():
    c=src("Charts.kt"); tip=c[c.index('Text("t = '):c.index("  series.forEachIndexed { i, sr -> Text(sr.name")]
    assert not any(x in tip.lower() for x in ("recorded sample","not interpolated","ms from cursor","unit not in log"))
    assert tip.count("Text(")==3 and "sr.v[k]" in tip and ": no data" in tip      # time header, one value line per signal, empty-signal fallback
    assert "fun nearestIdx" in c and "detectHorizontalDragGestures" in c and "drawWithCache" in c and "lerp" not in c.lower()   # still real samples, never interpolated
    assert "coerceIn(0f, (boxW - tipW)" in c                                           # tooltip stays inside the graph
def test_full_rate_path_reads_original_log():
    s=src("Store.kt"); assert "full_series" in s and 'File(d, "log.bin")' in s and "120f" in s
def test_header_banners_removed_and_pen_sketches_not_on_graph_page():
    m=src("MainActivity.kt"); assert "Blueprint" not in allkt() and "if (s.tab != 6) PenSketch(" in m and "6 -> Graphs(" in m
    g=m[m.index("@Composable fun Graphs("):]; g=g[:g.index("\n}\n")]; assert "PenSketch" not in g
    assert m.count("PenSketch(")>=4                                                    # tabs, home, settings, finding detail
    s=src("Sketches.kt"); assert "double-pass" in s and "Random(kind.hashCode())" in s and "0.15f" in s       # hand-drawn, seeded, low contrast
    assert all(f'"{k}" ->' in s for k in("airframe","fc","motor","power","gps"))
def test_intro_spec():
    i=src("Intro.kt"); a=src("Art.kt")
    assert "INTRO_MS = 7000" in i and "clickable" in i and 'Text("Loading…"' in i
    assert "Starting up" not in i and "tap to skip" not in i.lower() and "LinearProgressIndicator" not in i
    assert i.index('"UAV Log Intelligence"')<i.index('Text("Loading…"') and "Rohit Kumar Rathore" in i       # name on top, loader below
    assert "drawDrone(" in i and "drawWreck(" in i and "fun DrawScope.drawWreck" in a and "fun LoaderRing" in a
    assert set(re.findall(r"R\.drawable\.(\w+)",i))=={"logo"}
def test_resources_branding_version():
    for f in("drawable-nodpi/logo.png","values/themes.xml"): assert (RES/f).exists(),f
    assert "installSplashScreen" in src("MainActivity.kt") and 'versionName="0.7.1"' in pathlib.Path("android/app/build.gradle.kts").read_text()
    assert "Rohit Kumar Rathore" in src("MainActivity.kt")
