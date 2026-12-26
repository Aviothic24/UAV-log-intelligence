package com.yottec.uavlog
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

const val INTRO_MS = 9000

/** Opening: drones, a progress slider and "Loading...". */
@Composable fun Intro(onDone: () -> Unit) {
  val p = remember { Animatable(0f) }
  LaunchedEffect(Unit) { p.animateTo(1f, tween(INTRO_MS, easing = CubicBezierEasing(.3f, .1f, .5f, 1f))); onDone() }
  Box(Modifier.fillMaxSize().background(Sky)) {
    Hangar(Modifier.fillMaxSize(), 9)
    Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(36.dp).widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val end = androidx.compose.ui.geometry.Offset(size.width*p.value, center.y); val start = androidx.compose.ui.geometry.Offset(0f, center.y)
        val round = androidx.compose.ui.graphics.StrokeCap.Round
        drawLine(androidx.compose.ui.graphics.Color.White.copy(alpha = .12f), start, androidx.compose.ui.geometry.Offset(size.width, center.y), 5.dp.toPx(), round)
        drawLine(Orange.copy(alpha = .25f), start, end, 11.dp.toPx(), round)
        drawLine(Orange, start, end, 5.dp.toPx(), round)
        drawCircle(androidx.compose.ui.graphics.Color.White, 5.dp.toPx(), end)
      }
      Spacer(Modifier.height(10.dp))
      Text("Loading...", color = Muted, style = MaterialTheme.typography.titleMedium)
    }
  }
}
