package com.yottec.uavlog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Wobbly, double-pass strokes that imitate a ball-point pen. Seeded, so a page always shows the same sketch. */
private class Pen(val ds: DrawScope, val col: Color, val rnd: Random, val w: Float) {
  fun j(a: Float) = (rnd.nextFloat() - 0.5f) * a
  fun stroke(p: Path) = ds.drawPath(p, col, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
  fun line(a: Offset, b: Offset, amp: Float = 2.4f) {
    repeat(2) {
      val p = Path(); p.moveTo(a.x + j(amp), a.y + j(amp))
      p.quadraticBezierTo((a.x + b.x) / 2f + j(amp * 2f), (a.y + b.y) / 2f + j(amp * 2f), b.x + j(amp), b.y + j(amp)); stroke(p)
    }
  }
  fun dash(a: Offset, b: Offset, n: Int = 16) { var i = 0; while (i < n) { line(lerp(a, b, i / n.toFloat()), lerp(a, b, (i + 1) / n.toFloat()), 0.8f); i += 2 } }
  fun arc(c: Offset, r: Float, from: Float, sweep: Float) {
    repeat(2) {
      val p = Path(); val n = 26
      for (i in 0..n) { val a = (from + sweep * i / n) * PI / 180; val rr = r * (1f + j(0.04f)); val x = c.x + (cos(a) * rr).toFloat(); val y = c.y + (sin(a) * rr).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
      stroke(p)
    }
  }
  fun circle(c: Offset, r: Float) = arc(c, r, -12f, 380f)
  fun rect(x: Float, y: Float, w: Float, h: Float) {
    line(Offset(x - 4f, y), Offset(x + w + 3f, y)); line(Offset(x + w, y - 3f), Offset(x + w + 1f, y + h + 4f))
    line(Offset(x + w + 3f, y + h), Offset(x - 3f, y + h)); line(Offset(x, y + h + 3f), Offset(x - 1f, y - 4f))
  }
  fun dim(a: Offset, b: Offset) { line(a, b); line(Offset(a.x, a.y - 8f), Offset(a.x, a.y + 8f), 1f); line(Offset(b.x, b.y - 8f), Offset(b.x, b.y + 8f), 1f) }
}

private fun DrawScope.pen(kind: String, c: Offset, u: Float) {
  val pen = Pen(this, Color(0xFF7DD3FC).copy(alpha = 0.15f), Random(kind.hashCode()), 1.3.dp.toPx())
  when (kind) {
    "airframe" -> {
      for (i in 0 until 6) { val a = i * PI / 3 + PI / 6; val e = Offset(c.x + (cos(a) * u * 1.5f).toFloat(), c.y + (sin(a) * u * 1.2f).toFloat())
        pen.line(c, e); pen.circle(e, u * 0.12f); pen.arc(e, u * 0.42f, 20f, 140f); pen.arc(e, u * 0.42f, 200f, 140f) }
      pen.circle(c, u * 0.36f); pen.rect(c.x - u * 0.3f, c.y - u * 0.18f, u * 0.6f, u * 0.36f)
      pen.dash(Offset(c.x, c.y - u * 1.5f), Offset(c.x, c.y + u * 1.5f)); pen.dim(Offset(c.x - u * 1.6f, c.y + u * 1.7f), Offset(c.x + u * 1.6f, c.y + u * 1.7f))
    }
    "fc" -> {
      pen.rect(c.x - u * 1.2f, c.y - u * 0.8f, u * 2.4f, u * 1.6f)
      for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) pen.circle(Offset(c.x + sx * u * 1.0f, c.y + sy * u * 0.62f), u * 0.08f)
      pen.rect(c.x - u * 0.45f, c.y - u * 0.35f, u * 0.5f, u * 0.5f); pen.rect(c.x + u * 0.25f, c.y - u * 0.3f, u * 0.4f, u * 0.3f)
      for (k in 0 until 7) pen.line(Offset(c.x - u * 0.9f + k * u * 0.3f, c.y - u * 0.8f), Offset(c.x - u * 0.9f + k * u * 0.3f, c.y - u * 1.05f), 1f)
      pen.circle(Offset(c.x + u * 1.9f, c.y), u * 0.4f); pen.circle(Offset(c.x + u * 1.9f, c.y), u * 0.25f); pen.dash(Offset(c.x + u * 1.2f, c.y), Offset(c.x + u * 1.5f, c.y), 6)
    }
    "motor" -> {
      pen.circle(c, u * 0.9f); pen.circle(c, u * 0.6f); pen.circle(c, u * 0.18f)
      for (k in 0 until 12) { val a = k * PI / 6; pen.line(Offset(c.x + (cos(a) * u * 0.25f).toFloat(), c.y + (sin(a) * u * 0.25f).toFloat()), Offset(c.x + (cos(a) * u * 0.6f).toFloat(), c.y + (sin(a) * u * 0.6f).toFloat()), 1f) }
      pen.dash(Offset(c.x - u * 1.8f, c.y), Offset(c.x + u * 1.2f, c.y)); pen.rect(c.x + u * 1.3f, c.y - u * 0.35f, u * 1.0f, u * 0.7f)
      for (k in -1..1) pen.line(Offset(c.x + u * 0.9f, c.y + k * u * 0.12f), Offset(c.x + u * 1.3f, c.y + k * u * 0.18f), 1f)
      pen.arc(Offset(c.x - u * 1.4f, c.y), u * 0.5f, 100f, 160f); pen.arc(Offset(c.x - u * 1.4f, c.y), u * 0.5f, 280f, 160f)
    }
    "power" -> {
      pen.rect(c.x - u * 1.6f, c.y - u * 0.55f, u * 2.2f, u * 1.1f); for (k in 1..3) pen.line(Offset(c.x - u * 1.6f + k * u * 0.55f, c.y - u * 0.55f), Offset(c.x - u * 1.6f + k * u * 0.55f, c.y + u * 0.55f), 1f)
      pen.rect(c.x + u * 0.6f, c.y - u * 0.2f, u * 0.2f, u * 0.4f); pen.rect(c.x + u * 1.3f, c.y - u * 0.7f, u * 1.3f, u * 1.4f)
      pen.circle(Offset(c.x + u * 1.95f, c.y), u * 0.3f); pen.line(Offset(c.x + u * 0.8f, c.y), Offset(c.x + u * 1.3f, c.y)); pen.dim(Offset(c.x - u * 1.6f, c.y + u * 1.0f), Offset(c.x + u * 0.6f, c.y + u * 1.0f))
    }
    "gps" -> {
      pen.circle(c, u * 0.8f); pen.circle(c, u * 0.5f); pen.line(Offset(c.x - u * 0.8f, c.y), Offset(c.x + u * 0.8f, c.y), 1f); pen.line(Offset(c.x, c.y - u * 0.8f), Offset(c.x, c.y + u * 0.8f), 1f)
      pen.line(Offset(c.x, c.y + u * 0.8f), Offset(c.x, c.y + u * 1.5f)); for (k in 1..3) pen.arc(Offset(c.x + u * 0.9f, c.y - u * 0.9f), u * 0.35f * k, -90f, 90f)
      pen.rect(c.x - u * 1.8f, c.y - u * 1.5f, u * 0.5f, u * 0.25f); pen.rect(c.x - u * 1.1f, c.y - u * 1.5f, u * 0.5f, u * 0.25f); pen.dash(Offset(c.x - u * 1.3f, c.y - u * 1.2f), Offset(c.x - u * 0.5f, c.y - u * 0.5f), 8)
    }
    else -> {
      pen.rect(c.x - u * 1.5f, c.y - u * 0.7f, u * 3f, u * 1.4f); pen.circle(Offset(c.x - u * 0.7f, c.y + u * 0.1f), u * 0.3f); pen.circle(Offset(c.x + u * 0.7f, c.y + u * 0.1f), u * 0.3f)
      pen.line(Offset(c.x - u * 1.2f, c.y - u * 0.7f), Offset(c.x - u * 1.5f, c.y - u * 1.4f)); pen.line(Offset(c.x + u * 1.2f, c.y - u * 0.7f), Offset(c.x + u * 1.5f, c.y - u * 1.4f))
      for (k in 0 until 4) pen.line(Offset(c.x - u * 0.4f + k * u * 0.27f, c.y - u * 0.55f), Offset(c.x - u * 0.4f + k * u * 0.27f, c.y - u * 0.3f), 1f)
      for (k in 1..3) pen.arc(Offset(c.x + u * 1.5f, c.y - u * 1.4f), u * 0.3f * k, -60f, 100f)
    }
  }
}

/** Subtle hand-drawn engineering sketch in the lower part of a page, behind the content. */
@Composable fun BoxScope.PenSketch(kind: String) {
  Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f)) {
    pen(kind, Offset(size.width * 0.5f, size.height * 0.5f), minOf(size.width, size.height) * 0.2f)
  }
}
