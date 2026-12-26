package com.yottec.uavlog
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Graphite = Color(0xFF1F2937); private val Steel = Color(0xFF475569); private val Hi = Color(0xFFCBD5E1)

/** Original vector illustration of a hexacopter in slight top-down perspective (own artwork, not a photograph). */
fun DrawScope.drawDrone(c: Offset, r: Float, spin: Float, rollDeg: Float = 0f) {
  val k = 0.52f
  rotate(rollDeg, c) {
    drawOval(Brush.radialGradient(listOf(Color(0x5538BDF8), Color.Transparent), Offset(c.x, c.y + r * 0.6f), r * 0.9f), Offset(c.x - r * 0.9f, c.y + r * 0.45f), Size(r * 1.8f, r * 0.35f))
    val ends = List(6) { i -> val a = (i * 60 + 30) * PI / 180; Offset(c.x + (cos(a) * r).toFloat(), c.y + (sin(a) * r * k).toFloat()) }
    for (e in ends) {
      drawLine(Graphite, c, e, r * 0.075f, StrokeCap.Round)
      drawLine(Steel, Offset(c.x, c.y - r * 0.015f), Offset(e.x, e.y - r * 0.015f), r * 0.018f, StrokeCap.Round)
    }
    fun rotor(i: Int, e: Offset) {
      drawOval(Color(0x1A38BDF8), Offset(e.x - r * 0.42f, e.y - r * 0.42f * k), Size(r * 0.84f, r * 0.84f * k))
      drawOval(Color(0x5538BDF8), Offset(e.x - r * 0.42f, e.y - r * 0.42f * k), Size(r * 0.84f, r * 0.84f * k), style = Stroke(r * 0.008f))
      drawCircle(Graphite, r * 0.085f, e); drawCircle(Steel, r * 0.055f, e, style = Stroke(r * 0.012f))
      for (b in 0..1) {
        val ang = spin + b * PI.toFloat() + i * 0.7f
        drawLine(Hi, e, Offset(e.x + cos(ang) * r * 0.4f, e.y + sin(ang) * r * 0.4f * k), r * 0.026f, StrokeCap.Round)
      }
      val led = if (e.y > c.y) Color(0xFF22C55E) else Color(0xFFEF4444)
      drawCircle(led.copy(alpha = 0.35f), r * 0.05f, Offset(e.x, e.y + r * 0.07f)); drawCircle(led, r * 0.018f, Offset(e.x, e.y + r * 0.07f))
    }
    ends.forEachIndexed { i, e -> if (e.y <= c.y) rotor(i, e) }
    drawOval(Brush.radialGradient(listOf(Color(0xFF475569), Color(0xFF0F172A)), Offset(c.x - r * 0.08f, c.y - r * 0.06f), r * 0.42f), Offset(c.x - r * 0.34f, c.y - r * 0.22f), Size(r * 0.68f, r * 0.44f))
    drawOval(Color(0x9938BDF8), Offset(c.x - r * 0.34f, c.y - r * 0.22f), Size(r * 0.68f, r * 0.44f), style = Stroke(r * 0.012f))
    drawOval(Color(0x33FFFFFF), Offset(c.x - r * 0.2f, c.y - r * 0.16f), Size(r * 0.3f, r * 0.12f))
    drawCircle(Color(0xFF020617), r * 0.07f, Offset(c.x, c.y + r * 0.2f)); drawCircle(Color(0xFF38BDF8), r * 0.028f, Offset(c.x, c.y + r * 0.2f))
    ends.forEachIndexed { i, e -> if (e.y > c.y) rotor(i, e) }
    for (sx in listOf(-1f, 1f)) {
      drawLine(Steel, Offset(c.x + sx * r * 0.22f, c.y + r * 0.16f), Offset(c.x + sx * r * 0.34f, c.y + r * 0.55f), r * 0.024f, StrokeCap.Round)
      drawLine(Hi, Offset(c.x + sx * r * 0.5f, c.y + r * 0.55f), Offset(c.x + sx * r * 0.18f, c.y + r * 0.55f), r * 0.022f, StrokeCap.Round)
    }
  }
}

