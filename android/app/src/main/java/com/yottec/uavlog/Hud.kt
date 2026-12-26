package com.yottec.uavlog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlin.math.*

/** Mission Planner HUD, drawn on a 924 x 690 grid and driven by a replay of the log. */
@Composable fun Hud(j: JSONObject) {
  val feeds = remember(j) {
    listOf("Roll/.Roll", "Pitch/.Pitch", "Yaw/.Yaw", "Altitude/.Alt", "GPS speed/.Spd", "Battery voltage/.Volt", "Current/.Curr",
      "GPS satellites/.NSats", "Vibration/.VibeX", "Vibration/.VibeY", "Vibration/.VibeZ").map { key ->
      val a = j.getJSONObject("channels").optJSONArray(key.substringBefore('/'))
      val o = a?.let { (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.getString("name").substringBefore(" #").endsWith(key.substringAfter('/')) } }
      o?.let { val t = o.getJSONArray("t"); val v = o.getJSONArray("v")
        Ser(key, FloatArray(t.length()) { t.getDouble(it).toFloat() }, FloatArray(v.length()) { v.getDouble(it).toFloat() }) }
    }
  }
  fun past(key: String, time: Float) = j.getJSONObject("report").optJSONArray(key)?.let { a ->
    (0 until a.length()).map { a.getJSONObject(it) }.filter { it.getDouble("time_us")/1e6 - j.getDouble("t0_s") <= time }.maxByOrNull { it.getDouble("time_us") } }
  var time by remember(j) { mutableFloatStateOf(0f) }
  val span = feeds.maxOf { it?.t?.lastOrNull() ?: 0f }
  LaunchedEffect(j) { var last = withFrameNanos { it }; while (span > 0f) withFrameNanos { time = (time + (it - last)/1e9f) % span; last = it } }
  val ink = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
  Canvas(Modifier.widthIn(max = 500.dp).fillMaxWidth(.92f).aspectRatio(924f/690f)) {
    val now = feeds.map { s -> if (s == null || s.v.isEmpty()) null else s.v[nearestIdx(s.t, time).coerceIn(0, s.v.size - 1)] }
    val roll = now[0] ?: 0f; val pitch = now[1] ?: 0f; val yaw = now[2] ?: 0f
    val pale = Color(0xFFE4E4E4); val mid = Offset(462f, 377f)
    fun write(s: String, x: Float, y: Float, sz: Float = 30f, c: Int = -1, align: android.graphics.Paint.Align = android.graphics.Paint.Align.CENTER) {
      ink.textSize = sz; ink.textAlign = align
      ink.style = android.graphics.Paint.Style.STROKE; ink.strokeWidth = 4f; ink.color = 0xAA222222.toInt(); drawContext.canvas.nativeCanvas.drawText(s, x, y, ink)
      ink.style = android.graphics.Paint.Style.FILL; ink.color = c; drawContext.canvas.nativeCanvas.drawText(s, x, y, ink)
    }
    val red = android.graphics.Color.RED; val left = android.graphics.Paint.Align.LEFT
    fun line(a: Float, b: Float, x: Float, y: Float, c: Color = pale, w: Float = 3f) = drawLine(c, Offset(a, b), Offset(x, y), w)
    scale(size.width/924f, size.width/924f, Offset.Zero) { translate(0f, -31f) { clipRect(0f, 31f, 924f, 721f) {
      rotate(-roll, mid) {
        val h = 377f + pitch*10f
        drawRect(Brush.verticalGradient(listOf(Color(0xFF5F76F0), Color(0xFFB4DCEB)), h - 340f, h), Offset(-600f, h - 1400f), Size(2100f, 1400f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF9DB824), Color(0xFF6C7F14)), h, h + 340f), Offset(-600f, h), Size(2100f, 1400f))
        clipRect(0f, 150f, 924f, 640f) { for (d in -40..40 step 5) { val y = h - d*10f; val ten = d % 10 == 0
          line(if (ten) 370f else 396f, y, if (ten) 554f else 528f, y, if (d == 0) Color(0xFF127A12) else pale)
          if (ten) write("$d", 340f, y + 10f) } }
      }
      rotate(-roll, mid) {
        drawArc(pale, 210f, 120f, false, Offset(200f, 115f), Size(524f, 524f), style = Stroke(3f))
        for (a in listOf(-60, -45, -30, -20, -10, 0, 10, 20, 30, 45, 60)) rotate(a.toFloat(), mid) { line(462f, 115f, 462f, 103f); write("${abs(a)}", 462f, 98f, 28f) }
      }
      val tri = Path().apply { moveTo(462f, 118f); lineTo(449f, 138f); lineTo(475f, 138f); close() }; drawPath(tri, Color.Red, style = Stroke(3f))
      line(139f, 377f, 231f, 377f, Color.Red, 5f); line(693f, 377f, 785f, 377f, Color.Red, 5f)
      line(385f, 411f, 462f, 377f, Color.Red, 5f); line(462f, 377f, 539f, 411f, Color.Red, 5f)
      // heading tape
      drawRect(Color(0xFF93A3F8), Offset(0f, 31f), Size(924f, 50f))
      drawRect(Color.White.copy(alpha = .85f), Offset(434f, 31f), Size(56f, 50f))
      for (d in -15..375 step 15) { var off = (d - yaw) % 360f; if (off > 180f) off -= 360f; if (off < -180f) off += 360f
        val x = 462f + off*7.6f; val n = (d + 360) % 360
        write(if (n % 45 == 0) listOf("N","NE","E","SE","S","SW","W","NW")[n/45] else "$n", x, 61f); line(x, 70f, x, 81f) }
      // speed and altitude tapes
      listOf(0f to now[4], 832f to now[3]).forEachIndexed { i, (x, value) ->
        drawRect(Color.White.copy(alpha = .3f), Offset(x, 204f), Size(92f, 346f))
        val v = value ?: 0f
        clipRect(x, 204f, x + 92f, 550f) { for (k in -4..4) { val mark = (floor(v/5f) + k)*5f; write("%.0f".format(mark), x + 40f, 387f - (mark - v)*13.3f, 27f) } }
        drawRect(Color.Black, Offset(x, 364f), Size(92f, 27f))
        write(value?.let { "%.1f".format(it) + if (i == 0) " m/s" else " m" } ?: "--", x + 46f, 385f, 22f)
      }
      // vibration bars
      listOf(8, 9, 10).forEachIndexed { i, n -> val x = 30f + i*40f; line(x, 95f, x, 165f, pale.copy(alpha = .5f), 6f)
        line(x, 165f, x, 165f - ((now[n] ?: 0f)/60f).coerceIn(.03f, 1f)*70f, if ((now[n] ?: 0f) > 30f) Color.Red else Color(0xFF127A12), 8f) }
      write("%02d:%02d".format(time.toInt()/60, time.toInt() % 60), 860f, 184f)
      past("events", time)?.let { write(it.getString("type").uppercase(), 462f, 297f, 40f, red) }
      write("AS --", 4f, 582f, align = left); write("GS " + (now[4]?.let { "%.1fm/s".format(it) } ?: "--"), 4f, 612f, align = left)
      write(past("modes", time)?.let { if (it.isNull("name")) "Mode " + it.optString("number") else it.getString("name") } ?: "Unknown", 920f, 582f, c = red, align = android.graphics.Paint.Align.RIGHT)
      write("Bat1 " + (now[5]?.let { "%.2fv".format(it) } ?: "--") + " " + (now[6]?.let { "%.1f A".format(it) } ?: ""), 24f, 708f, 28f, if (now[5] == null) red else -1, left)
      write("EKF", 427f, 708f); write("Vibe", 543f, 708f, c = if (listOf(8, 9, 10).any { (now[it] ?: 0f) > 30f }) red else -1)
      write(now[7]?.let { "GPS: %.0f sats".format(it) } ?: "GPS: No GPS", 716f, 708f, 28f, if ((now[7] ?: 0f) < 6f) red else -1)
    } } }
  }
}
