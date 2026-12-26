package com.yottec.uavlog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONObject

val Crit = Color(0xFFEF4444); val Warn = Color(0xFFF59E0B); val Okc = Color(0xFF22C55E)
fun sevColor(s: String) = when (s) { "critical" -> Crit; "high" -> Color(0xFFF97316); "medium" -> Warn; "low" -> Blue; else -> Muted }
fun statusColor(s: String) = when (s) { "good", "evaluated" -> Okc; "degraded" -> Warn; "invalid" -> Crit; else -> Muted }

@Composable fun Chip(text: String, color: Color) {
  Text(text, color = Navy, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall,
    modifier = Modifier.background(color, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
}
@Composable fun SevChip(sev: String) = Chip(sev.uppercase().replace('_', ' '), sevColor(sev))

/** Expandable technical section: everything stays available, important parts open first. */
@Composable fun Section(title: String, startOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
  var open by rememberSaveable(title) { mutableStateOf(startOpen) }
  Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
    Column(Modifier.padding(12.dp)) {
      Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Cyan, style = MaterialTheme.typography.titleSmall)
        Text(if (open) "−" else "+", color = Cyan, style = MaterialTheme.typography.titleMedium)
      }
      if (open) { Spacer(Modifier.height(8.dp)); content() }
    }
  }
}

fun DrawScope.sketch(kind: String, c: Offset, r: Float, col: Color) {
  val st = Stroke(1.dp.toPx()); val u = r
  when (kind) {
    "airframe" -> {
      for (i in 0 until 8) { val a = i * PI / 4 + PI / 8; val e = Offset(c.x + cos(a).toFloat() * u * 1.7f, c.y + sin(a).toFloat() * u * 1.7f)
        drawLine(col, c, e, 1.dp.toPx()); drawCircle(col, u * 0.18f, e, style = st); drawCircle(col, u * 0.5f, e, style = Stroke(0.6.dp.toPx())) }
      drawCircle(col, u * 0.4f, c, style = st); drawRoundRect(col, Offset(c.x - u * .7f, c.y - u * .25f), Size(u * 1.4f, u * .5f), CornerRadius(4f), style = st)
    }
    "fc" -> {
      drawRoundRect(col, Offset(c.x - u * 1.3f, c.y - u * .9f), Size(u * 2.6f, u * 1.8f), CornerRadius(6f), style = st)
      for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) drawCircle(col, u * .1f, Offset(c.x + sx * u * 1.1f, c.y + sy * u * .7f), style = st)
      drawRect(col, Offset(c.x - u * .4f, c.y - u * .35f), Size(u * .8f, u * .7f), style = st)
      for (k in 0 until 7) drawLine(col, Offset(c.x - u * 1.0f + k * u * .33f, c.y - u * .9f), Offset(c.x - u * 1.0f + k * u * .33f, c.y - u * 1.15f), st.width)
    }
    "motor" -> {
      drawCircle(col, u * .9f, c, style = st); drawCircle(col, u * .62f, c, style = st); drawCircle(col, u * .2f, c, style = st)
      for (k in 0 until 12) { val a = k * PI / 6; drawLine(col, Offset(c.x + cos(a).toFloat() * u * .25f, c.y + sin(a).toFloat() * u * .25f), Offset(c.x + cos(a).toFloat() * u * .62f, c.y + sin(a).toFloat() * u * .62f), .6.dp.toPx()) }
      drawLine(col, Offset(c.x - u * 1.6f, c.y), Offset(c.x + u * 1.6f, c.y), .6.dp.toPx())
      drawRect(col, Offset(c.x + u * 1.5f, c.y - u * .35f), Size(u * 1.1f, u * .7f), style = st)
      for (k in -1..1) drawLine(col, Offset(c.x + u * .9f, c.y + k * u * .15f), Offset(c.x + u * 1.5f, c.y + k * u * .2f), .6.dp.toPx())
    }
    "power" -> {
      drawRoundRect(col, Offset(c.x - u * 1.5f, c.y - u * .55f), Size(u * 2.2f, u * 1.1f), CornerRadius(5f), style = st)
      for (k in 1..3) drawLine(col, Offset(c.x - u * 1.5f + k * u * .55f, c.y - u * .55f), Offset(c.x - u * 1.5f + k * u * .55f, c.y + u * .55f), .6.dp.toPx())
      drawRect(col, Offset(c.x + u * .7f, c.y - u * .2f), Size(u * .15f, u * .4f), style = st)
      drawRect(col, Offset(c.x + u * 1.3f, c.y - u * .6f), Size(u * 1.2f, u * 1.2f), style = st); drawCircle(col, u * .25f, Offset(c.x + u * 1.9f, c.y), style = st)
      drawLine(col, Offset(c.x + u * .85f, c.y), Offset(c.x + u * 1.3f, c.y), st.width)
    }
    "gps" -> {
      drawCircle(col, u * .85f, c, style = st); drawCircle(col, u * .55f, c, style = st)
      drawLine(col, Offset(c.x - u * .85f, c.y), Offset(c.x + u * .85f, c.y), .6.dp.toPx()); drawLine(col, Offset(c.x, c.y - u * .85f), Offset(c.x, c.y + u * .85f), .6.dp.toPx())
      for (k in 1..3) drawArc(col, -50f, 100f, false, Offset(c.x + u * 1.2f - k * u * .3f, c.y - k * u * .3f), Size(k * u * .6f, k * u * .6f), style = Stroke(.7.dp.toPx()))
    }
    else -> { // rc transmitter
      drawRoundRect(col, Offset(c.x - u * 1.5f, c.y - u * .7f), Size(u * 3f, u * 1.4f), CornerRadius(10f), style = st)
      drawCircle(col, u * .3f, Offset(c.x - u * .7f, c.y + u * .1f), style = st); drawCircle(col, u * .3f, Offset(c.x + u * .7f, c.y + u * .1f), style = st)
      drawLine(col, Offset(c.x - u * 1.2f, c.y - u * .7f), Offset(c.x - u * 1.5f, c.y - u * 1.3f), st.width); drawLine(col, Offset(c.x + u * 1.2f, c.y - u * .7f), Offset(c.x + u * 1.5f, c.y - u * 1.3f), st.width)
      for (k in 0 until 4) drawLine(col, Offset(c.x - u * .4f + k * u * .27f, c.y - u * .55f), Offset(c.x - u * .4f + k * u * .27f, c.y - u * .3f), st.width)
    }
  }
}
val BP = mapOf("airframe" to "MULTIROTOR AIRFRAME - TOP VIEW", "fc" to "FLIGHT CONTROLLER - AVIONICS", "motor" to "BLDC MOTOR - ESC - PROPELLER",
  "power" to "BATTERY - POWER DISTRIBUTION", "gps" to "GNSS - TELEMETRY LINK", "rc" to "RC TRANSMITTER - CONTROL LINK")
