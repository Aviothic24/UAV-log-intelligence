"""Static and asset checks for the UI upgrade. The Kotlin code is NOT compiled or executed by these tests."""
import pathlib, re
from PIL import Image
import numpy as np
K=pathlib.Path("android/app/src/main/java/com/yottec/uavlog"); RES=pathlib.Path("android/app/src/main/res")
def src(n): return (K/n).read_text()
def test_drone_asset_is_transparent_cropped_and_light():
    p=RES/"drawable-nodpi/drone.png"; im=Image.open(p); a=np.array(im.convert("RGBA"))[:,:,3]
    assert im.mode=="RGBA" and im.width<=1100 and p.stat().st_size<800_000
    assert (a==0).mean()>0.4 and (a==255).mean()>0.02                      # real transparency plus solid drone pixels
    ys,xs=np.where(a>0); assert xs.min()<=12 and ys.min()<=12              # tightly cropped (10 px margin)
def test_asset_script_keeps_geometry_rules():
    t=pathlib.Path("tools/process_drone.py").read_text(); assert "UnsharpMask" in t and "resize" in t and not re.search(r"\.(rotate|transform|affine)\(|ImageChops|paste\(", t)
def test_cursor_chart_uses_recorded_samples_only():
    c=src("Charts.kt"); assert "fun nearestIdx" in c and "detectHorizontalDragGestures" in c and "detectTapGestures" in c and "drawWithCache" in c
    assert "not interpolated" in c and "lerp" not in c.lower() and "interpolate(" not in c
    assert "unit not in log" in c and "coerceIn(0f, (boxW - tipW)" in c       # unit never invented; tooltip clamped to the graph
def test_full_rate_path_reads_original_log():
    s=src("Store.kt"); assert "full_series" in s and 'File(d, "log.bin")' in s and "120f" in s
def test_graph_page_has_no_decorations():
    m=src("MainActivity.kt"); assert "if (s.tab != 6) Blueprint(" in m and "6 -> Graphs(" in m
    g=m[m.index("@Composable fun Graphs("):]; g=g[:g.index("\n}\n")]
    assert "Blueprint" not in g and "drawable.drone" not in g
def test_blueprints_on_other_pages_and_expandable_sections():
    u=src("Ui.kt"); assert all(f'"{k}" ->' in u or k=="rc" for k in("airframe","fc","motor","power","gps")) and "fun Section(" in u and "fun SevChip(" in u
    assert u.count("Section(")>=8 and "FindingDetail" in u
def test_intro_is_seven_seconds_uses_owner_drone_only_and_is_honest():
    i=src("Intro.kt"); assert "INTRO_MS = 7000" in i and "clickable" in i and "Rohit Kumar Rathore" in i
    assert set(re.findall(r"R\.drawable\.(\w+)",i))=={"drone","logo"} and i.count("R.drawable.drone")==2
    assert "timed animation" in i and "not animated" in i
def test_resources_and_branding_present():
    for f in("drawable-nodpi/drone.png","drawable-nodpi/logo.png","values/themes.xml"): assert (RES/f).exists(),f
    assert "installSplashScreen" in src("MainActivity.kt") and 'versionName="0.7.0"' in pathlib.Path("android/app/build.gradle.kts").read_text()