/** Damaged, crashed aircraft: open body with exposed board, battery pack and wires, snapped arms, loose motors and props. */
fun DrawScope.drawWreck(c: Offset, r: Float, t: Float) {
  drawOval(Color(0x55000000), Offset(c.x - r * 1.5f, c.y + r * 0.22f), Size(r * 3f, r * 0.3f))
  drawLine(Graphite, Offset(c.x - r * 0.5f, c.y + r * 0.02f), Offset(c.x - r * 1.1f, c.y + r * 0.2f), r * 0.07f, StrokeCap.Round)
  val zig = Path().apply { moveTo(c.x - r * 1.1f, c.y + r * 0.2f); lineTo(c.x - r * 1.18f, c.y + r * 0.14f); lineTo(c.x - r * 1.12f, c.y + r * 0.1f); lineTo(c.x - r * 1.22f, c.y + r * 0.05f) }
  drawPath(zig, Steel, style = Stroke(r * 0.018f, join = StrokeJoin.Round))
  val m1 = Offset(c.x - r * 1.6f, c.y + r * 0.2f)
  drawCircle(Graphite, r * 0.09f, m1); drawCircle(Steel, r * 0.055f, m1, style = Stroke(r * 0.012f))
  drawLine(Hi, Offset(c.x - r * 2.0f, c.y + r * 0.26f), Offset(c.x - r * 1.72f, c.y + r * 0.16f), r * 0.026f, StrokeCap.Round)
  drawLine(Graphite, Offset(c.x + r * 0.5f, c.y - r * 0.02f), Offset(c.x + r * 0.95f, c.y - r * 0.25f), r * 0.07f, StrokeCap.Round)
  drawLine(Graphite, Offset(c.x + r * 0.95f, c.y - r * 0.25f), Offset(c.x + r * 1.3f, c.y + r * 0.12f), r * 0.07f, StrokeCap.Round)
  val m2 = Offset(c.x + r * 1.34f, c.y + r * 0.14f)
  drawCircle(Graphite, r * 0.09f, m2); drawCircle(Steel, r * 0.055f, m2, style = Stroke(r * 0.012f))
  drawLine(Hi, Offset(c.x + r * 1.2f, c.y + r * 0.2f), Offset(c.x + r * 1.55f, c.y + r * 0.08f), r * 0.026f, StrokeCap.Round)
  drawLine(Hi, Offset(c.x + r * 1.7f, c.y + r * 0.22f), Offset(c.x + r * 1.88f, c.y + r * 0.27f), r * 0.024f, StrokeCap.Round)
  rotate(-8f, c) {
    drawRoundRect(Color(0xFF0F172A), Offset(c.x - r * 0.55f, c.y - r * 0.2f), Size(r * 1.1f, r * 0.42f), CornerRadius(r * 0.08f))
    drawRoundRect(Steel, Offset(c.x - r * 0.55f, c.y - r * 0.2f), Size(r * 1.1f, r * 0.42f), CornerRadius(r * 0.08f), style = Stroke(r * 0.015f))
    drawRoundRect(Color(0xFF0B3B3C), Offset(c.x - r * 0.48f, c.y - r * 0.15f), Size(r * 0.5f, r * 0.3f), CornerRadius(r * 0.02f))
    for (i in 0 until 4) drawLine(Color(0xAA34D399), Offset(c.x - r * 0.46f, c.y - r * 0.1f + i * r * 0.07f), Offset(c.x - r * 0.1f - i * r * 0.03f, c.y - r * 0.1f + i * r * 0.07f), r * 0.008f)
    for (i in 0 until 3) drawRect(Color(0xFF111827), Offset(c.x - r * 0.4f + i * r * 0.14f, c.y - r * 0.08f), Size(r * 0.09f, r * 0.09f))
    drawRoundRect(Color(0xFF1E293B), Offset(c.x + r * 0.08f, c.y - r * 0.15f), Size(r * 0.42f, r * 0.28f), CornerRadius(r * 0.03f))
    for (i in 1..3) drawLine(Color(0x6694A3B8), Offset(c.x + r * 0.08f + i * r * 0.105f, c.y - r * 0.15f), Offset(c.x + r * 0.08f + i * r * 0.105f, c.y + r * 0.13f), r * 0.008f)
    val crack = Path().apply { moveTo(c.x + r * 0.3f, c.y - r * 0.15f); lineTo(c.x + r * 0.26f, c.y - r * 0.05f); lineTo(c.x + r * 0.33f, c.y + r * 0.02f); lineTo(c.x + r * 0.28f, c.y + r * 0.13f) }
    drawPath(crack, Color(0xFF020617), style = Stroke(r * 0.014f))
    val w1 = Path().apply { moveTo(c.x - r * 0.05f, c.y - r * 0.02f); cubicTo(c.x + r * 0.05f, c.y - r * 0.3f, c.x + r * 0.35f, c.y - r * 0.4f, c.x + r * 0.55f, c.y - r * 0.28f) }
    drawPath(w1, Color(0xFFEF4444), style = Stroke(r * 0.012f, cap = StrokeCap.Round))
    val w2 = Path().apply { moveTo(c.x - r * 0.1f, c.y + r * 0.1f); cubicTo(c.x - r * 0.1f, c.y + r * 0.4f, c.x + r * 0.2f, c.y + r * 0.45f, c.x + r * 0.3f, c.y + r * 0.3f) }
    drawPath(w2, Color(0xFFFACC15), style = Stroke(r * 0.012f, cap = StrokeCap.Round))
  }
  drawArc(Steel, 180f, 180f, false, Offset(c.x + r * 0.2f, c.y + r * 0.02f), Size(r * 0.7f, r * 0.42f), style = Stroke(r * 0.02f))
  for (k in 0..2) {
    val p = Path(); p.moveTo(c.x + (k - 1) * r * 0.22f, c.y - r * 0.22f)
    for (i in 1..6) p.lineTo(c.x + (k - 1) * r * 0.22f + sin(t * 1.6f + k + i * 0.9f) * r * 0.07f, c.y - r * 0.22f - i * r * 0.13f)
    drawPath(p, Color(0x22CBD5E1), style = Stroke(r * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round))
  }
}

