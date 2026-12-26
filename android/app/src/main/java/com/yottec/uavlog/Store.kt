package com.yottec.uavlog
import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chaquo.python.Python
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*
import org.json.JSONObject

class Listener(private val onProgress: (Float) -> Unit) {
  @Volatile var stop = false
  fun progress(f: Double) = onProgress(f.toFloat())
  fun cancelled() = stop
}
data class Flight(val dir: File, val name: String, val summary: String, val counts: String)

class Store(app: Application) : AndroidViewModel(app) {
  private val root = File(app.filesDir, "flights").apply { mkdirs() }
  var flights by mutableStateOf(listOf<Flight>()); private set
  var open by mutableStateOf<JSONObject?>(null)
  var status by mutableStateOf(""); private set
  var progress by mutableStateOf<Float?>(null); private set
  var from by mutableStateOf(0f); var to by mutableStateOf(1f); var end = 1f
  var cursor by mutableStateOf<Float?>(null)
  var tab by mutableStateOf(0)
  var openDir: File? = null
  var panMode by mutableStateOf(false)
  var fullWin by mutableStateOf<Pair<Float, Float>?>(null)
  var fullData by mutableStateOf<Map<String, List<Triple<String, FloatArray, FloatArray>>>>(emptyMap())
  var fullBusy by mutableStateOf(false)
  var screen by mutableStateOf("home")
  var detail by mutableStateOf<JSONObject?>(null)
  var focus by mutableStateOf<List<String>>(emptyList())
  var selected by mutableStateOf<Set<String>?>(null)
  private var listener: Listener? = null
  init { File(root, "incoming").deleteRecursively(); refresh() }
  private fun refresh() {
    flights = root.listFiles().orEmpty().filter { File(it, "meta.txt").exists() }
      .sortedByDescending { it.lastModified() }
      .mapNotNull { val l = File(it, "meta.txt").readLines()
        l.firstOrNull()?.let { n -> Flight(it, n, l.getOrElse(1) { "" }, l.getOrElse(2) { "" }) } }
  }
  fun exportPdf(uri: Uri) {
    val d = openDir ?: return
    viewModelScope.launch {
      status = try {
        withContext(Dispatchers.IO) {
          val out = File(getApplication<Application>().cacheDir, "report.pdf")
          Python.getInstance().getModule("uavlog.report").callAttr("from_bundle_file", File(d, "result.json").path, out.path)
          getApplication<Application>().contentResolver.openOutputStream(uri)!!.use { o -> out.inputStream().use { it.copyTo(o) } }
          out.delete()
        }
        "Report exported"
      } catch (e: Throwable) { "Report failed: ${e.message}" }
    }
  }
  private fun countsOf(j: JSONObject): String {
    val c = j.getJSONObject("report").optJSONObject("engineering_summary")?.optJSONObject("counts") ?: return ""
    return "critical ${c.optInt("critical")}, high ${c.optInt("high")}, medium ${c.optInt("medium")}, low ${c.optInt("low")}"
  }
  fun deleteAll() { if (progress != null) return; root.listFiles().orEmpty().forEach { it.deleteRecursively() }; open = null; refresh() }
  /** Re-reads the ORIGINAL log at full sample rate for the visible window (max 120 s) for the selected graphs. */
  fun loadFull(groups: Set<String>) {
    val d = openDir ?: return; val t0 = open?.getDouble("t0_s") ?: return; val a = from; val b = to
    if (b - a > 120f) { status = "Zoom in to 120 s or less, then load full-rate data"; return }
    fullBusy = true; status = "Loading full-rate data..."
    viewModelScope.launch {
      try {
        val m = withContext(Dispatchers.IO) {
          val py = Python.getInstance().getModule("uavlog.app_api"); val out = HashMap<String, List<Triple<String, FloatArray, FloatArray>>>()
          for (g in groups) {
            val o = JSONObject(py.callAttr("full_series", File(d, "log.bin").path, g, t0, a.toDouble(), b.toDouble()).toString())
            out[g] = o.keys().asSequence().map { k -> val sr = o.getJSONObject(k); val t = sr.getJSONArray("t"); val v = sr.getJSONArray("v")
              Triple(k, FloatArray(t.length()) { t.getDouble(it).toFloat() }, FloatArray(v.length()) { v.getDouble(it).toFloat() }) }.toList()
          }
          out
        }
        fullData = m; fullWin = Pair(a, b); status = "Full-rate data loaded for %.1f-%.1f s".format(a, b)
      } catch (e: Throwable) { status = "Full-rate load failed: ${e.message}" } finally { fullBusy = false }
    }
  }
  fun cancel() { listener?.stop = true }
  fun delete(f: Flight) { f.dir.deleteRecursively(); refresh() }
  fun show(f: Flight, tab: Int = 0) = viewModelScope.launch {
    try { val j = withContext(Dispatchers.IO) { JSONObject(File(f.dir, "result.json").readText()) }; openDir = f.dir; present(j); this@Store.tab = tab }
    catch (e: Exception) { status = "Could not open: ${e.message}" }
  }
  private fun present(j: JSONObject) {
    var max = 1.0
    val ch = j.getJSONObject("channels")
    for (g in ch.keys()) { val a = ch.getJSONArray(g); for (i in 0 until a.length()) {
      val t = a.getJSONObject(i).getJSONArray("t"); max = maxOf(max, t.getDouble(t.length() - 1)) } }
    end = max.toFloat(); from = 0f; to = end; cursor = null; tab = 0; detail = null; focus = emptyList(); fullData = emptyMap(); fullWin = null; selected = null; open = j
  }
  fun importLog(uri: Uri) {
    if (progress != null) return
    val l = Listener { progress = it }; listener = l; progress = 0f
    viewModelScope.launch {
      val tmp = File(root, "incoming")
      try {
        val json = withContext(Dispatchers.IO) {
          val cr = getApplication<Application>().contentResolver
          var name = "log.bin"; var size = 0L
          cr.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) {
            name = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            size = c.getLong(c.getColumnIndexOrThrow(OpenableColumns.SIZE)) } }
          require(name.endsWith(".bin", true)) { "Not a .bin file" }
          require(size <= 0 || root.usableSpace > size * 2) { "Not enough free storage" }
          tmp.deleteRecursively(); tmp.mkdirs()
          val log = File(tmp, "log.bin"); val sha = MessageDigest.getInstance("SHA-256")
          status = "Copying $name (${size / 1024} KB)"
          cr.openInputStream(uri)!!.use { i -> log.outputStream().use { o ->
            val buf = ByteArray(1 shl 16); var done = 0L
            while (true) {
              if (l.stop) throw CancellationException()
              val n = i.read(buf); if (n < 0) break
              o.write(buf, 0, n); sha.update(buf, 0, n); done += n
              if (size > 0) progress = done.toFloat() / size
            } } }
          require(log.inputStream().use { it.read() == 0xA3 && it.read() == 0x95 }) { "Not a DataFlash log" }
          status = "Decoding $name"; progress = 0f
          val text = Python.getInstance().getModule("uavlog.app_api").callAttr("build", log.path, l).toString()
          val j = JSONObject(text); val fw = j.getJSONObject("report").getJSONObject("firmware")
          File(tmp, "result.json").writeText(text)
          File(tmp, "meta.txt").writeText("$name\n${if (fw.isNull("vehicle")) "Unknown vehicle" else fw.getString("vehicle")} ${if (fw.isNull("version")) "" else fw.getString("version")}")
          File(tmp, "meta.txt").appendText("\n" + countsOf(j))
          val dest = File(root, sha.digest().joinToString("") { "%02x".format(it) })
          if (dest.exists()) {  // keep the earlier analysis instead of overwriting it
            val old = File(dest, "result.json")
            if (old.exists()) old.renameTo(File(dest, "result.${old.lastModified()}.json"))
            for (n in listOf("result.json", "meta.txt")) check(File(tmp, n).renameTo(File(dest, n))) { "Could not save" }
            tmp.deleteRecursively()
          } else check(tmp.renameTo(dest)) { "Could not save" }
          openDir = dest
          j
        }
        status = ""; refresh(); present(json)
      } catch (e: Throwable) {
        status = if (l.stop) "Cancelled" else "Import failed: ${e.message}"
      } finally { tmp.deleteRecursively(); progress = null }
    }
  }
}
