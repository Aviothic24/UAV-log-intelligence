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

/** Opening: drones only, no text. */
@Composable fun Intro(onDone: () -> Unit) {
  LaunchedEffect(Unit) { kotlinx.coroutines.delay(INTRO_MS.toLong()); onDone() }
  Box(Modifier.fillMaxSize().background(Sky)) { Hangar(Modifier.fillMaxSize(), 9) }
}
