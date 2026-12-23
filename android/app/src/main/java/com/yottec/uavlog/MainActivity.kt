package com.yottec.uavlog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    super.onCreate(b)
    if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
    setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF4FC3F7))) {
      Surface(Modifier.fillMaxSize()) { Box(Modifier.safeDrawingPadding().padding(12.dp)) { App(viewModel()) } } } }
  }
}

@Composable fun App(s: Store) {
  val j = s.open
  if (j == null) Dashboard(s) else {
    BackHandler { s.open = null }
    Column {
      ScrollableTabRow(s.tab, edgePadding = 0.dp) { listOf("Overview", "Findings", "Root cause", "Actions", "Graphs", "Timeline", "Data", "Reports").forEachIndexed { i, n ->
        Tab(s.tab == i, { s.tab = i }, text = { Text(n, maxLines = 1) }) } }
      when (s.tab) { 0 -> Overview(j); 1 -> Findings(s, j); 2 -> RootCause(j); 3 -> Actions(j); 4 -> Graphs(s, j.getJSONObject("channels")); 5 -> Timeline(s, j); 6 -> Data(j); else -> Reports(s) }
    }
  }
}

@Composable fun Dashboard(s: Store) {
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(s::importLog) }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    item { Column { Text("UAV Log Intelligence", style = MaterialTheme.typography.headlineSmall)
      Text("Offline processing • ${s.flights.size} flight logs stored")
      Button({ pick.launch(arrayOf("*/*")) }, enabled = s.progress == null) { Text("Import BIN log") }
      s.progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
        TextButton(s::cancel) { Text("Cancel") } }
      Text(s.status) } }
    items(s.flights) { f -> Card(Modifier.fillMaxWidth().clickable { s.show(f) }) { Row(Modifier.padding(12.dp)) {
      Column(Modifier.weight(1f)) { Text(f.name); Text(f.summary) }
      var sure by remember { mutableStateOf(false) }
      TextButton({ if (sure) s.delete(f) else sure = true }) { Text(if (sure) "Confirm" else "Delete") } } } }
  }
}

fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
@Composable fun Lines(l: List<String>) = LazyColumn { items(l) { Text(it, Modifier.padding(vertical = 4.dp)) } }

@Composable fun Overview(j: JSONObject) {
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
      s.from = maxOf(0f, t - 10); s.to = minOf(s.end, t + 10); s.cursor = t; s.tab = 4 }.padding(vertical = 10.dp)) } }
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

@Composable fun Graphs(s: Store, ch: JSONObject) {
  val groups = remember(ch) { ch.keys().asSequence().toList() }
  var chosen by remember(ch) { mutableStateOf(groups.take(3).toSet()) }
  fun window(a: Float, width: Float) { val w = width.coerceIn(minOf(0.5f, s.end), s.end)
    s.from = a.coerceIn(0f, s.end - w); s.to = s.from + w }
  Column {
    Row(Modifier.horizontalScroll(rememberScrollState())) { groups.forEach { g ->
      FilterChip(g in chosen, { chosen = if (g in chosen) chosen - g else chosen + g }, { Text(g) }) } }
    Row { listOf("Zoom +" to 0.5f, "Zoom −" to 2f).forEach { (n, k) -> TextButton({
        val w = (s.to - s.from) * k; window((s.from + s.to) / 2 - w / 2, w) }) { Text(n) } }
      TextButton({ window(0f, s.end) }) { Text("All") } }
    Text("%.1f–%.1f s".format(s.from, s.to) + (s.cursor?.let { "  cursor %.2f s".format(it) } ?: ""))
    LazyColumn { items(groups.filter { it in chosen }) { g -> Chart(s, g, ch.getJSONArray(g), ::window) } }
  }
}

val palette = listOf(Color(0xFF4FC3F7), Color(0xFFFFB74D), Color(0xFF81C784), Color(0xFFE57373), Color(0xFFBA68C8), Color(0xFFFFF176))

@Composable fun Chart(s: Store, title: String, a: JSONArray, window: (Float, Float) -> Unit) {
  val series = remember(a) { a.objects().map { o -> val t = o.getJSONArray("t"); val v = o.getJSONArray("v")
    o.getString("name") to List(t.length()) { t.getDouble(it).toFloat() to v.getDouble(it).toFloat() } } }
  val shown = series.flatMap { it.second }.filter { it.first in s.from..s.to }
  val lo = shown.minOfOrNull { it.second } ?: 0f
  val hi = maxOf(shown.maxOfOrNull { it.second } ?: 1f, lo + 0.001f)
  Text("$title  [%.2f … %.2f]".format(lo, hi), Modifier.padding(top = 12.dp))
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
      Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable {
        s.from = maxOf(0f, t - 10); s.to = minOf(s.end, t + 10); s.cursor = t; s.tab = 4 }) {
        Column(Modifier.padding(12.dp)) {
          Text("${f.getString("severity").uppercase()} - ${f.getString("title")}", style = MaterialTheme.typography.titleSmall)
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
