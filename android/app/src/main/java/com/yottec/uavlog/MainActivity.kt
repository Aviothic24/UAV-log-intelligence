package com.yottec.uavlog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    installSplashScreen()
    super.onCreate(b)
    if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
    setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Blue, secondary = Cyan, background = Navy, surface = Navy, onSurface = Color(0xFFE6EDF7), surfaceVariant = Panel)) {
      var intro by rememberSaveable { mutableStateOf(true) }
      Surface(Modifier.fillMaxSize(), color = Navy) {
        if (intro) Intro { intro = false } else Box(Modifier.safeDrawingPadding().padding(12.dp)) { App(viewModel()) } } } }
  }
}
val Navy = Color(0xFF0B1220); val Panel = Color(0xFF111A2B); val Cyan = Color(0xFF22D3EE); val Blue = Color(0xFF38BDF8); val Muted = Color(0xFF93A4BD)

@Composable fun Dashboard(s: Store) {
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(s::importLog) }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    item { Column { Text("UAV Log Intelligence", style = MaterialTheme.typography.headlineSmall)
      Text("Offline processing • ${s.flights.size} flight logs stored")
      Button({ pick.launch(arrayOf("*/*")) }, enabled = s.progress == null) { Text("Import BIN log") }
      s.progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
        TextButton(s::cancel) { Text("Cancel") } }
      Text(s.status) } }
    items(s.flights, key = { it.dir.name }) { f -> Card(Modifier.fillMaxWidth().clickable { s.show(f) }) { Row(Modifier.padding(12.dp)) {
      Column(Modifier.weight(1f)) { Text(f.name); Text(f.summary) }
      var sure by remember { mutableStateOf(false) }
      TextButton({ if (sure) s.delete(f) else sure = true }) { Text(if (sure) "Confirm" else "Delete") } } } }
  }
}

fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
@Composable fun Lines(l: List<String>) = LazyColumn { items(l) { Text(it, Modifier.padding(vertical = 4.dp)) } }

@Composable fun OverviewOld(j: JSONObject) {
  val r = j.getJSONObject("report"); val fw = r.getJSONObject("firmware"); val q = r.getJSONObject("quality")
  val sensors = r.getJSONObject("sensors")
  val out = mutableListOf(
    "Vehicle: ${if (fw.isNull("vehicle")) "Unknown" else fw.getString("vehicle")}",
    "Firmware: ${if (fw.isNull("version")) "Unknown" else fw.getString("version")}",
    "Log duration: ${if (r.isNull("duration_s")) "Unavailable" else "%.1f s".format(r.getDouble("duration_s"))}",
    "Arm/disarm events: ${r.getJSONArray("events").length().let { if (it == 0) "None recorded" else "$it" }}",
    "Data quality: ${q.getString("status")}", "Warnings: ${q.getJSONArray("warnings").let { w -> (0 until w.length()).joinToString("; ") { w.getString(it) }.ifEmpty { "none" } }}",
    "Sensor data: " + sensors.keys().asSequence().joinToString { "$it ${if (sensors.getBoolean(it)) "yes" else "no"}" })
  val ch = j.getJSONObject("channels")
  for (g in listOf("Altitude", "GPS speed", "GPS satellites", "Battery voltage", "Current", "Vibration")) {
    if (!ch.has(g)) out += "$g: unavailable"
    else ch.getJSONArray(g).objects().forEach { out += "${it.getString("name")}: min %.2f, max %.2f".format(it.getDouble("min"), it.getDouble("max")) }
  }
  r.getJSONArray("diagnostics").objects().forEach { d ->
    out += "Check ${d.getString("module")}: ${d.getString("status")}, ${d.getJSONArray("findings").length()} finding(s)" }
  Lines(out)
}

@Composable fun Timeline(s: Store, j: JSONObject) {
  val ev = remember(j) { j.getJSONArray("timeline").objects() }
  LazyColumn { items(ev) { e -> val t = e.getDouble("t").toFloat()
    Text("%.2f s  %s".format(t, e.getString("text")), Modifier.fillMaxWidth().clickable {
      s.from = maxOf(0f, t - 10); s.to = minOf(s.end, t + 10); s.cursor = t; s.tab = 6 }.padding(vertical = 10.dp)) } }
}