/** Compact blueprint-style schematic banner (generic illustration, not a drawing of a specific product). Not used on the Graphs page. */
@Composable fun Blueprint(kind: String) {
  Box(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(10.dp)).background(Panel)) {
    Canvas(Modifier.fillMaxSize()) {
      var gx = 0f; while (gx < size.width) { drawLine(Color(0x1022D3EE), Offset(gx, 0f), Offset(gx, size.height), 1f); gx += 16.dp.toPx() }
      var gy = 0f; while (gy < size.height) { drawLine(Color(0x1022D3EE), Offset(0f, gy), Offset(size.width, gy), 1f); gy += 16.dp.toPx() }
      sketch(kind, Offset(size.height * 1.5f, size.height / 2), size.height * 0.27f, Color(0xAA38BDF8))
    }
    Text("${BP[kind] ?: ""}\nSCHEMATIC", Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), color = Cyan.copy(alpha = .8f), style = MaterialTheme.typography.labelSmall)
  }
}

@Composable fun Overview(j: JSONObject) {
  val r = j.getJSONObject("report"); val fw = r.getJSONObject("firmware"); val q = r.getJSONObject("quality"); val sensors = r.getJSONObject("sensors")
  val ch = j.getJSONObject("channels")
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Image(painterResource(R.drawable.drone), "Drone", Modifier.weight(0.42f).height(84.dp), contentScale = ContentScale.Fit)
      Column(Modifier.weight(0.58f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (fw.isNull("vehicle")) "Vehicle unknown" else fw.getString("vehicle"), style = MaterialTheme.typography.titleMedium)
        Text("Firmware " + (if (fw.isNull("version")) "unknown" else fw.getString("version")), color = Muted)
        Text("Log span " + (if (r.isNull("duration_s")) "unavailable" else "%.1f s".format(r.getDouble("duration_s"))), color = Muted)
        Chip("DATA " + q.getString("status").uppercase(), statusColor(q.getString("status"))) } } } }
    item { Section("Data quality and warnings", true) {
      Text("Records: ${q.getInt("records")}   Skipped bytes: ${q.getInt("skipped_bytes")}   Truncated: ${q.getBoolean("truncated")}")
      val w = q.getJSONArray("warnings").strs(); Text(if (w.isEmpty()) "No decoder warnings." else w.joinToString("\n") { "- $it" }, color = if (w.isEmpty()) Okc else Warn) } }
    item { Section("Sensors present in log", true) {
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        sensors.keys().asSequence().toList().forEach { k -> Chip(k, if (sensors.getBoolean(k)) Okc else Muted) } }
      Text("Grey = not recorded in this log (unavailable, not normal).", color = Muted, style = MaterialTheme.typography.labelSmall) } }
    item { Section("Recorded ranges", true) {
      val rows = mutableListOf<String>()
      for (g in listOf("Altitude", "GPS speed", "GPS satellites", "Battery voltage", "Current", "Vibration")) {
        if (!ch.has(g)) rows += "$g: unavailable" else ch.getJSONArray(g).objects().forEach { rows += "${it.getString("name")}: min %.2f, max %.2f".format(it.getDouble("min"), it.getDouble("max")) } }
      Text(rows.joinToString("\n")) } }
    item { Section("Diagnostic modules", false) {
      r.getJSONArray("diagnostics").objects().forEach { d -> Row(verticalAlignment = Alignment.CenterVertically) {
        Chip(d.getString("status").uppercase().replace('_', ' '), statusColor(d.getString("status"))); Spacer(Modifier.width(8.dp))
        Text("${d.getString("module")} - ${d.getJSONArray("findings").length()} finding(s)") } } } }
  }
}

