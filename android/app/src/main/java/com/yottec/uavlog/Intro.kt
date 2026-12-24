package com.yottec.uavlog
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

const val INTRO_MS = 2500

/** Short opening animation: a multirotor flies along a dashed flight path. Tap anywhere to skip. */
@Composable fun Intro(onDone: () -> Unit) {
  val p = remember { Animatable(0f) }
  LaunchedEffect(Unit) { p.animateTo(1f, tween(INTRO_MS, easing = LinearEasing)); onDone() }
  val spin by rememberInfiniteTransition(label = "rotor").animateFloat(0f, 6.2832f, infiniteRepeatable(tween(220, easing = LinearEasing)), label = "spin")
  val cyan = Color(0xFF22D3EE)
  Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF050A14), Color(0xFF0B1730)))).clickable { onDone() }) {
    Canvas(Modifier.fillMaxSize()) {
      val w = size.width; val h = size.height
      var gx = 0f
      while (gx < w) { drawLine(Color(0x1222D3EE), Offset(gx, 0f), Offset(gx, h), 1f); gx += 48.dp.toPx() }
      var gy = 0f
      while (gy < h) { drawLine(Color(0x1222D3EE), Offset(0f, gy), Offset(w, gy), 1f); gy += 48.dp.toPx() }
      fun bez(t: Float): Offset {
        val a = Offset(-0.1f * w, 0.60f * h); val b = Offset(0.25f * w, 0.25f * h); val c = Offset(0.6f * w, 0.62f * h); val d = Offset(1.1f * w, 0.30f * h)
        val u = 1 - t
        return Offset(u * u * u * a.x + 3 * u * u * t * b.x + 3 * u * t * t * c.x + t * t * t * d.x,
                      u * u * u * a.y + 3 * u * u * t * b.y + 3 * u * t * t * c.y + t * t * t * d.y)
      }
      val path = Path(); path.moveTo(bez(0f).x, bez(0f).y)
      var k = 1
      while (k <= 60) { val q = bez(p.value * k / 60f); path.lineTo(q.x, q.y); k++ }
      drawPath(path, cyan.copy(alpha = 0.55f), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))))
      val pos = bez(p.value) + Offset(0f, sin(p.value * 25f) * 4.dp.toPx())
      val u = 1.dp.toPx()
      drawOval(Color(0x33000000), Offset(pos.x - 30 * u, pos.y + 34 * u), androidx.compose.ui.geometry.Size(60 * u, 8 * u))
      val rot = listOf(Offset(-46f, -14f), Offset(46f, -14f), Offset(-40f, 16f), Offset(40f, 16f))
      for (r in rot) {
        val c = Offset(pos.x + r.x * u, pos.y + r.y * u)
        drawLine(Color(0xFF475569), pos, c, 3 * u)
        drawOval(Color(0x2238BDF8), Offset(c.x - 24 * u, c.y - 7 * u), androidx.compose.ui.geometry.Size(48 * u, 14 * u))
        for (b in 0..1) { val ang = spin + b * 3.1416f; drawLine(Color(0xFFE2E8F0), Offset(c.x - cos(ang) * 22 * u, c.y - sin(ang) * 6 * u), Offset(c.x + cos(ang) * 22 * u, c.y + sin(ang) * 6 * u), 2 * u) }
        drawCircle(Color(0xFF1E293B), 3 * u, c)
      }
      drawRoundRect(Color(0xFF1E293B), Offset(pos.x - 20 * u, pos.y - 9 * u), androidx.compose.ui.geometry.Size(40 * u, 18 * u), androidx.compose.ui.geometry.CornerRadius(8 * u))
      drawRoundRect(cyan, Offset(pos.x - 20 * u, pos.y - 9 * u), androidx.compose.ui.geometry.Size(40 * u, 18 * u), androidx.compose.ui.geometry.CornerRadius(8 * u), style = Stroke(1.5f * u))
      drawCircle(Color(0xFF38BDF8), 3 * u, Offset(pos.x, pos.y + 4 * u))
    }
    Image(painterResource(R.drawable.logo), "Office logo", Modifier.align(Alignment.TopCenter).padding(top = 72.dp).height(88.dp))
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      val a = (p.value * 3f).coerceIn(0f, 1f)
      Text("UAV Log Intelligence", color = Color.White.copy(alpha = a), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
      Text("Rohit Kumar Rathore", color = Color(0xFF93A4BD).copy(alpha = a), style = MaterialTheme.typography.titleSmall)
      Spacer(Modifier.height(16.dp))
      Text("Tap to skip", color = Color(0xFF64748B), style = MaterialTheme.typography.labelSmall)
    }
  }
}