@Composable fun Data(j: JSONObject) {
  val r = j.getJSONObject("report")
  val l = remember(j) {
    val p = r.getJSONObject("parameters").getJSONObject("values"); val m = r.getJSONObject("messages")
    listOf("MESSAGE TYPES") + m.keys().asSequence().sorted().map { "$it: ${m.get(it)}" } +
      "RECORDED PARAMETERS" + p.keys().asSequence().sorted().map { "$it = ${p.get(it)}" }
  }
  Lines(l)
}

@Composable fun Graphs(s: Store, ch: JSONObject, missing: JSONObject?) {
  val groups = remember(ch) { ch.keys().asSequence().toList() }
  val chosen = s.selected ?: (if (s.focus.isNotEmpty()) groups.filter { it in s.focus } else groups.take(3)).toSet()
  fun window(a: Float, width: Float) { val w = width.coerceIn(minOf(0.5f, s.end), s.end)
    s.from = a.coerceIn(0f, s.end - w); s.to = s.from + w }
  Column {
    Row(Modifier.horizontalScroll(rememberScrollState())) { groups.forEach { g ->
      FilterChip(g in chosen, { s.selected = if (g in chosen) chosen - g else chosen + g }, { Text(g) }) } }
    if (missing != null && missing.length() > 0) Text("Not available in this log: " + missing.keys().asSequence().joinToString(", "), color = Muted, style = MaterialTheme.typography.labelSmall)
    Row(Modifier.horizontalScroll(rememberScrollState())) { listOf("Zoom +" to 0.5f, "Zoom −" to 2f).forEach { (n, k) -> TextButton({
        val w = (s.to - s.from) * k; window((s.from + s.to) / 2 - w / 2, w) }) { Text(n) } }
      TextButton({ window(0f, s.end) }) { Text("All") }
      OutlinedButton({ s.panMode = !s.panMode }) { Text(if (s.panMode) "Mode: Pan" else "Mode: Cursor") }
      TextButton({ s.loadFull(chosen) }, enabled = !s.fullBusy) { Text("Full-rate data") } }
    if (s.status.isNotEmpty()) Text(s.status, color = Muted, style = MaterialTheme.typography.labelSmall)
    Text("%.1f–%.1f s".format(s.from, s.to) + (s.cursor?.let { "  cursor %.2f s".format(it) } ?: ""))
    LazyColumn { items(groups.filter { it in chosen }) { g -> Chart(s, g, ch.getJSONArray(g), ::window) } }
  }
}

val palette = listOf(Color(0xFF4FC3F7), Color(0xFFFFB74D), Color(0xFF81C784), Color(0xFFE57373), Color(0xFFBA68C8), Color(0xFFFFF176))

@Composable fun ChartOld(s: Store, title: String, a: JSONArray, window: (Float, Float) -> Unit) {
  val series = remember(a) { a.objects().map { o -> val t = o.getJSONArray("t"); val v = o.getJSONArray("v")
    o.getString("name") to List(t.length()) { t.getDouble(it).toFloat() to v.getDouble(it).toFloat() } } }
  val shown = series.flatMap { it.second }.filter { it.first in s.from..s.to }
  val lo = shown.minOfOrNull { it.second } ?: 0f
  val hi = maxOf(shown.maxOfOrNull { it.second } ?: 1f, lo + 0.001f)
  val unit = remember(a) { a.objects().firstOrNull { !it.isNull("unit") }?.getString("unit") ?: "unit not recorded in log" }
  Text("$title [$unit]  [%.2f … %.2f]".format(lo, hi), Modifier.padding(top = 12.dp))
  Canvas(Modifier.fillMaxWidth().height(160.dp)
    .pointerInput(a) { detectTapGestures { s.cursor = s.from + it.x / size.width * (s.to - s.from) } }
    .pointerInput(a) { detectHorizontalDragGestures { _, dx -> window(s.from - dx / size.width * (s.to - s.from), s.to - s.from) } }) {
    fun x(t: Float) = (t - s.from) / (s.to - s.from) * size.width
    drawRect(Color.Gray, style = Stroke(1f))
    clipRect { series.forEachIndexed { i, (_, p) ->
      val path = Path(); var first = true
      p.forEach { (t, v) -> val y = size.height * (1 - (v - lo) / (hi - lo))
        if (first) path.moveTo(x(t), y) else path.lineTo(x(t), y); first = false }
      drawPath(path, palette[i % palette.size], style = Stroke(2f)) }
      s.cursor?.let { drawLine(Color.White, Offset(x(it), 0f), Offset(x(it), size.height)) } }
  }
  series.forEachIndexed { i, (n, p) ->
    val at = s.cursor?.let { c -> p.minByOrNull { kotlin.math.abs(it.first - c) } }
    Text(n + (at?.let { " = %.2f @ %.2f s".format(it.second, it.first) } ?: ""), color = palette[i % palette.size]) }
}

