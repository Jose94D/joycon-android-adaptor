@file:JvmName("PadServerMain")

package cl.jose94d.joyconlateral

import android.os.Process
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** Punto de entrada que [AdbStarter] lanza con app_process: puerto, token y modo. */
fun main(args: Array<String>) {
    val (port, token, mode) = args
    PadServer(ServerSocket(port.toInt(), 4, InetAddress.getByName(LOCALHOST)), token, Mode.valueOf(mode)).run()
}

const val LOCALHOST = "127.0.0.1"
private const val CAMERA_STEP_MS = 10L
private const val IDLE_LIMIT_NS = 10 * 60 * 1_000_000_000L

/**
 * Corre con uid shell en su propio proceso, que sigue vivo aunque Android cierre la app.
 * Toda parada termina el proceso: así el kernel libera los Joy-Con y retira el mando virtual.
 * El mando sigue activo aunque los Joy-Con se apaguen: muchos juegos solo escuchan al primer control que se conectó,
 * así que debe existir antes que los Joy-Con originales, que Android no permite ocultar.
 */
private class PadServer(private val server: ServerSocket, private val token: String, private val mode: Mode) {
    private class Source(val device: JoyconDevice, val stream: EventStream, val mapper: JoyconMapper)
    private class Client(val socket: Socket) {
        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
    }

    private val lock = Any()
    private val firstClient = CountDownLatch(1)
    private var client: Client? = null
    private var sources = emptyList<Source>()
    private var pad: UhidDevice? = null
    private var keyboard: UhidDevice? = null
    private var profiles = emptyMap<String, KeyProfile>()
    private var profile = KeyProfile()
    private var game: String? = null
    private var watch = Watch.LIVE
    private var injector: TouchInjector? = null
    private val touch = TouchTracker { action ->
        (injector ?: TouchInjector().also { injector = it }).send(action)
    }
    private var lastOutput = PadState() to emptySet<Int>()
    private var lastState = PadState()
    private var scanned = false

    fun run() {
        thread(name = "accept") { while (true) accept(server.accept()) }
        thread(name = "profiles") { while (true) followGame() }
        thread(name = "camera") { while (true) moveCamera() }
        // Da tiempo a la app para conectarse y poder mostrar los errores de arranque.
        firstClient.await(10, TimeUnit.SECONDS)
        try {
            keepConnected()
        } catch (e: IOException) {
            stop("No pude iniciar el mando: ${e.message}")
        }
    }

    /** Cualquier app puede abrir un puerto local: solo se atiende a quien conoce el token. */
    private fun accept(socket: Socket) {
        val input = try {
            socket.soTimeout = 2000
            DataInputStream(socket.getInputStream()).also {
                if (!MessageDigest.isEqual(it.readUTF().toByteArray(), token.toByteArray())) throw IOException("token")
                socket.soTimeout = 0
                socket.tcpNoDelay = true
            }
        } catch (_: IOException) {
            socket.close()
            return
        }
        synchronized(lock) {
            client?.socket?.close()
            client = Client(socket)
            watch = Watch.LIVE
            game?.let { send(PadMessage.Game(it)) }
            if (scanned) sendDevices()
            send(PadMessage.State(lastState), flush = true)
        }
        firstClient.countDown()
        thread(name = "commands") {
            try {
                while (true) when (input.read()) {
                    COMMAND_STOP -> exit()
                    COMMAND_PROFILES -> useProfiles(decodeProfiles(input.readUTF()))
                    COMMAND_WATCH -> {
                        val level = Watch.entries.getOrNull(input.read()) ?: break
                        synchronized(lock) {
                            watch = level
                            sendOutput()
                        }
                    }
                    else -> break
                }
            } catch (_: IOException) {
                // La app se desconectó; el mando sigue funcionando.
            }
            synchronized(lock) {
                if (client?.socket === socket) {
                    client = null
                    watch = Watch.QUIET // Si la app se cierra mientras se edita, el mando vuelve al juego.
                    sendOutput()
                }
            }
            socket.close()
        }
    }

    private fun useProfiles(received: Map<String, KeyProfile>): Unit = synchronized(lock) {
        profiles = received
        val needed = received.values.any { it.usesKeys }
        if (!needed) {
            keyboard?.close()
            keyboard = null
        } else if (keyboard == null) {
            try {
                // Se crea ya, no al abrir el juego: un teclado nuevo puede reiniciar la pantalla de algunos.
                keyboard = virtualKeyboard()
            } catch (e: IOException) {
                stop("No pude crear las teclas: ${e.message}")
            }
        }
    }

    /** Aplica el perfil del juego que está en pantalla. */
    private fun followGame() {
        Thread.sleep(1000)
        val current = foregroundApp()
        synchronized(lock) {
            if (current != game) {
                game = current
                if (current != null) send(PadMessage.Game(current), flush = true)
            }
            profile = profiles[current] ?: KeyProfile()
            sendOutput()
        }
    }