@Composable fun DroneArt(modifier: Modifier) {
  Canvas(modifier) { drawDrone(Offset(size.width / 2f, size.height * 0.42f), minOf(size.width * 0.4f, size.height * 0.85f), 0.4f) }
}

/** Indeterminate loader (rotating arcs around a small rotor). It does not represent real progress. */
@Composable fun LoaderRing(modifier: Modifier) {
  val tr = rememberInfiniteTransition(label = "loader")
  val a by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "a")
  val b by tr.animateFloat(360f, 0f, infiniteRepeatable(tween(2300, easing = LinearEasing)), label = "b")
  Canvas(modifier) {
    val c = center; val R = size.minDimension / 2f
    drawCircle(Color(0x1A38BDF8), R, c, style = Stroke(1f))
    drawArc(Color(0xFF22D3EE), a, 100f, false, Offset(c.x - R, c.y - R), Size(2f * R, 2f * R), style = Stroke(R * 0.09f, cap = StrokeCap.Round))
    drawArc(Color(0xB338BDF8), b, 70f, false, Offset(c.x - R * 0.75f, c.y - R * 0.75f), Size(1.5f * R, 1.5f * R), style = Stroke(R * 0.07f, cap = StrokeCap.Round))
    rotate(a * 3f, c) {
      drawLine(Hi, Offset(c.x - R * 0.36f, c.y), Offset(c.x + R * 0.36f, c.y), R * 0.07f, StrokeCap.Round)
      drawLine(Hi, Offset(c.x, c.y - R * 0.36f), Offset(c.x, c.y + R * 0.36f), R * 0.07f, StrokeCap.Round)
    }
    drawCircle(Color(0xFF22D3EE), R * 0.07f, c)
  }
}