fun JSONArray.strs() = (0 until length()).map { getString(it) }

@Composable fun Findings(s: Store, j: JSONObject) {
  val t0 = j.getDouble("t0_s")
  val mods = remember(j) { j.getJSONObject("report").getJSONArray("diagnostics").objects() }
  val order = listOf("critical", "high", "medium", "low", "informational", "insufficient_data")
  val items = remember(j) { mods.flatMap { it.getJSONArray("findings").objects() }.sortedWith(compareBy({ order.indexOf(it.getString("severity")) }, { it.getDouble("start_us") })) }
  LazyColumn {
    item { Text("Total ${items.size}: " + items.groupingBy { it.getString("severity") }.eachCount().entries.joinToString { "${it.key} ${it.value}" } +
      "\nBy category: " + items.groupingBy { it.getString("category") }.eachCount().entries.joinToString { "${it.key} ${it.value}" } +
      "\nBy phase: " + items.groupingBy { it.getString("phase") }.eachCount().entries.joinToString { "${it.key} ${it.value}" }) }
    item { Text("Data availability", style = MaterialTheme.typography.titleSmall)
      mods.forEach { m -> Text("${m.getString("module")}: ${m.getString("status")}" +
        (if (m.isNull("reason")) "" else " (${m.getString("reason")})")) }
      if (items.isEmpty()) Text("No findings were raised by the implemented rules. This is not a statement that the aircraft is healthy.") }
    items(items) { f ->
      val t = (f.getDouble("start_us") / 1e6 - t0).toFloat()
      Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { s.detail = f }, colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) { SevChip(f.getString("severity")); Spacer(Modifier.width(8.dp)); Text(f.getString("title"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall) }
          Text("%.1f s, phase %s, confidence %s".format(t, f.getString("phase"), f.getJSONObject("confidence").getString("level")))
          Text(f.getString("explanation"))
          Text("Evidence: " + f.getJSONArray("evidence").objects().joinToString { "${it.getString("message")}.${it.getString("field")}=${it.get("value")} ${it.getString("unit")}" })
          Text("Criterion: ${f.getString("criterion")}")
          Text("Other explanations: " + f.getJSONArray("alternative_explanations").strs().joinToString("; "))
          Text("Action: ${f.getString("recommended_action")}")
        } } }
  }
}

