package com.yottec.uavlog
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import kotlin.math.*
import kotlin.random.Random

private class V(val x: Float, val y: Float, val z: Float) {
  operator fun plus(o: V) = V(x+o.x, y+o.y, z+o.z)
  operator fun minus(o: V) = V(x-o.x, y-o.y, z-o.z)
  operator fun times(k: Float) = V(x*k, y*k, z*k)
  val len get() = sqrt(x*x+y*y+z*z)
  fun yaw(a: Float) = V(x*cos(a)+z*sin(a), y, -x*sin(a)+z*cos(a))
  fun pitch(a: Float) = V(x, y*cos(a)-z*sin(a), y*sin(a)+z*cos(a))
  fun roll(a: Float) = V(x*cos(a)-y*sin(a), x*sin(a)+y*cos(a), z)
}
private class Kind(val shell: Long, val accent: Long, val blades: Int, val arm: Float, val w: Float, val l: Float, val h: Float, val guard: Boolean = false)
private val kinds = listOf(Kind(0xFFF2F4F7,0xFFFF6B2C,2,.27f,.09f,.13f,.05f), Kind(0xFF2E3440,0xFF39D0FF,3,.25f,.10f,.10f,.045f),
  Kind(0xFFFFC53D,0xFF20242C,2,.29f,.075f,.15f,.04f), Kind(0xFFE5484D,0xFFF2F4F7,3,.23f,.085f,.11f,.055f, true),
  Kind(0xFF8FA3BF,0xFF7CF2B0,2,.31f,.11f,.12f,.035f), Kind(0xFF3E63DD,0xFFFFC53D,4,.24f,.09f,.12f,.05f),
  Kind(0xFFF2F4F7,0xFF3E63DD,3,.26f,.07f,.14f,.045f, true), Kind(0xFF46A758,0xFFF2F4F7,2,.26f,.095f,.095f,.06f),
  Kind(0xFF9B6BDF,0xFF20242C,4,.28f,.08f,.13f,.04f))
private class Drone(val i: Int, var p: V) { var v = V(0f,0f,0f); var down = 0f; var safe = 2.5f; var spark = 0f; var at = Offset.Zero }
private class Spark(var p: V, var v: V, val life: Float, val w: Float) { var age = 0f }
private fun MutableList<Spark>.burst(at: V, n: Int) = repeat(n) {
  if (size < 450) { val a = Random.nextFloat()*6.283f; val s = .3f + Random.nextFloat()*Random.nextFloat()*2.4f
    add(Spark(at, V(cos(a)*s, sin(a)*s - .55f, (Random.nextFloat() - .5f)*s), .25f + Random.nextFloat()*.8f, .003f + Random.nextFloat()*.007f)) }
}
private fun shell(k: Kind): List<List<V>> {
  val rings = listOf(.5f to k.h, 1f to .01f, .85f to -k.h*.7f, .4f to -k.h).map { (r, y) -> (0 until 10).map { val a = (it*PI/5).toFloat(); V(k.w*r*cos(a), y, k.l*r*sin(a)) } }
  return (0 until 3).flatMap { n -> (0 until 10).map { listOf(rings[n][it], rings[n][(it+1)%10], rings[n+1][(it+1)%10], rings[n+1][it]) } } + listOf(rings[3])
}

