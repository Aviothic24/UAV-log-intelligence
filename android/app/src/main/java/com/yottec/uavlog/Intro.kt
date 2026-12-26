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

const val INTRO_MS = 3200

/** Opening: the fleet flies in from depth. Tap to skip. */
@Composable fun Intro(onDone: () -> Unit) {
  val p = remember { Animatable(0f) }
  LaunchedEffect(Unit) { p.animateTo(1f, tween(INTRO_MS, easing = LinearEasing)); onDone() }
  Box(Modifier.fillMaxSize().background(Sky).clickable { onDone() }) {
    Hangar(Modifier.fillMaxSize(), 7)
    Column(Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(24.dp)) {
      Text("UAV Log\nIntelligence", style = MaterialTheme.typography.headlineMedium)
      Text("Rohit Kumar Rathore", color = Muted)
      Spacer(Modifier.height(16.dp))
      LinearProgressIndicator(progress = { p.value }, modifier = Modifier.fillMaxWidth())
    }
  }
}