@Composable fun RootCause(j: JSONObject) {
  val inv = j.getJSONObject("report").optJSONArray("investigations")
  if (inv == null) { Text("Investigation data is not available for this stored analysis. Re-import the log."); return }
  val t0 = j.getDouble("t0_s")
  LazyColumn {
    if (inv.length() == 0) item { Text("No investigation was triggered. This is not a statement that the flight was healthy.") }
    items(inv.objects()) { i -> Column(Modifier.padding(vertical = 8.dp)) {
      Text(i.getString("title"), style = MaterialTheme.typography.titleMedium)
      Text("Observed: " + i.getString("primary_observation"))
      i.getJSONArray("hypotheses").objects().forEach { h ->
        Text("[${h.getString("label")}] ${h.getString("hypothesis")}", style = MaterialTheme.typography.titleSmall)
        Text("Supporting: " + h.getJSONArray("supporting").objects().joinToString("; ") { it.getString("observation") }.ifEmpty { "none" })
        Text("Contradicting: " + h.getJSONArray("contradicting").objects().joinToString("; ") { it.getString("observation") }.ifEmpty { "none" })
        Text("Missing: " + h.getJSONArray("missing_information").strs().joinToString("; ").ifEmpty { "none" }) }
      Text("Timeline: " + i.getJSONArray("timeline").objects().joinToString("; ") { "%.1f s %s".format(it.getDouble("time_us") / 1e6 - t0, it.getString("text")) })
      Text("Inspect: " + i.getJSONArray("inspections_and_tests").strs().joinToString("; "))
      Text("Next: " + i.getString("recommended_next_investigation"))
      Text("Labels grade the evidence; none is a confirmed fault.") } }
  }
}

@Composable fun Actions(j: JSONObject) {
  val r = j.getJSONObject("report"); val recs = r.optJSONArray("recommendations"); val ps = r.optJSONArray("parameter_observations")
  if (recs == null || ps == null) { Text("Recommendations are not available for this stored analysis. Re-import the log."); return }
  LazyColumn {
    item { Text("Recommendations need human engineering review. Nothing is written to the flight controller.") }
    items(recs.objects()) { c -> Column(Modifier.padding(vertical = 6.dp)) {
      Text("[${c.getString("category")}] ${c.getString("title")}", style = MaterialTheme.typography.titleSmall)
      Text("Addresses: " + c.getJSONArray("addresses").strs().joinToString())
      Text("Reason: ${c.getString("reason")}\nExpected: ${c.getString("expected_result")}\nRisk: ${c.getString("risk_or_limitation")}\nVerify: ${c.getString("verification")}\nSpecialist inspection: ${if (c.getBoolean("specialist_inspection")) "yes" else "no"}") } }
    item { Text("Parameter observations (no values proposed)", style = MaterialTheme.typography.titleSmall) }
    items(ps.objects()) { p -> Text("${p.getString("name")}: " + (if (p.isNull("recorded_value")) "not recorded in this log" else "recorded ${p.get("recorded_value")}") +
      ". ${p.getString("relevance")}. Metadata: ${p.getJSONObject("metadata").getString("status")}", Modifier.padding(vertical = 4.dp)) }
  }
}

@Composable fun Reports(s: Store) {
  val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { it?.let(s::exportPdf) }
  Column(Modifier.padding(top = 12.dp)) {
    Text("Creates the PDF engineering report on this device (no internet). Cloud AI is not used.")
    Button({ save.launch("uav-report.pdf") }) { Text("Generate and export PDF") }
    Text(s.status)
  }
}

@Composable fun Home(s: Store) {
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(s::importLog) }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item { Row(verticalAlignment = Alignment.CenterVertically) {
      Image(painterResource(R.drawable.logo), "Office logo", Modifier.height(52.dp))
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text("UAV Log Intelligence", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("Rohit Kumar Rathore", color = Muted) }
      TextButton({ s.screen = "settings" }) { Text("Settings") } } }
    item { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) { Column(Modifier.padding(16.dp)) {
      DroneArt(Modifier.fillMaxWidth().height(120.dp))
      Text("OFFLINE ANALYSIS ENGINE", color = Cyan, style = MaterialTheme.typography.labelSmall)
      Text("${s.flights.size} flight log(s) stored on this device. Nothing is uploaded.", color = Muted)
      Spacer(Modifier.height(8.dp))
      Button({ pick.launch(arrayOf("*/*")) }, enabled = s.progress == null) { Text("Import Flight Log") }
      s.progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        TextButton(s::cancel) { Text("Cancel") } }
      Text(s.status, color = Muted) } } }
    item { Text("Recent flight analyses and findings summary", style = MaterialTheme.typography.titleMedium) }
    if (s.flights.isEmpty()) item { Text("No flights yet. Import an ArduPilot .bin log to begin.", color = Muted) }
    items(s.flights, key = { it.dir.name }) { f -> Card(Modifier.fillMaxWidth().clickable { s.show(f) }, colors = CardDefaults.cardColors(containerColor = Panel)) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) { Text(f.name, fontWeight = FontWeight.Medium); Text(f.summary, color = Muted)
        Text(if (f.counts.isEmpty()) "Findings: re-import to compute" else "Findings: ${f.counts}", color = Blue, style = MaterialTheme.typography.labelMedium) }
      var sure by remember { mutableStateOf(false) }
      TextButton({ if (sure) s.delete(f) else sure = true }) { Text(if (sure) "Confirm" else "Delete") } } } }
    item { val latest = s.flights.firstOrNull()
      Text("Quick access (latest flight)", style = MaterialTheme.typography.titleMedium)
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Graphs" to 6, "Engineering analysis" to 2, "Findings" to 3, "Reports" to 9).forEach { (n, t) ->
          OutlinedButton({ latest?.let { s.show(it, t) } }, enabled = latest != null) { Text(n) } } } }
  }
}

