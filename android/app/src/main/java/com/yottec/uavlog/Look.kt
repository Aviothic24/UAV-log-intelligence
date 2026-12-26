package com.yottec.uavlog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*

val Night = Color(0xFF141926); val Orange = Color(0xFFFF6B2C)
val Sky = Brush.verticalGradient(listOf(Color(0xFF2B3550), Night))
private val Head = FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD))

@Composable fun Skin(content: @Composable () -> Unit) {
  val b = Typography()
  MaterialTheme(
    colorScheme = darkColorScheme(primary = Orange, onPrimary = Night, secondary = Blue, background = Night, surface = Night, onSurface = Color(0xFFEDF0F5), surfaceVariant = Panel, outline = Color(0xFF4A5366)),
    shapes = Shapes(small = RoundedCornerShape(2.dp), medium = RoundedCornerShape(4.dp), large = RoundedCornerShape(8.dp)),
    typography = b.copy(headlineMedium = b.headlineMedium.copy(fontFamily = Head, fontSize = 38.sp, lineHeight = 40.sp),
      headlineSmall = b.headlineSmall.copy(fontFamily = Head), titleLarge = b.titleLarge.copy(fontFamily = Head),
      titleMedium = b.titleMedium.copy(fontFamily = Head, fontSize = 20.sp)),
    content = content)
}

@Composable fun Home(s: Store) {
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(s::importLog) }
  val stage: @Composable (Modifier) -> Unit = { m ->
    Box(m.background(Sky, RoundedCornerShape(8.dp))) {
      Hangar(Modifier.fillMaxSize())
      Column(Modifier.padding(16.dp)) {
        Text("UAV Log\nIntelligence", style = MaterialTheme.typography.headlineMedium)
        Text("Rohit Kumar Rathore", color = Muted) }
      Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp)) {
        s.progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
        if (s.status.isNotEmpty()) Text(s.status)
        Row { Button({ pick.launch(arrayOf("*/*")) }, enabled = s.progress == null) { Text("Import flight log") }
          if (s.progress != null) TextButton(s::cancel) { Text("Cancel") } } }
    }
  }
  val ledger: @Composable (Modifier) -> Unit = { m ->
    LazyColumn(m) {
      item { Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), "Office logo", Modifier.height(36.dp))
        Spacer(Modifier.weight(1f)); TextButton({ s.screen = "settings" }) { Text("Settings") } }
        Text("Recent flights", style = MaterialTheme.typography.titleMedium)
        Text("${s.flights.size} stored on this device. Nothing is uploaded.", color = Muted)
        if (s.flights.isEmpty()) Text("No flights yet. Import an ArduPilot .bin log to begin.", Modifier.padding(vertical = 16.dp)) }
      items(s.flights, key = { it.dir.name }) { f ->
        var sure by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().clickable { s.show(f) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) { Text(f.name, style = MaterialTheme.typography.titleMedium); Text(f.summary, color = Muted)
            Text(if (f.counts.isEmpty()) "Findings: re-import to compute" else "Findings: ${f.counts}", color = Blue) }
          TextButton({ if (sure) s.delete(f) else sure = true }) { Text(if (sure) "Confirm" else "Delete") } }
        HorizontalDivider() }
      item { val latest = s.flights.firstOrNull()
        Text("Open the latest flight", Modifier.padding(top = 16.dp), color = Muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("Graphs" to 6, "Engineering analysis" to 2, "Findings" to 3, "Reports" to 9).forEach { (n, t) ->
            OutlinedButton({ latest?.let { s.show(it, t) } }, enabled = latest != null) { Text(n) } } } }
    }
  }
  Box(Modifier.fillMaxSize()) { PenSketch("airframe")
  BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth > 700.dp) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { stage(Modifier.weight(1.4f).fillMaxHeight()); ledger(Modifier.weight(1f)) }
    else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { stage(Modifier.fillMaxWidth().weight(1.2f)); ledger(Modifier.weight(1f)) }
  }
  }
}

/** Flight navigation: side rail on wide screens, scrolling tabs on phones. */
@Composable fun FlightShell(tab: Int, pick: (Int) -> Unit, content: @Composable BoxScope.() -> Unit) {
  val names = listOf("Overview", "Summary", "Analysis", "Findings", "Root cause", "Actions", "Graphs", "Timeline", "Data", "Reports")
  BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth > 700.dp) Row {
      Column(Modifier.width(160.dp).verticalScroll(rememberScrollState())) { names.forEachIndexed { i, n ->
        Text(n, Modifier.fillMaxWidth().background(if (i == tab) Orange else Color.Transparent, RoundedCornerShape(2.dp)).clickable { pick(i) }.padding(12.dp),
          color = if (i == tab) Night else Muted, style = MaterialTheme.typography.titleMedium) } }
      Box(Modifier.weight(1f).padding(start = 20.dp).clipToBounds()) { content() } }
    else Column {
      ScrollableTabRow(tab, edgePadding = 0.dp) { names.forEachIndexed { i, n -> Tab(tab == i, { pick(i) }, text = { Text(n, maxLines = 1) }) } }
      Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { content() } }
  }
}
