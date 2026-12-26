package com.yottec.uavlog
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import kotlin.math.*

private class V(val x: Float, val y: Float, val z: Float) {
  operator fun plus(o: V) = V(x+o.x, y+o.y, z+o.z)
  operator fun minus(o: V) = V(x-o.x, y-o.y, z-o.z)
  operator fun times(k: Float) = V(x*k, y*k, z*k)
  val len get() = sqrt(x*x+y*y+z*z)
  fun yaw(a: Float) = V(x*cos(a)+z*sin(a), y, -x*sin(a)+z*cos(a))
  fun pitch(a: Float) = V(x, y*cos(a)-z*sin(a), y*sin(a)+z*cos(a))
  fun roll(a: Float) = V(x*cos(a)-y*sin(a), x*sin(a)+y*cos(a), z)
}
private class Face(val p: List<V>, val c: Color)
private fun box(at: V, hx: Float, hy: Float, hz: Float, turn: Float, c: Color): List<Face> {
  val v = (0..7).map { V(if (it and 1 == 0) -hx else hx, if (it and 2 == 0) -hy else hy, if (it and 4 == 0) -hz else hz).yaw(turn) + at }
  return listOf("0132","4576","0154","2376","0264","1375").map { s -> Face(s.map { v[it - '0'] }, c) }
}
private val Shell = Color(0xFFD9DEE6); private val Carbon = Color(0xFF4A5366)
private val hubs = (0..3).map { V(.25f, -.035f, 0f).yaw((PI/4 + it*PI/2).toFloat()) }
private val airframe: List<Face> = buildList {
  (0..3).forEach { val a = (PI/4 + it*PI/2).toFloat()
    addAll(box(V(.125f,0f,0f).yaw(a), .125f, .012f, .018f, a, Carbon))
    addAll(box(hubs[it] + V(0f,.022f,0f), .028f, .025f, .028f, a, Shell)) }
  addAll(box(V(0f,0f,0f), .085f, .035f, .11f, 0f, Shell))
  addAll(box(V(0f,-.045f,.01f), .055f, .016f, .07f, 0f, Orange))
  addAll(box(V(0f,.07f,-.085f), .034f, .032f, .034f, 0f, Carbon))   // gimbal camera
  listOf(-.07f, .07f).forEach { addAll(box(V(it,.08f,.02f), .007f, .05f, .007f, 0f, Carbon)) }
}

private class Drone(val i: Int, var p: V) { var v = V(0f,0f,0f); var kick = 0f }