@Composable fun SettingsScreen(s: Store) {
  var sure by remember { mutableStateOf(false) }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item { TextButton({ s.screen = "home" }) { Text("< Back") }
      Image(painterResource(R.drawable.logo), "Office logo", Modifier.height(72.dp))
      Text("UAV Log Intelligence", style = MaterialTheme.typography.headlineSmall)
      Text("Version 0.7.1 (analysis engine 0.6.0, ruleset 1.0)", color = Muted)
      Text("About and credits", style = MaterialTheme.typography.titleMedium)
      Text("Author: Rohit Kumar Rathore\nEmail: RohitRathore.uavision@gmail.com\nOrganisation: YOTTEC SYSTEMS PVT LTD.")
      Text("Privacy and data handling", style = MaterialTheme.typography.titleMedium)
      Text("All decoding, diagnostics, graphs and PDF reports run on this device. Flight logs are copied into private app storage and are never uploaded. Cloud AI explanations are not part of this app version.")
      Text("Stored data", style = MaterialTheme.typography.titleMedium)
      Button({ if (sure) { s.deleteAll(); sure = false } else sure = true }, enabled = s.progress == null) { Text(if (sure) "Confirm: delete ALL stored flights" else "Delete all stored flights") } }
  }
}

@Composable fun Summary(j: JSONObject) {
  val sm = j.getJSONObject("report").optJSONObject("engineering_summary")
  if (sm == null) { Text("Summary is not available for this stored analysis. Re-import the log."); return }
  val t0 = j.getDouble("t0_s"); val c = sm.getJSONObject("counts")
  fun lst(k: String) = sm.getJSONArray(k).strs().joinToString("\n") { "- $it" }.ifEmpty { "none" }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    item { Text("Engineering analysis summary", style = MaterialTheme.typography.titleMedium)
      Text("Data quality: ${sm.getString("data_quality")}")
      Text("Findings: ${sm.getInt("total")} - " + c.keys().asSequence().joinToString { "$it ${c.getInt(it)}" }.ifEmpty { "none" })
      Text("Affected subsystems: " + sm.getJSONArray("affected_subsystems").strs().joinToString().ifEmpty { "none" })
      Text("Primary observed anomalies", style = MaterialTheme.typography.titleSmall) }
    items(sm.getJSONArray("primary_anomalies").objects()) { a ->
      Text("[${a.getString("severity")}] ${a.getString("title")} (${a.getString("id")}, %.1f s)".format(a.getDouble("start_us") / 1e6 - t0)) }
    item { Text("Best-supported explanations (evidence grades, not confirmed faults)", style = MaterialTheme.typography.titleSmall)
      Text(sm.getJSONArray("strongest_explanations").objects().joinToString("\n") { "- ${it.getString("hypothesis")} [${it.getString("label")}]" }.ifEmpty { "none" })
      Text("Alternative explanations", style = MaterialTheme.typography.titleSmall)
      Text(sm.getJSONArray("alternative_explanations").objects().joinToString("\n") { "- ${it.getString("hypothesis")} [${it.getString("label")}]" }.ifEmpty { "none" })
      Text("Required inspections", style = MaterialTheme.typography.titleSmall); Text(lst("required_inspections"))
      Text("Missing data and limitations", style = MaterialTheme.typography.titleSmall); Text(lst("missing_data"))
      Text("Recommended verification", style = MaterialTheme.typography.titleSmall); Text(lst("verification_steps"))
      Text(sm.getString("safety_statement"), fontWeight = FontWeight.Bold) }
  }
}

