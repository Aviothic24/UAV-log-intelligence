package com.yottec.uavlog
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import kotlin.math.abs

/** One plotted signal: timestamps (s on the app axis) and recorded values. Never interpolated. */
class Ser(val name: String, val t: FloatArray, val v: FloatArray)

fun lowerBound(t: FloatArray, x: Float): Int {
  var lo = 0; var hi = t.size
  while (lo < hi) { val m = (lo + hi) ushr 1; if (t[m] < x) lo = m + 1 else hi = m }
  return lo
}
/** Index of the recorded sample closest in time to x, or -1 for an empty series. */
fun nearestIdx(t: FloatArray, x: Float): Int {
  if (t.isEmpty()) return -1
  val i = lowerBound(t, x)
  return if (i == 0) 0 else if (i >= t.size) t.size - 1 else if (x - t[i - 1] <= t[i] - x) i - 1 else i
}
/** Polyline of the samples inside [from,to]; dense windows are reduced to one min/max pair per pixel column so spikes survive. */
fun buildPath(sr: Ser, from: Float, to: Float, lo: Float, hi: Float, w: Float, h: Float): Path {
  val p = Path()
  val i0 = maxOf(0, lowerBound(sr.t, from) - 1)
  var i1 = i0
  while (i1 < sr.t.size && sr.t[i1] <= to) i1++
  i1 = minOf(sr.t.size, i1 + 1)
  val n = i1 - i0
  if (n <= 0) return p
  fun px(t: Float) = (t - from) / (to - from) * w
  fun py(v: Float) = h * (1f - (v - lo) / (hi - lo))
  val cols = w.toInt().coerceAtLeast(1)
  if (n <= 3 * cols) {
    for (i in i0 until i1) { if (i == i0) p.moveTo(px(sr.t[i]), py(sr.v[i])) else p.lineTo(px(sr.t[i]), py(sr.v[i])) }
  } else {
    val mn = FloatArray(cols) { Float.MAX_VALUE }; val mx = FloatArray(cols) { -Float.MAX_VALUE }
    for (i in i0 until i1) {
      val c = px(sr.t[i]).toInt().coerceIn(0, cols - 1)
      if (sr.v[i] < mn[c]) mn[c] = sr.v[i]
      if (sr.v[i] > mx[c]) mx[c] = sr.v[i]
    }
    var first = true
    for (c in 0 until cols) {
      if (mn[c] == Float.MAX_VALUE) continue
      if (first) { p.moveTo(c.toFloat(), py(mn[c])); first = false } else p.lineTo(c.toFloat(), py(mn[c]))
      p.lineTo(c.toFloat(), py(mx[c]))
    }
  }
  return p
}