    /** Un stick quieto no genera eventos, pero la cámara debe seguir girando. */
    private fun moveCamera() {
        val moving = synchronized(lock) {
            val camera = watch != Watch.EDITING && profile.touch.values.any { it.camera }
            if (camera) sendTouch(CAMERA_STEP_MS / 1000f)
            camera && touch.active
        }
        Thread.sleep(if (moving) CAMERA_STEP_MS else 50)
    }

    private fun keepConnected() {
        synchronized(lock) { pad = virtualPad() }
        var lastUse = System.nanoTime()
        var failures = 0
        while (true) {
            val current = synchronized(lock) { sources.map { it.device.side } }
            if (current.isNotEmpty()) lastUse = System.nanoTime()
            if (System.nanoTime() - lastUse > IDLE_LIMIT_NS) return stop("Se detuvo tras 10 minutos sin Joy-Con.")
            if (!scanned || missingJoycons(current, mode) != null) {
                try {
                    val found = joyconsToAdd(findJoycons(), current, mode)
                    // Uno a uno: si falla el segundo, el primero ya está en uso y no queda bloqueado sin leerse.
                    found.forEach(::use)
                    if (found.isNotEmpty() || !scanned) synchronized(lock) {
                        scanned = true
                        // Sin el driver de Nintendo no hay mapeo: solo se muestran los eventos.
                        if (sources.any { !it.device.nintendoDriver }) {
                            pad?.close()
                            pad = null
                        }
                        sendDevices()
                    }
                    failures = 0
                } catch (e: IOException) { // Puede fallar mientras el Joy-Con termina de conectarse.
                    if (++failures == 3) throw e
                }
            }
            Thread.sleep(1000)
        }
    }

    private fun use(device: JoyconDevice) {
        val stream = EventStream(device.path, Process.is64Bit())
        try {
            if (device.nintendoDriver) stream.grab()
        } catch (e: IOException) {
            stream.close()
            throw e
        }
        val source = Source(device, stream, JoyconMapper(device.side, mode, device.axisMin, device.axisMax))
        synchronized(lock) { sources = sources + source }
        thread(name = device.path) { read(source) }
    }

    private fun read(source: Source) {
        try {
            source.stream.forEach { type, code, value ->
                synchronized(lock) {
                    source.mapper.onEvent(type, code, value)
                    if (type == EV_SYN) sendState()
                    else if (watch != Watch.QUIET) send(PadMessage.Raw(source.device.side, type, code, value))
                }
            }
        } catch (_: IOException) {
            // Se desconectó: keepConnected lo vuelve a buscar.
        }
        source.stream.close()
        synchronized(lock) {
            sources = sources - source
            sendState() // Suelta lo que tuviera pulsado.
            sendDevices()
        }
    }

    private fun sendDevices() {
        send(PadMessage.Status(mode, missingJoycons(sources.map { it.device.side }, mode)))
        sources.forEach { send(it.connected()) }
        send(PadMessage.State(lastState), flush = true)
    }

    private fun sendState() {
        val state = merge(sources.map { it.mapper.state })
        if (state == lastState) return
        lastState = state
        if (pad == null) return
        sendOutput()
        if (watch != Watch.QUIET) send(PadMessage.State(state), flush = true)
    }

    private fun sendOutput() {
        sendTouch(0f)
        val output = if (watch == Watch.EDITING) PadState() to emptySet() else profile.split(lastState)
        if (output == lastOutput) return
        if (output.first != lastOutput.first) pad?.send(output.first.toReport())
        if (output.second != lastOutput.second) keyboard?.send(output.second.toKeyboardReport())
        lastOutput = output
    }

    private fun sendTouch(seconds: Float) {
        try {
            touch.update(if (watch == Watch.EDITING) emptyMap() else profile.touch, lastState, seconds)
        } catch (e: IOException) {
            stop(e.message!!)
        } catch (e: ReflectiveOperationException) {
            stop("Este Android no permite simular toques.")
        }
    }

    private fun Source.connected() = PadMessage.Connected(device.name, device.side, mode, device.nintendoDriver)

    private fun send(message: PadMessage, flush: Boolean = false) {
        try {
            client?.output?.writeMessage(message)
            if (flush) client?.output?.flush()
        } catch (_: IOException) {
            client = null
        }
    }

    private fun stop(reason: String): Unit = synchronized(lock) {
        send(PadMessage.Stopped(reason), flush = true)
        exit()
    }

    /** Levanta antes los dedos: si no, Android los daría por apoyados y rechazaría los siguientes toques. */
    private fun exit(): Nothing = synchronized(lock) {
        try {
            touch.update(emptyMap(), PadState(), 0f)
        } catch (_: IOException) {
            // Ya no se podían simular toques.
        } catch (_: ReflectiveOperationException) {
        }
        exitProcess(0)
    }
}