@Composable fun Analysis(s: Store, j: JSONObject) {
  val r = j.getJSONObject("report"); val sm = r.optJSONObject("engineering_summary")
  if (sm == null) { Text("Engineering analysis is not available for this stored analysis. Re-import the log."); return }
  val byId = remember(j) { r.getJSONArray("diagnostics").objects().flatMap { it.getJSONArray("findings").objects() }.associateBy { it.getString("id") } }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item { Text("Engineering Flight Analysis", style = MaterialTheme.typography.titleMedium)
      Text("Observations come from deterministic rules. A single threshold crossing is never treated as proof of a physical fault.", color = Muted) }
    items(sm.getJSONArray("categories").objects()) { c ->
      Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) { Column(Modifier.padding(12.dp)) {
        Text(c.getString("title"), style = MaterialTheme.typography.titleSmall)
        Text("Status: " + c.getString("status").replace('_', ' '), color = Blue)
        c.getJSONArray("findings").strs().forEach { id -> byId[id]?.let { f -> TextButton({ s.detail = f }) { Text("${f.getString("severity")}: ${f.getString("title")}") } } }
        Text("Not implemented: " + c.getJSONArray("not_implemented").strs().joinToString("; "), color = Muted, style = MaterialTheme.typography.labelSmall) } } }
  }
}

