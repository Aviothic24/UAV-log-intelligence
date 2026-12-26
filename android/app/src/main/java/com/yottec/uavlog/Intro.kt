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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

const val INTRO_MS = 7000

private fun ease(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

/**
 * ~7 s start-up sequence drawn entirely in code (original illustration): the aircraft approaches with spinning rotors,
 * a second aircraft in the background loses stability and falls toward a crashed airframe (open body, exposed internals)
 * lying at the bottom. The loader is an indeterminate animation, not a progress measure. Tap anywhere to skip.
 */
@Composable fun Intro(onDone: () -> Unit) {
  val p = remember { Animatable(0f) }
  LaunchedEffect(Unit) { p.animateTo(1f, tween(INTRO_MS, easing = LinearEasing)); onDone() }
  val hDp = LocalConfiguration.current.screenHeightDp
  val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0.45f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
  Box(Modifier.fillMaxSize().clickable { onDone() }
    .graphicsLayer { alpha = 1f - ((p.value - 0.93f) / 0.07f).coerceIn(0f, 1f) }
    .background(Brush.verticalGradient(listOf(Color(0xFF03060D), Color(0xFF0A1428), Color(0xFF111C33))))) {
    Canvas(Modifier.fillMaxSize()) {
      drawRect(Brush.radialGradient(listOf(Color(0x3338BDF8), Color.Transparent), center = Offset(size.width * .5f, size.height * .4f), radius = size.width * .95f))
    }
    // main aircraft
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = ease(p.value / 0.12f) }) {
      val q = p.value; val a = ease(q / 0.5f); val w = size.width; val h = size.height
      drawDrone(Offset(w * .5f + sin(q * 13f) * w * .01f, h * .40f + sin(q * 17f) * h * .006f - (1f - a) * h * .04f), w * (0.10f + 0.20f * a), q * 7f * 38f, 3.5f * sin(q * 11f) * (0.3f + a))
    }
    // background aircraft: loses stability, tumbles sideways and falls toward the wreck
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 0.7f * ease(p.value / 0.10f) * (1f - ease((p.value - 0.80f) / 0.05f)) }) {
      val q = p.value; val w = size.width; val h = size.height
      val f = ease((q - 0.50f) / 0.30f); val unstable = ease((q - 0.46f) / 0.07f)
      val x = w * (0.80f - 0.30f * f * f); val y = h * (0.20f + 0.67f * f * f) + sin(q * 25f) * 4f * (1f - f)
      rotate((2f + 18f * unstable) * sin(q * 160f) * (1f - f) + f * f * 210f, Offset(x, y)) { drawDrone(Offset(x, y), w * 0.075f, q * 7f * 38f * (1f - 0.8f * f), 0f) }
    }
    // crashed aircraft at the bottom
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 0.95f * ease(p.value / 0.08f) }) {
      val q = p.value; val w = size.width; val h = size.height
      drawWreck(Offset(w * .5f, h * .885f), w * .17f, q * 7f)
      val d = ((q - 0.80f) / 0.12f).coerceIn(0f, 1f)
      if (d > 0.001f && d < 0.999f) drawOval(Color(0xFF94A3B8).copy(alpha = 0.22f * (1f - d)), Offset(w * .5f - w * .3f * d, h * .9f - w * .04f * d), androidx.compose.ui.geometry.Size(w * .6f * d, w * .08f * d), style = Stroke(2f))
    }
    Column(Modifier.align(Alignment.TopCenter).padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Image(painterResource(R.drawable.logo), "Office logo", Modifier.height(44.dp))
      Spacer(Modifier.height(8.dp))
      Text("UAV Log Intelligence", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
      Text("Rohit Kumar Rathore", color = Color(0xFF93A4BD), style = MaterialTheme.typography.titleSmall)
    }
    Column(Modifier.align(Alignment.Center).offset(y = (hDp * 0.20f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
      LoaderRing(Modifier.size(64.dp))
      Spacer(Modifier.height(12.dp))
      Text("Loading…", color = Color(0xFFE2E8F0).copy(alpha = pulse), style = MaterialTheme.typography.titleSmall, letterSpacing = 2.sp)
    }
  }
}