@Composable fun Chart(s: Store, title: String, a: JSONArray, window: (Float, Float) -> Unit) {
  val thin = remember(a) { a.objects().map { o ->
    val t = o.getJSONArray("t"); val v = o.getJSONArray("v")
    Ser(o.getString("name"), FloatArray(t.length()) { t.getDouble(it).toFloat() }, FloatArray(v.length()) { v.getDouble(it).toFloat() }) } }
  val units = remember(a) { a.objects().associate { it.getString("name") to (if (it.isNull("unit")) null else it.getString("unit")) } }
  val fw = s.fullWin; val full = s.fullData[title]
  val useFull = full != null && fw != null && full.isNotEmpty() && s.from >= fw.first - 0.01f && s.to <= fw.second + 0.01f
  val series = remember(a, useFull, fw, full) { if (useFull && full != null) full.map { Ser(it.first, it.second, it.third) } else thin }
  val ext = remember(series, s.from, s.to) {
    var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
    for (sr in series) { var i = lowerBound(sr.t, s.from); while (i < sr.t.size && sr.t[i] <= s.to) { val y = sr.v[i]; if (y < lo) lo = y; if (y > hi) hi = y; i++ } }
    if (lo > hi) { lo = 0f; hi = 1f }
    if (hi - lo < 0.001f) hi = lo + 0.001f
    lo to hi
  }
  val lo = ext.first; val hi = ext.second
  val unit = units.values.firstOrNull { it != null } ?: "unit not recorded in log"
  Text("$title [$unit]  [%.2f … %.2f]".format(lo, hi) + (if (useFull) "  FULL-RATE" else ""), Modifier.padding(top = 12.dp), color = Cyan, style = MaterialTheme.typography.labelLarge)
  var boxW by remember { mutableStateOf(1f) }
  var tipW by remember { mutableStateOf(0f) }
  val density = LocalDensity.current
  Box(Modifier.fillMaxWidth().height(180.dp).onSizeChanged { boxW = it.width.toFloat().coerceAtLeast(1f) }) {
    Box(Modifier.fillMaxSize()
      .pointerInput(s.panMode) {
        detectTapGestures(onPress = { o -> s.cursor = s.from + (o.x / size.width).coerceIn(0f, 1f) * (s.to - s.from); tryAwaitRelease() })
      }
      .pointerInput(s.panMode) {
        detectHorizontalDragGestures(
          onDragStart = { o -> s.cursor = s.from + (o.x / size.width).coerceIn(0f, 1f) * (s.to - s.from) },
          onHorizontalDrag = { ch, dx ->
            if (s.panMode) window(s.from - dx / size.width * (s.to - s.from), s.to - s.from)
            else s.cursor = s.from + (ch.position.x / size.width).coerceIn(0f, 1f) * (s.to - s.from)
          })
      }
      .drawWithCache {
        val w = size.width; val h = size.height
        val paths = series.map { buildPath(it, s.from, s.to, lo, hi, w, h) }
        onDrawBehind {
          drawRect(Color(0x33223355))
          for (k in 1..3) drawLine(Color(0x22FFFFFF), Offset(0f, h * k / 4f), Offset(w, h * k / 4f), 1f)
          paths.forEachIndexed { i, p -> drawPath(p, palette[i % palette.size], style = Stroke(1.6.dp.toPx())) }
          val c = s.cursor
          if (c != null && c >= s.from && c <= s.to) {
            val cx = (c - s.from) / (s.to - s.from) * w
            drawLine(Color.White, Offset(cx, 0f), Offset(cx, h), 1.5.dp.toPx())
            series.forEachIndexed { i, sr ->
              val k = nearestIdx(sr.t, c)
              if (k >= 0 && sr.t[k] >= s.from && sr.t[k] <= s.to) {
                val px = (sr.t[k] - s.from) / (s.to - s.from) * w; val py = h * (1f - (sr.v[k] - lo) / (hi - lo))
                drawCircle(Color.White, 6.dp.toPx(), Offset(px, py)); drawCircle(palette[i % palette.size], 4.dp.toPx(), Offset(px, py))
              }
            }
          }
        }
      })
    val c = s.cursor
    if (c != null && c >= s.from && c <= s.to) {
      val cxPx = (c - s.from) / (s.to - s.from) * boxW
      val gap = with(density) { 12.dp.toPx() }
      val tx = if (cxPx + gap + tipW > boxW) cxPx - gap - tipW else cxPx + gap
      Column(Modifier.offset { IntOffset(tx.coerceIn(0f, (boxW - tipW).coerceAtLeast(0f)).toInt(), 4.dp.roundToPx()) }
        .onSizeChanged { tipW = it.width.toFloat() }
        .background(Color(0xEE0B1220), RoundedCornerShape(8.dp)).padding(8.dp)) {
        Text("t = %.3f s".format(c), color = Cyan, style = MaterialTheme.typography.labelSmall)
        series.forEachIndexed { i, sr ->
          val k = nearestIdx(sr.t, c)
          if (k < 0) Text("${sr.name}: no data", color = Muted, style = MaterialTheme.typography.labelSmall)
          else {
            val dt = (sr.t[k] - c) * 1000f
            val u = units[sr.name]?.let { " $it" } ?: " (unit not in log)"
            Text("${sr.name} = ${"%.4g".format(sr.v[k])}$u", color = palette[i % palette.size], style = MaterialTheme.typography.labelSmall)
            Text("  recorded sample at %.3f s".format(sr.t[k]) + (if (abs(dt) < 0.5f) "" else ", %.0f ms from cursor (nearest sample, not interpolated)".format(dt)),
              color = Muted, style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
  series.forEachIndexed { i, sr -> Text(sr.name, color = palette[i % palette.size], style = MaterialTheme.typography.labelSmall) }
}
