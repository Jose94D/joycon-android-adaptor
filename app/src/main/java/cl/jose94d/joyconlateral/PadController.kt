package cl.jose94d.joyconlateral

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.muntashirakon.adb.AdbPairingRequiredException
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.concurrent.thread

private const val MAX_RAW_EVENTS = 8

enum class Phase { STOPPED, STARTING, ACTIVE }

/** Estado de la app. Vive en el proceso, así que sobrevive a los giros de pantalla. Usar desde el hilo principal. */
object PadController {
    var phase by mutableStateOf(Phase.STOPPED)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    /** Con el mando activo, qué Joy-Con falta por conectar. */
    var missing by mutableStateOf<String?>(null)
        private set
    var paired by mutableStateOf(false)
        private set
    var mode by mutableStateOf(Mode.LATERAL)
        private set
    var pad by mutableStateOf(PadState())
        private set
    val connected = mutableStateListOf<PadMessage.Connected>()
    val rawEvents = mutableStateListOf<PadMessage.Raw>()

    /** Teclas por juego, según el paquete. */
    var profiles by mutableStateOf(emptyMap<String, KeyProfile>())
        private set

    /** Paquete que está en pantalla, según el servicio. */
    var game: String? = null
        private set
    /** Mostrar el botón flotante al salir de la app. */
    var overlay by mutableStateOf(false)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var launching = false
    private var visible = false
    private var link: Link? = null
    @Volatile private var watch = Watch.LIVE

    /** El socket cambia en cada reintento; [closed] evita que un intento abandonado llegue a conectarse. */
    private class Link {
        @Volatile var socket = Socket()
        @Volatile var closed = false

        fun close() {
            closed = true
            socket.close()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("pad", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val prefs = prefs(context)
        paired = prefs.getBoolean("paired", false)
        overlay = prefs.getBoolean("overlay", false)
        profiles = decodeProfiles(prefs.getString("profiles", "")!!)
        if (phase == Phase.STOPPED) mode = Mode.entries[prefs.getInt("mode", 0)]
    }

    fun setPaired(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean("paired", value) }
        main.post { paired = value }
    }

    fun selectMode(context: Context, value: Mode) {
        mode = value
        message = null
        prefs(context).edit { putInt("mode", value.ordinal) }
    }

    /** Con [profile] null, el juego vuelve a usar solo el mando. */
    fun setProfile(context: Context, game: String, profile: KeyProfile?) {
        profiles = if (profile == null) profiles - game else profiles + (game to profile)
        prefs(context).edit { putString("profiles", profiles.encode()) }
        sendSettings()
    }

    fun setOverlay(context: Context, value: Boolean) {
        overlay = value
        prefs(context).edit { putBoolean("overlay", value) }
    }

    fun watch(level: Watch) {
        watch = level
        if (level == Watch.EDITING) pad = PadState()
        sendSettings()
    }

    private fun sendSettings() {
        val current = link ?: return
        thread {
            try {
                sendSettings(current)
            } catch (e: IOException) {
                Log.w("PadController", "No llegaron los ajustes; se envían al reconectar", e)
            }
        }
    }

    /** Lee los valores dentro del bloqueo: si hay dos envíos seguidos, el último lleva siempre lo más reciente. */
    private fun sendSettings(link: Link) = synchronized(link) {
        val command = ByteArrayOutputStream()
        DataOutputStream(command).apply {
            writeByte(COMMAND_PROFILES)
            writeUTF(profiles.encode())
            writeByte(COMMAND_WATCH)
            writeByte(watch.ordinal)
        }
        link.socket.getOutputStream().write(command.toByteArray())
    }

    fun start(context: Context) {
        val app = context.applicationContext
        val mode = mode
        phase = Phase.STARTING
        message = null
        launching = true
        thread(name = "adb-start") {
            val error = try {
                val port = ServerSocket(0).use { it.localPort }
                val token = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
                AdbStarter(app).use { it.launch(port, token, mode) }
                prefs(app).edit { putInt("port", port).putString("token", token) }
                null
            } catch (e: AdbPairingRequiredException) {
                Log.w("PadController", "Sin vincular", e)
                setPaired(app, false)
                "Hay que vincular el teléfono otra vez. Sigue las instrucciones."
            } catch (e: Exception) { // La biblioteca ADB lanza excepciones de muchos tipos.
                Log.w("PadController", "Falló el arranque", e)
                (e as? IOException)?.message ?: "No pude conectar con el teléfono. Inténtalo otra vez."
            }
            main.post {
                launching = false
                if (error != null) stopped(app, error) else attach(app)
            }
        }
    }

