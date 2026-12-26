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
  Column(Modifier.fillMaxWidth()) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      Text(if (open) "−" else "+", color = Orange, style = MaterialTheme.typography.titleLarge)
    }
    if (open) { content(); Spacer(Modifier.height(12.dp)) }
  }
}

@Composable fun Overview(j: JSONObject) {
  val r = j.getJSONObject("report"); val fw = r.getJSONObject("firmware"); val q = r.getJSONObject("quality"); val sensors = r.getJSONObject("sensors")
  val ch = j.getJSONObject("channels")
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Hud(j)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Vehicle" to if (fw.isNull("vehicle")) "Unknown" else fw.getString("vehicle"),
          "Firmware" to if (fw.isNull("version")) "Unknown" else fw.getString("version"),
          "Log span" to if (r.isNull("duration_s")) "Unavailable" else "%.1f s".format(r.getDouble("duration_s"))).forEach { (label, value) ->
          Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Panel)) { Column(Modifier.padding(10.dp)) {
            Text(label, color = Muted, style = MaterialTheme.typography.labelSmall); Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1) } } } }
      Chip("DATA " + q.getString("status").uppercase(), statusColor(q.getString("status"))) } }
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
      rows.forEach { row -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(row.substringBefore(": "), Modifier.weight(1f)); Text(row.substringAfter(": "), color = Blue) } } } }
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