/** Interactive 3D scene: drones patrol crossing paths, collide elastically and flee a finger or cursor. */
@Composable fun Hangar(modifier: Modifier, count: Int = 5) {
  val still = android.provider.Settings.Global.getFloat(LocalContext.current.contentResolver, "animator_duration_scale", 1f) == 0f
  val drones = remember { List(count) { Drone(it, V((it - count/2) * 1.4f, -2f + it % 2 * 4f, 4f + it)) } }
  val bounds = remember { floatArrayOf(1f, 1f, 1f) }   // half width, half height, pixels per unit
  val finger = remember { arrayOfNulls<Offset>(1) }
  val size = remember { floatArrayOf(0f, 0f) }
  var time by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    var last = withFrameNanos { it }
    while (true) withFrameNanos { now ->
      val dt = ((now - last) / 1e9f).coerceAtMost(.033f); last = now
      val t = if (still) 0f else time
      val (hx, hy, u) = bounds
      drones.forEach { d ->
        val home = V(hx*.68f*sin(t*(.23f+d.i*.031f) + d.i*2.1f), hy*.55f*sin(t*(.31f+d.i*.023f) + d.i*1.3f), .35f*sin(t*.4f + d.i))
        var a = (home - d.p) * 2.2f - d.v * 1.7f
        finger[0]?.let { f -> val away = V(d.p.x - (f.x - size[0]/2)/u, d.p.y - (f.y - size[1]/2)/u, 0f)
          val r = away.len
          if (r < .65f && r > .001f) a += away * ((.65f - r) / r * 28f) }
        d.v += a * dt; d.p += d.v * dt; d.kick *= (1f - 2.5f*dt).coerceAtLeast(0f)
      }
      for (i in drones.indices) for (k in i+1 until drones.size) {
        val a = drones[i]; val b = drones[k]; val gap = b.p - a.p; val r = gap.len
        if (r < .52f && r > .001f) {
          val n = gap * (1f/r); val push = n * ((.52f - r) / 2f)
          a.p -= push; b.p += push
          val rel = b.v - a.v; val closing = rel.x*n.x + rel.y*n.y + rel.z*n.z
          if (closing < 0f) { val j = n * (closing * .92f); a.v += j; b.v -= j; a.kick = .5f; b.kick = -.5f }
        }
      }
      time += dt
    }
  }
  Canvas(modifier.clipToBounds().pointerInput(Unit) {
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent()
      finger[0] = if (e.type == PointerEventType.Exit) null else e.changes.firstOrNull { it.pressed || it.type == PointerType.Mouse }?.position } }
  }) {
    val t = time
    val u = min(this.size.width, this.size.height * 1.4f) / 2.3f
    size[0] = this.size.width; size[1] = this.size.height
    bounds[0] = this.size.width/2/u; bounds[1] = this.size.height/2/u; bounds[2] = u
    fun project(w: V): Offset { val s = 3f / (3f + w.z).coerceAtLeast(.5f); return Offset(center.x + w.x*u*s, center.y + w.y*u*s) }
    val light = V(-.4f, -.8f, -.45f)
    drones.sortedByDescending { it.p.z }.forEach { d ->
      val s = 3f / (3f + d.p.z).coerceAtLeast(.5f)
      drawOval(Color.Black.copy(alpha = .22f*s.coerceAtMost(1f)), Offset(center.x + d.p.x*u*s - .24f*u*s, this.size.height*.93f), Size(.48f*u*s, .06f*u*s))
      fun world(m: V) = m.yaw(d.i*1.2f + t*.12f + d.kick).roll(d.v.x*.22f + d.kick*.6f).pitch(.45f - d.v.y*.12f) + d.p
      airframe.map { f -> f.p.map(::world) to f.c }.sortedByDescending { (p, _) -> p.sumOf { it.z.toDouble() } }.forEach { (p, c) ->
        val a = p[1]-p[0]; val b = p[2]-p[0]; val n = V(a.y*b.z-a.z*b.y, a.z*b.x-a.x*b.z, a.x*b.y-a.y*b.x)
        val lit = .35f + .65f * abs((n.x*light.x + n.y*light.y + n.z*light.z) / (n.len * light.len).coerceAtLeast(1e-6f))
        val path = Path()
        (0..3).forEachIndexed { k, q -> val o = project(p[q]); if (k == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        path.close(); drawPath(path, lerp(Night, c, lit))
      }
      hubs.forEachIndexed { h, hub ->
        val disc = Path()
        for (k in 0..15) { val a = k * (PI/8).toFloat(); val o = project(world(hub + V(.13f*cos(a), 0f, .13f*sin(a)))); if (k == 0) disc.moveTo(o.x, o.y) else disc.lineTo(o.x, o.y) }
        disc.close(); drawPath(disc, Color.White.copy(alpha = .09f))
        val spin = t * 31f * (if (h % 2 == 0) 1 else -1) + h
        val tip = V(.13f*cos(spin), 0f, .13f*sin(spin))
        drawLine(Shell.copy(alpha = .75f), project(world(hub - tip)), project(world(hub + tip)), .012f*u*s, StrokeCap.Round)
        drawCircle(if (h < 2) Orange else Color(0xFF7CF2B0), .011f*u*s, project(world(hub + V(0f,.05f,0f))))
      }
    }
  }
}