    fun stop(context: Context) {
        val socket = link?.socket
        stopped(context, null)
        thread {
            try {
                socket?.use { it.getOutputStream().write(COMMAND_STOP) }
            } catch (e: IOException) {
                Log.w("PadController", "El servicio ya estaba cerrado", e)
            }
        }
    }

    fun onStart(context: Context) {
        visible = true
        load(context)
        GameOverlay.hide(context.applicationContext)
        watch(Watch.LIVE)
        attach(context.applicationContext)
    }

    /**
     * Suelta la conexión: sin leerla, el servicio se bloquearía al llenarse. El mando sigue activo.
     * Con el botón flotante se mantiene, pero pidiendo al servicio que casi no envíe nada.
     */
    fun onStop(context: Context) {
        visible = false
        if (phase != Phase.STOPPED && usesOverlay(context)) {
            watch(Watch.QUIET)
            GameOverlay.show(context.applicationContext)
            return
        }
        val current = link ?: return
        link = null
        thread { current.close() }
    }

    private fun usesOverlay(context: Context) = overlay && GameOverlay.allowed(context)

    private fun attach(app: Context) {
        val port = prefs(app).getInt("port", 0)
        val token = prefs(app).getString("token", null)
        if (!visible && !usesOverlay(app)) return
        if (launching || link != null || port == 0 || token == null) return
        val current = Link()
        link = current
        val attempts = if (phase == Phase.STARTING) 150 else 1 // unos 30 s
        thread(name = "pad-link") {
            var reason = "El mando se detuvo."
            try {
                connect(current, port, attempts)
                DataOutputStream(current.socket.getOutputStream()).writeUTF(token)
                sendSettings(current)
                post(current) {
                    connected.clear()
                    rawEvents.clear()
                }
                val input = DataInputStream(current.socket.getInputStream().buffered())
                while (true) {
                    val message = input.readMessage()
                    if (message is PadMessage.Stopped) {
                        reason = message.reason
                        break
                    }
                    post(current) { receive(message) }
                }
            } catch (e: IOException) {
                Log.i("PadController", "Conexión cerrada: ${e.message}")
            }
            current.socket.close()
            post(current) { stopped(app, if (phase == Phase.STOPPED) null else reason) }
        }
    }

    /** app_process tarda en arrancar: reintenta hasta que el servicio escuche. */
    private fun connect(link: Link, port: Int, attempts: Int) {
        repeat(attempts) { attempt ->
            if (link.closed) throw IOException("cancelada")
            try {
                link.socket.connect(InetSocketAddress(InetAddress.getByName(LOCALHOST), port), 1000)
                return
            } catch (e: IOException) {
                link.socket.close()
                if (attempt == attempts - 1) throw e
            }
            Thread.sleep(200)
            link.socket = Socket()
        }
    }

    /** Ignora lo que llegue de una conexión que ya no es la actual. */
    private fun post(source: Link, block: () -> Unit) = main.post { if (link === source) block() }

    private fun receive(message: PadMessage) {
        when (message) {
            is PadMessage.Status -> {
                phase = Phase.ACTIVE
                mode = message.mode
                missing = message.missing
                connected.clear()
            }
            is PadMessage.Connected -> connected += message
            is PadMessage.State -> pad = message.pad
            is PadMessage.Raw -> {
                rawEvents.add(0, message)
                if (rawEvents.size > MAX_RAW_EVENTS) rawEvents.removeAt(MAX_RAW_EVENTS)
            }
            is PadMessage.Game -> game = message.id
            is PadMessage.Stopped -> Unit
        }
    }

    /** Vuelve a la posición neutra para que ningún botón quede pulsado. */
    private fun stopped(context: Context, reason: String?) {
        phase = Phase.STOPPED
        GameOverlay.hide(context.applicationContext)
        message = reason
        missing = null
        link = null
        pad = PadState()
        connected.clear()
        rawEvents.clear()
        prefs(context).edit { remove("port").remove("token") }
    }
}