/** 3D scene: a collision knocks one drone to the ground; tapping a crashed drone throws sparks. */
@Composable fun Hangar(modifier: Modifier, count: Int = 8) {
  val drones = remember { List(count) { Drone(it, V((it - count/2)*1.2f, if (it % 2 == 0) -3f else 3f, 3f + it % 3)) } }
  val bodies = remember { kinds.map(::shell) }
  val scene = remember { floatArrayOf(1f, 1f, 1f, 1f) }   // half width, half height, unit, floor
  val finger = remember { arrayOfNulls<Offset>(1) }
  val sparks = remember { mutableListOf<Spark>() }
  var time by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    var last = withFrameNanos { it }
    while (true) withFrameNanos { now ->
      val dt = ((now - last) / 1e9f).coerceAtMost(.033f); last = now
      val (hx, hy, u, floor) = scene
      drones.forEach { d ->
        d.safe -= dt; d.spark -= dt
        if (d.down > 0f) {
          d.down -= dt; d.v = V(d.v.x*(1f - 2f*dt), d.v.y + 3f*dt, d.v.z*(1f - 2f*dt)); d.p += d.v*dt
          if (d.p.y > floor) { d.p = V(d.p.x, floor, d.p.z); d.v = V(d.v.x*.8f, -d.v.y*.25f, d.v.z*.8f) }
          if (d.down <= 0f) d.safe = 3f
        } else {
          val home = V(hx*.75f*sin(time*(.27f+d.i*.037f) + d.i*2.1f), hy*(-.1f + .55f*sin(time*(.34f+d.i*.029f) + d.i*1.3f)), .3f*sin(time*.4f + d.i))
          var a = (home - d.p)*2.2f - d.v*1.7f
          finger[0]?.let { f -> val away = V(d.p.x - (f.x/u - hx), d.p.y - (f.y/u - hy), 0f); val r = away.len
            if (r < .55f && r > .001f) a += away*((.55f - r)/r*26f) }
          d.v += a*dt; d.p += d.v*dt
        }
      }
      for (i in drones.indices) for (n in i+1 until drones.size) {
        val a = drones[i]; val b = drones[n]; val gap = b.p - a.p; val r = gap.len
        if (a.down <= 0f && b.down <= 0f && r < .4f && r > .001f) {
          val push = gap*((.4f - r)/r/2f); a.p -= push; b.p += push
          val dir = gap*(1f/r); a.v -= dir*.7f; b.v += dir*.7f
          if (a.safe <= 0f && b.safe <= 0f && drones.count { it.down > 0f } < 3) { val hit = if ((time*10).toInt() % 2 == 0) a else b; hit.down = 14f; a.safe = 2f; b.safe = 2f }
        }
      }
      drones.forEach { if (it.spark > .5f && Random.nextFloat() < .28f) sparks.burst(it.p, 3 + Random.nextInt(12)) }   // irregular crackle
      sparks.forEach { q -> q.age += dt; q.v = V(q.v.x*(1f - 1.8f*dt), q.v.y*(1f - 1.8f*dt) + 3.2f*dt, q.v.z*(1f - 1.8f*dt)); q.p += q.v*dt
        if (q.p.y > floor + .13f && q.v.y > 0f) { q.p = V(q.p.x, floor + .13f, q.p.z); q.v = V(q.v.x*.6f, -q.v.y*.4f, q.v.z*.6f) } }
      sparks.removeAll { it.age >= it.life }
      time += dt
    }
  }
  Canvas(modifier.clipToBounds().pointerInput(Unit) {
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent()
      val at = e.changes.firstOrNull { it.pressed || it.type == PointerType.Mouse }?.position
      finger[0] = if (e.type == PointerEventType.Exit) null else at
      if (e.type == PointerEventType.Press && at != null) drones.filter { it.down > 0f && (it.at - at).getDistance() < scene[2]*.35f }.forEach { it.spark = 1.2f; sparks.burst(it.p, 70) } } }
  }) {
    val t = time
    val u = min(size.width, size.height*1.4f)/2.3f
    scene[0] = size.width/2/u; scene[1] = size.height/2/u; scene[2] = u; scene[3] = scene[1]*.62f
    fun project(w: V): Offset { val s = 3f/(3f + w.z).coerceAtLeast(.5f); return Offset(center.x + w.x*u*s, center.y + w.y*u*s) }
    fun poly(pts: List<Offset>, c: Color) { val path = Path(); pts.forEachIndexed { n, o -> if (n == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }; path.close(); drawPath(path, c) }
    drones.sortedByDescending { it.p.z }.forEach { d ->
      val k = kinds[d.i % kinds.size]; val body = Color(k.shell); val accent = Color(k.accent); val down = d.down > 0f
      val s = 3f/(3f + d.p.z).coerceAtLeast(.5f); val px = u*s
      fun world(m: V) = m.yaw(d.i*1.3f + if (down) 0f else t*.1f).roll(if (down) .45f else d.v.x*.2f).pitch(.5f) + d.p
      fun at(m: V) = project(world(m))
      d.at = project(d.p)
      drawOval(Color.Black.copy(alpha = .25f), Offset(d.at.x - .22f*px, center.y + (scene[3] + .14f)*px), Size(.44f*px, .06f*px))
      fun arm(n: Int) {
        val a = (PI/4 + n*PI/2).toFloat(); val hub = V(k.arm*cos(a), -.02f, k.arm*sin(a)); val top = hub + V(0f, -.045f, 0f)
        drawLine(Color(0xFF59647A), at(V(0f,0f,0f)), at(hub), .032f*px, StrokeCap.Round)
        drawLine(Color(0xFF242A36), at(hub + V(0f,.015f,0f)), at(top), .05f*px, StrokeCap.Round)
        fun ring(r: Float) = (0 until 20).map { val q = (it*PI/10).toFloat(); at(top + V(r*cos(q), 0f, r*sin(q))) }
        poly(ring(.15f), Color.White.copy(alpha = if (down) 0f else .07f))
        val spin = if (down) n*1f else t*27f*(if (n % 2 == 0) 1 else -1) + n
        repeat(k.blades) { b -> val q = spin + (b*2*PI/k.blades).toFloat()
          poly(listOf(0f to 0f, .04f to -.3f, .09f to -.2f, .15f to 0f, .09f to .14f).map { (r, w) -> at(top + V(r*cos(q + w), 0f, r*sin(q + w))) }, body.copy(alpha = .9f)) }
        if (k.guard) ring(.17f).let { g -> for (m in g.indices) drawLine(accent, g[m], g[(m+1) % g.size], .012f*px) }
        drawCircle(accent, .018f*px, at(top))
      }
      val order = (0..3).map { it to world(V(k.arm*cos((PI/4 + it*PI/2).toFloat()), 0f, k.arm*sin((PI/4 + it*PI/2).toFloat()))).z }.sortedByDescending { it.second }
      order.filter { it.second > d.p.z }.forEach { arm(it.first) }
      listOf(-1f, 1f).forEach { x -> drawLine(Color(0xFF59647A), at(V(x*k.w*.6f,.02f,0f)), at(V(x*k.w,.12f,0f)), .014f*px, StrokeCap.Round) }
      bodies[d.i % kinds.size].map { f -> f.map(::world) }.sortedByDescending { f -> f.sumOf { it.z.toDouble() }/f.size }.forEach { f ->
        val a = f[1]-f[0]; val b = f[2]-f[0]; val n = V(a.y*b.z-a.z*b.y, a.z*b.x-a.x*b.z, a.x*b.y-a.y*b.x)
        val lit = .45f + .55f*abs((-.4f*n.x - .8f*n.y - .45f*n.z)/n.len.coerceAtLeast(1e-6f))
        poly(f.map(::project), lerp(Night, body, lit.coerceAtMost(1f))) }
      drawLine(accent, at(V(0f,-k.h - .004f,-k.l*.3f)), at(V(0f,-k.h - .004f,k.l*.3f)), .022f*px, StrokeCap.Round)
      val cam = at(V(0f, k.h + .02f, -k.l*.8f)); drawCircle(Color(0xFF242A36), .033f*px, cam); drawCircle(Color(0xFF39D0FF), .012f*px, cam)
      order.filter { it.second <= d.p.z }.forEach { arm(it.first) }
    }
    drones.filter { it.spark > .5f }.forEach { d -> val o = project(d.p); val r = u*(.1f + Random.nextFloat()*.12f)
      drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .8f), Color(0x66FFB347), Color.Transparent), o, r), r, o, blendMode = BlendMode.Plus) }
    sparks.forEach { q ->
      val left = 1f - q.age/q.life
      val hot = if (left > .65f) lerp(Color(0xFFFFD45A), Color.White, (left - .65f)/.35f) else lerp(Color(0xFFC2320A), Color(0xFFFFD45A), left/.65f)
      val head = project(q.p); val tail = project(q.p - q.v*(.05f*left + .012f))
      drawLine(Color(0xFFFF7A18).copy(alpha = .28f*left), tail, head, q.w*u*3.5f, StrokeCap.Round, blendMode = BlendMode.Plus)
      drawLine(Brush.linearGradient(listOf(Color.Transparent, hot), tail, head), tail, head, q.w*u*(.5f + left), StrokeCap.Round, blendMode = BlendMode.Plus)
    }
  }
}
