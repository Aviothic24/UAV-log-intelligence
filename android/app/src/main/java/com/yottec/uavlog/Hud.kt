package com.yottec.uavlog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import org.json.JSONObject

/** Mission Planner style HUD that replays the recorded flight. Missing values show as --. */
@Composable fun Hud(j: JSONObject) {
  val feeds = remember(j) {
    listOf("Roll" to ".Roll", "Pitch" to ".Pitch", "Yaw" to ".Yaw", "Altitude" to ".Alt", "GPS speed" to ".Spd", "Battery voltage" to ".Volt").map { (group, end) ->
      val a = j.getJSONObject("channels").optJSONArray(group) ?: return@map null
      val o = (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.getString("name").substringBefore(" #").endsWith(end) } ?: return@map null
      val t = o.getJSONArray("t"); val v = o.getJSONArray("v")
      Ser(group, FloatArray(t.length()) { t.getDouble(it).toFloat() }, FloatArray(v.length()) { v.getDouble(it).toFloat() })
    }
  }
  var time by remember(j) { mutableFloatStateOf(0f) }
  val span = feeds.maxOf { it?.t?.lastOrNull() ?: 0f }
  LaunchedEffect(j) { var last = withFrameNanos { it }; while (span > 0f) withFrameNanos { time = (time + (it - last)/1e9f) % span; last = it } }
  Canvas(Modifier.fillMaxWidth().aspectRatio(1.5f)) {
    val now = feeds.map { s -> if (s == null || s.t.isEmpty()) null else s.v[nearestIdx(s.t, time).coerceIn(0, s.v.size - 1)] }
    val w = size.width; val h = size.height; val deg = h/60f
    val ink = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = h*.055f; textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true }
    fun write(s: String, x: Float, y: Float) = drawContext.canvas.nativeCanvas.drawText(s, x, y, ink)
    fun show(n: Int, unit: String) = now[n]?.let { "%.1f%s".format(it, unit) } ?: "--"
    clipRect {
      rotate(-(now[0] ?: 0f)) {
        val y = center.y + (now[1] ?: 0f)*deg
        drawRect(Color(0xFF2F7FD0), Offset(-w, y - 3*h), Size(3*w, 3*h)); drawRect(Color(0xFF6B8E23), Offset(-w, y), Size(3*w, 3*h))
        drawLine(Color.White, Offset(-w, y), Offset(2*w, y), 3f)
        for (p in -30..30 step 10) if (p != 0) { val py = y - p*deg; drawLine(Color.White, Offset(w*.4f, py), Offset(w*.6f, py), 2f); write("$p", w*.36f, py + h*.02f) }
      }
      for (a in -60..60 step 15) rotate(a.toFloat()) { drawLine(Color.White, Offset(center.x, h*.14f), Offset(center.x, h*.19f), 2f) }
      rotate(-(now[0] ?: 0f)) { drawLine(Color.Red, Offset(center.x, h*.2f), Offset(center.x, h*.27f), 6f) }
      listOf(-1f, 1f).forEach { drawLine(Color.Red, Offset(center.x + it*w*.18f, center.y), Offset(center.x + it*w*.07f, center.y), 7f); drawLine(Color.Red, Offset(center.x + it*w*.07f, center.y), center + Offset(0f, h*.05f), 7f) }
      val shade = Color.Black.copy(alpha = .45f)
      drawRect(shade, size = Size(w, h*.11f)); drawRect(shade, Offset(0f, h*.42f), Size(w*.19f, h*.16f)); drawRect(shade, Offset(w*.81f, h*.42f), Size(w*.19f, h*.16f)); drawRect(shade, Offset(0f, h*.89f), Size(w, h*.11f))
      write("HDG " + (now[2]?.let { "%.0f°".format((it + 360f) % 360f) } ?: "--"), center.x, h*.08f)
      write("SPD", w*.095f, h*.4f); write(show(4, " m/s"), w*.095f, h*.52f)
      write("ALT", w*.905f, h*.4f); write(show(3, " m"), w*.905f, h*.52f)
      write("BAT ${show(5, " V")}   ROLL ${show(0, "°")}   PITCH ${show(1, "°")}   T %.0f s".format(time), center.x, h*.965f)
    }
  }
}