@Composable fun FindingDetail(s: Store, j: JSONObject, f: JSONObject) {
  val r = j.getJSONObject("report"); val t0 = j.getDouble("t0_s"); val id = f.getString("id")
  val st = f.getDouble("start_us") / 1e6 - t0
  val en: Double? = if (f.isNull("end_us")) null else f.getDouble("end_us") / 1e6 - t0
  val all = remember(j) { r.getJSONArray("diagnostics").objects().flatMap { it.getJSONArray("findings").objects() }.associateBy { it.getString("id") } }
  val recs = remember(id) { (r.optJSONArray("recommendations")?.objects() ?: emptyList()).filter { it.getJSONArray("addresses").strs().contains(id) } }
  val mod = remember(id) { r.getJSONArray("diagnostics").objects().firstOrNull { it.getString("category") == f.getString("category") } }
  val groups = f.optJSONArray("graph_groups")?.strs() ?: emptyList()
  fun lines(k: String) = f.getJSONArray(k).strs().joinToString("\n") { "- $it" }.ifEmpty { "none" }
  val m = f.getJSONObject("measured"); val conf = f.getJSONObject("confidence"); val rel = f.optJSONArray("temporally_coincident")?.strs() ?: emptyList()
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    item { TextButton({ s.detail = null }) { Text("< Back") }
      Row(verticalAlignment = Alignment.CenterVertically) { SevChip(f.getString("severity")); Spacer(Modifier.width(8.dp)); Text(f.getString("rule_id"), color = Muted) }
      Text(f.getString("title"), style = MaterialTheme.typography.titleLarge)
      Text(if (f.getString("rule_id").startsWith("ERR-")) "RECORDED BY FIRMWARE" else "MEASURED FACT", color = Cyan, style = MaterialTheme.typography.labelMedium)
      Text("${m.get("value")} ${m.getString("unit")}", style = MaterialTheme.typography.headlineSmall)
      Text("Confidence ${conf.getString("level")}   Phase ${f.getString("phase")}   Start %.2f s   Duration %s".format(st, en?.let { "%.2f s".format(it - st) } ?: "unavailable"), color = Muted)
      Button({ s.focus = groups; s.selected = null; s.from = maxOf(0f, (st - 10).toFloat()); s.to = minOf(s.end, ((en ?: st) + 10).toFloat()); s.cursor = st.toFloat(); s.detail = null; s.tab = 6 }, enabled = groups.isNotEmpty()) { Text("View Evidence Graph") }
      if (groups.isEmpty()) Text("No graph is linked to this finding.", color = Muted) }
    item { Section("Detection criterion and source", true) {
      Text("${f.getString("criterion")}\nSource: ${f.getString("threshold_source")}\nVerified: ${f.getBoolean("source_verified")}   Project heuristic: ${f.getBoolean("heuristic")}")
      Text("Messages: ${f.getJSONArray("messages").strs().joinToString()}   Fields: ${f.getJSONArray("fields").strs().joinToString()}", color = Muted) } }
    item { Section("Supporting and contradictory evidence", true) {
      Text(f.getJSONArray("evidence").objects().joinToString("\n") { "- ${it.getString("message")}.${it.getString("field")} = ${it.get("value")} ${it.getString("unit")} at %.2f s".format(it.getDouble("time_us") / 1e6 - t0) })
      Text("Contradictory:\n" + lines("contradictory_evidence"), color = Warn)
      Text("Confidence reasons:\n" + conf.getJSONArray("reasons").strs().joinToString("\n") { "- $it" }, color = Muted) } }
    item { Section("Possible causes (not established) and alternatives") {
      Text("Possible causes:\n" + lines("potential_causes")); Text("Alternative explanations:\n" + lines("alternative_explanations")) } }
    item { Section("Inspection, corrective actions and validation") {
      Text("Recommended: " + f.getString("recommended_action"))
      Text("Corrective actions:\n" + recs.joinToString("\n") { "- [${it.getString("category")}] ${it.getString("title")}" }.ifEmpty { "none generated" })
      Text("Validation: " + f.getString("validation_procedure")) } }
    item { Section("Missing information and module limitations") {
      Text((mod?.getJSONArray("limitations")?.strs() ?: emptyList()).joinToString("\n") { "- $it" }.ifEmpty { "none recorded" }) } }
    item { Section("Related findings (temporal coincidence, not causation)") {
      if (rel.isEmpty()) Text("none", color = Muted)
      rel.forEach { rid -> all[rid]?.let { g -> TextButton({ s.detail = g }) { Text("${g.getString("severity")}: ${g.getString("title")}") } } } } }
  }
}
