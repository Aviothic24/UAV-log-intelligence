package com.yottec.uavlog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

private fun DrawScope.sketch(kind: Int, c: Offset, r: Float) {
  val ink = Color(0xFF7FB4E0).copy(alpha = .2f); val pen = Stroke(2.5f, cap = StrokeCap.Round)
  fun p(x: Float, y: Float) = c + Offset(x*r, y*r)
  fun line(a: Float, b: Float, x: Float, y: Float) = drawLine(ink, p(a, b), p(x, y), 2.5f, StrokeCap.Round)
  fun ring(x: Float, y: Float, q: Float) = drawCircle(ink, q*r, p(x, y), style = pen)
  fun box(x: Float, y: Float, w: Float, h: Float) = drawRect(ink, p(x, y), Size(w*r, h*r), style = pen)
  fun spoke(deg: Int, from: Float, to: Float) { val a = deg*PI.toFloat()/180f; line(from*cos(a), from*sin(a), to*cos(a), to*sin(a)) }
  when (kind) {
    0 -> { ring(0f,0f,1f); line(-1f,.1f,1f,-.15f); line(-.5f,0f,-.15f,0f); line(.15f,0f,.5f,0f); line(-.15f,0f,0f,.15f); line(0f,.15f,.15f,0f); for (a in 210..330 step 20) spoke(a, .82f, 1f) }   // attitude
    1 -> { ring(0f,0f,1f); ring(0f,0f,.72f); for (a in 0 until 360 step 15) spoke(a, if (a % 90 == 0) .72f else .88f, 1f); line(0f,-.65f,-.15f,.3f); line(0f,-.65f,.15f,.3f); line(-.15f,.3f,.15f,.3f) }   // compass
    2 -> { val w = listOf(-1f to .7f, -.5f to -.5f, .2f to -.1f, .6f to -.8f, 1f to .4f); w.zipWithNext { a, b -> line(a.first,a.second,b.first,b.second) }; w.forEach { ring(it.first,it.second,.13f) }; box(-1.1f,.85f,.2f,.2f) }   // waypoints
    3 -> { line(-.7f,-.7f,.7f,.7f); line(.7f,-.7f,-.7f,.7f); box(-.25f,-.25f,.5f,.5f); listOf(-.7f,.7f).forEach { x -> listOf(-.7f,.7f).forEach { y -> ring(x,y,.42f); ring(x,y,.08f) } } }   // quad
    4 -> { box(-.25f,-.25f,.5f,.5f); box(-1.1f,-.18f,.7f,.36f); box(.4f,-.18f,.7f,.36f); line(-.4f,0f,-.25f,0f); line(.25f,0f,.4f,0f); ring(0f,.55f,.18f); ring(0f,.55f,.4f) }   // satellite
    5 -> { box(-.9f,-.5f,1.8f,1.1f); ring(-.45f,.1f,.25f); ring(.45f,.1f,.25f); line(-.6f,-.5f,-.8f,-1f); line(.6f,-.5f,.8f,-1f); box(-.2f,-.35f,.4f,.25f) }   // transmitter
    6 -> { var last = 0f; line(-1.1f,.6f,1.1f,.6f); line(-1.1f,-.6f,-1.1f,.6f); for (n in 1..22) { val y = .3f*sin(n*1.3f)*cos(n*.37f); line(-1.1f + (n-1)*.1f, last, -1.1f + n*.1f, y); last = y } }   // telemetry
    7 -> { box(-.7f,-.7f,1.4f,1.4f); box(-.25f,-.25f,.5f,.5f); for (n in -2..2) { line(n*.2f,-.7f,n*.2f,-.95f); line(n*.2f,.7f,n*.2f,.95f) }; line(0f,.15f,0f,-.15f); line(0f,-.15f,.1f,-.03f) }   // flight controller
    else -> { ring(0f,0f,.15f); for (a in listOf(0, 180)) { spoke(a - 8, .15f, 1f); spoke(a + 8, .15f, .9f); spoke(a, .9f, 1.1f) }; ring(0f,0f,1.15f) }   // propeller
  }
}

/** Several avionics sketches spread over the whole page, arranged differently on each one. */
@Composable fun BoxScope.PenSketch(kind: String) {
  val first = listOf("airframe", "fc", "motor", "gps", "power", "rc").indexOf(kind).coerceAtLeast(0)
  Canvas(Modifier.matchParentSize()) {
    for (row in 0..3) for (col in 0..1) {
      val n = row*2 + col
      val c = Offset(size.width*(if (col == 0) .24f else .76f), size.height*(.13f + row*.25f + col*.06f))
      rotate(((n*37 + first*11) % 21 - 10).toFloat(), c) { sketch((n + first*2) % 9, c, min(size.width*.17f, size.height*.09f)) }
    }
  }
}