@Composable fun FindingDetailOld(s: Store, j: JSONObject, f: JSONObject) {
  val r = j.getJSONObject("report"); val t0 = j.getDouble("t0_s"); val id = f.getString("id")
  val st = f.getDouble("start_us") / 1e6 - t0
  val en: Double? = if (f.isNull("end_us")) null else f.getDouble("end_us") / 1e6 - t0
  val all = remember(j) { r.getJSONArray("diagnostics").objects().flatMap { it.getJSONArray("findings").objects() }.associateBy { it.getString("id") } }
  val recs = remember(id) { (r.optJSONArray("recommendations")?.objects() ?: emptyList()).filter { it.getJSONArray("addresses").strs().contains(id) } }
  val mod = remember(id) { r.getJSONArray("diagnostics").objects().firstOrNull { it.getString("category") == f.getString("category") } }
  val groups = f.optJSONArray("graph_groups")?.strs() ?: emptyList()
  fun lines(k: String) = f.getJSONArray(k).strs().joinToString("\n") { "- $it" }.ifEmpty { "none" }
  val m = f.getJSONObject("measured"); val conf = f.getJSONObject("confidence")
  LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    item { TextButton({ s.detail = null }) { Text("< Back") }
      Text(f.getString("title"), style = MaterialTheme.typography.titleMedium)
      Text("${f.getString("severity").uppercase()} - rule ${f.getString("rule_id")} v${f.getString("rule_version")}", color = Blue)
      Text("Confidence: ${conf.getString("level")} (separate from severity)\n" + conf.getJSONArray("reasons").strs().joinToString("\n") { "- $it" })
      Text("Phase: ${f.getString("phase")}\nStart: %.2f s   End: %s   Duration: %s".format(st, en?.let { "%.2f s".format(it) } ?: "not recorded", en?.let { "%.2f s".format(it - st) } ?: "unavailable"))
      Text(if (f.getString("rule_id").startsWith("ERR-")) "RECORDED BY FIRMWARE" else "MEASURED FACT", style = MaterialTheme.typography.labelMedium, color = Cyan)
      Text("${m.get("value")} ${m.getString("unit")}\nMessages: ${f.getJSONArray("messages").strs().joinToString()}   Fields: ${f.getJSONArray("fields").strs().joinToString()}")
      Text("Detection criterion: ${f.getString("criterion")}\nSource: ${f.getString("threshold_source")}\nSource verified: ${f.getBoolean("source_verified")}   Project heuristic: ${f.getBoolean("heuristic")}")
      Text("Supporting evidence", style = MaterialTheme.typography.titleSmall)
      Text(f.getJSONArray("evidence").objects().joinToString("\n") { "- ${it.getString("message")}.${it.getString("field")} = ${it.get("value")} ${it.getString("unit")} at %.2f s".format(it.getDouble("time_us") / 1e6 - t0) })
      Text("Contradictory evidence", style = MaterialTheme.typography.titleSmall); Text(lines("contradictory_evidence"))
      Text("POSSIBLE CAUSES (not established)", style = MaterialTheme.typography.titleSmall, color = Cyan); Text(lines("potential_causes"))
      Text("Alternative explanations", style = MaterialTheme.typography.titleSmall); Text(lines("alternative_explanations"))
      Text("Recommended inspection / action", style = MaterialTheme.typography.titleSmall); Text(f.getString("recommended_action"))
      Text("Corrective actions", style = MaterialTheme.typography.titleSmall); Text(recs.joinToString("\n") { "- [${it.getString("category")}] ${it.getString("title")}" }.ifEmpty { "none generated" })
      Text("Validation procedure", style = MaterialTheme.typography.titleSmall); Text(f.getString("validation_procedure"))
      Text("Missing information / module limitations", style = MaterialTheme.typography.titleSmall)
      Text((mod?.getJSONArray("limitations")?.strs() ?: emptyList()).joinToString("\n") { "- $it" }.ifEmpty { "none recorded" })
      Text("Related findings (temporal coincidence only, not causation)", style = MaterialTheme.typography.titleSmall) }
    items((f.optJSONArray("temporally_coincident")?.strs() ?: emptyList())) { rid -> all[rid]?.let { g -> TextButton({ s.detail = g }) { Text("${g.getString("severity")}: ${g.getString("title")}") } } }
    item { Button({
        s.focus = groups; s.selected = null; s.from = maxOf(0f, (st - 10).toFloat()); s.to = minOf(s.end, ((en ?: st) + 10).toFloat()); s.cursor = st.toFloat(); s.detail = null; s.tab = 6 },
        enabled = groups.isNotEmpty()) { Text("View Evidence Graph") }
      if (groups.isEmpty()) Text("No graph is linked to this finding.", color = Muted) }
  }
}

@Composable fun App(s: Store) {
  val j = s.open; val d = s.detail
  when {
    j != null && d != null -> { BackHandler { s.detail = null }; Box(Modifier.fillMaxSize()) { PenSketch("rc"); FindingDetail(s, j, d) } }
    j != null -> {
      BackHandler { s.open = null }
      Column {
        ScrollableTabRow(s.tab, edgePadding = 0.dp) { listOf("Overview", "Summary", "Analysis", "Findings", "Root cause", "Actions", "Graphs", "Timeline", "Data", "Reports").forEachIndexed { i, n ->
          Tab(s.tab == i, { s.tab = i }, text = { Text(n, maxLines = 1) }) } }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        if (s.tab != 6) PenSketch(listOf("airframe", "fc", "motor", "gps", "power", "rc", "gps", "rc", "fc", "airframe")[s.tab])
        when (s.tab) { 0 -> Overview(j); 1 -> Summary(j); 2 -> Analysis(s, j); 3 -> Findings(s, j); 4 -> RootCause(j); 5 -> Actions(j)
          6 -> Graphs(s, j.getJSONObject("channels"), j.optJSONObject("missing")); 7 -> Timeline(s, j); 8 -> Data(j); else -> Reports(s) }
        }
      }
    }
    s.screen == "settings" -> { BackHandler { s.screen = "home" }; Box(Modifier.fillMaxSize()) { PenSketch("fc"); SettingsScreen(s) } }
    else -> Box(Modifier.fillMaxSize()) { PenSketch("airframe"); Home(s) }
  }
}
