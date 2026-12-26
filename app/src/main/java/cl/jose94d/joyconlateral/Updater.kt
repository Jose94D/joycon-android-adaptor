package cl.jose94d.joyconlateral

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val LATEST = "https://api.github.com/repos/Jose94D/joycon-android-adaptor/releases/latest"

/** Una versión publicada: su número, la dirección del APK y el texto de sus notas. */
class Release(val version: String, val apk: String, val body: String)

/** Indica si [tag] ("v1.10") es más nueva que [current] ("1.9"). Compara número por número, no como texto. */
fun isNewer(tag: String, current: String): Boolean {
    fun parts(v: String) = v.trimStart('v', 'V').split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val a = parts(tag)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

/** La primera sección de las notas, sin las marcas de Markdown. Las demás, como "Instalar", se omiten. */
fun releaseNotes(body: String): String = body.lines().map { it.trim() }
    .dropWhile { it.isEmpty() || it.startsWith("#") }
    .takeWhile { !it.startsWith("#") }
    .joinToString("\n") { it.replace("**", "").replace("`", "").replace(Regex("^[-*] "), "• ") }
    .trim()

/**
 * Busca, descarga e instala la última versión publicada en GitHub.
 * Vive fuera de la pantalla para que girar el teléfono no corte la descarga.
 *
 * Android solo acepta la actualización si está firmada con la misma llave que la versión instalada.
 */
object Updater {
    enum class Step { Checking, UpToDate, Unpublished, CheckFailed, Available, Downloading, DownloadFailed, Ready }

    var step by mutableStateOf(Step.Checking)
        private set
    var release by mutableStateOf<Release?>(null)
        private set
    /** Avance de la descarga, de 0 a 1. */
    var progress by mutableFloatStateOf(0f)
        private set

    private val scope = MainScope()
    private var job: Job? = null

    fun installed(context: Context) = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""

    private fun file(context: Context) = File(context.cacheDir, "update/JoyconLateral.apk")

    /** Pregunta a GitHub si hay una versión nueva, salvo que ya haya una búsqueda, una descarga o un APK listo. */
    fun check(context: Context) {
        if (job?.isActive == true || step == Step.Ready) return
        val current = installed(context)
        step = Step.Checking
        job = scope.launch {
            step = withContext(Dispatchers.IO) { runCatching { latest(current) } }.fold(
                { release = it; if (it == null) Step.UpToDate else Step.Available },
                { if (it is FileNotFoundException) Step.Unpublished else Step.CheckFailed },
            )
        }
    }

    /** Descarga la versión nueva y abre el instalador. */
    fun download(context: Context) {
        val url = release?.apk ?: return
        if (job?.isActive == true) return
        val app = context.applicationContext
        progress = 0f
        step = Step.Downloading
        job = scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { save(url, file(app)) }.isSuccess }
            step = if (ok) Step.Ready else Step.DownloadFailed
            if (ok) install(app)
        }
    }

    /** Abre el instalador de Android. La primera vez, Android pide permitir instalar desde esta app. */
    fun install(context: Context) {
        val apk = file(context)
        if (!apk.exists()) { step = Step.Available; return } // Android pudo vaciar la caché
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    // CLEAR_TASK descarta un instalador anterior que haya quedado abierto a medias.
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        }
    }

    /** El último release si es más nuevo que [current]; null si no lo es. Lanza un error sin conexión o sin releases. */
    private fun latest(current: String): Release? {
        val c = open(LATEST)
        // GitHub también responde 404 si el repositorio es privado.
        if (c.responseCode == 404) throw FileNotFoundException(LATEST)
        val o = JSONObject(c.body().bufferedReader().use { it.readText() })
        val assets = o.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
        val tag = o.getString("tag_name")
        return if (isNewer(tag, current)) Release(tag.trimStart('v', 'V'), apk.getString("browser_download_url"), o.optString("body")) else null
    }

    private fun save(url: String, to: File) {
        val c = open(url)
        val total = c.contentLengthLong
        to.parentFile?.mkdirs()
        var done = 0L
        c.body().use { input ->
            to.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (total > 0) progress = done.toFloat() / total
                }
            }
        }
        check(total <= 0 || done == total) { "descarga incompleta" }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 20_000 }

    private fun HttpURLConnection.body() = if (responseCode in 200..299) inputStream else error("HTTP $responseCode")
}
