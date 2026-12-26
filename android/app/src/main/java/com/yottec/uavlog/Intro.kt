package com.yottec.uavlog
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.sin

const val INTRO_MS = 7000

private fun ease(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

/**
 * ~7 s start-up sequence using the owner's own drone photograph (same asset for both aircraft; no other drone model).
 * The progress bar is a TIMED animation only; it does not represent data loading. Tap anywhere to skip.
 * Propeller spin is not animated: the photograph has no separate propeller layers.
 */
@Composable fun Intro(onDone: () -> Unit) {
  val p = remember { Animatable(0f) }
  LaunchedEffect(Unit) { p.animateTo(1f, tween(INTRO_MS, easing = LinearEasing)); onDone() }
  val dens = LocalDensity.current.density
  val hPx = LocalConfiguration.current.screenHeightDp * dens
  Box(Modifier.fillMaxSize().clickable { onDone() }
    .graphicsLayer { alpha = 1f - ((p.value - 0.93f) / 0.07f).coerceIn(0f, 1f) }
    .background(Brush.verticalGradient(listOf(Color(0xFF03060D), Color(0xFF0A1428), Color(0xFF111C33))))) {
    Canvas(Modifier.fillMaxSize()) {
      drawRect(Brush.radialGradient(listOf(Color(0x3338BDF8), Color.Transparent), center = Offset(size.width * .5f, size.height * .38f), radius = size.width * .95f))
      drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0xCC000000)), center = Offset(size.width * .5f, size.height * .5f), radius = size.height * .75f))
    }
    // background aircraft: flies, loses stability, tumbles sideways and falls out of frame (same drone asset, dimmed)
    Image(painterResource(R.drawable.drone), null, Modifier.align(Alignment.TopEnd).padding(top = 110.dp, end = 16.dp).width(120.dp)
      .graphicsLayer {
        val q = p.value; val f = ease((q - 0.56f) / 0.30f); val unstable = ease((q - 0.50f) / 0.07f)
        val wob = (3f + 22f * unstable) * sin(q * 180f)
        alpha = 0.6f * ease(q / 0.10f) * (1f - ease((f - 0.75f) / 0.25f))
        translationY = sin(q * 25f) * 4f * dens * (1f - f) + f * f * hPx * 0.95f
        translationX = f * 70f * dens
        rotationZ = wob * (1f - f) + f * f * 150f
        rotationX = f * 60f
        scaleX = 1f - 0.12f * f; scaleY = scaleX
        cameraDistance = 12f * dens
      }, contentScale = ContentScale.Fit, colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.35f) }))
    // main aircraft: appears distant and approaches the viewer
    Image(painterResource(R.drawable.drone), "Drone", Modifier.align(Alignment.Center).fillMaxWidth(0.92f)
      .graphicsLayer {
        val q = p.value; val a = ease(q / 0.85f)
        alpha = ease(q / 0.12f)
        val sc = 0.10f + 0.95f * a; scaleX = sc; scaleY = sc
        translationY = -hPx * 0.07f * (1f - a) + sin(q * 21f) * 5f * dens * a
        rotationZ = 4f * sin(q * 15f) * (0.4f + a)
        rotationX = -12f * (1f - a) + 3f * sin(q * 11f)
        cameraDistance = 12f * dens
      }, contentScale = ContentScale.Fit)
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Column(Modifier.graphicsLayer { alpha = ease((p.value - 0.70f) / 0.12f) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.logo), "Office logo", Modifier.height(56.dp))
        Text("UAV Log Intelligence", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("Rohit Kumar Rathore", color = Color(0xFF93A4BD), style = MaterialTheme.typography.titleSmall)
      }
      Spacer(Modifier.height(14.dp))
      LinearProgressIndicator(progress = { p.value }, modifier = Modifier.fillMaxWidth().height(3.dp), color = Color(0xFF22D3EE), trackColor = Color(0x2238BDF8))
      Text("Starting up (timed animation)  -  tap to skip", color = Color(0xFF64748B), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
    }
  }
}
