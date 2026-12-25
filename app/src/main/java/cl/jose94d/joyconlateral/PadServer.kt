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

/**
 * Corre con uid shell en su propio proceso, que sigue vivo aunque Android cierre la app.
 * Toda parada termina el proceso: así el kernel libera los Joy-Con y retira el mando virtual.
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
    private var pad: VirtualPad? = null
    private var lastState = PadState()

    fun run() {
        thread(name = "accept") { while (true) accept(server.accept()) }
        // Da tiempo a la app para conectarse y poder mostrar los errores de arranque.
        firstClient.await(10, TimeUnit.SECONDS)
        try {
            open()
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
            sources.forEach { send(it.connected()) }
            send(PadMessage.State(lastState), flush = true)
        }
        firstClient.countDown()
        thread(name = "commands") {
            try {
                if (input.read() == COMMAND_STOP) exitProcess(0)
            } catch (_: IOException) {
                // La app se desconectó; el mando sigue funcionando.
            }
            synchronized(lock) { if (client?.socket === socket) client = null }
            socket.close()
        }
    }

    private fun open() {
        val devices = selectJoycons(findJoycons(), mode) ?: return stop(
            if (mode == Mode.PAIRED) "Faltan Joy-Con. Conecta el izquierdo y el derecho por Bluetooth."
            else "No encontré ningún Joy-Con. Conéctalo por Bluetooth.",
        )
        val opened = devices.map {
            Source(it, EventStream(it.path, Process.is64Bit()), JoyconMapper(it.side, mode, it.axisMin, it.axisMax))
        }
        synchronized(lock) {
            // Sin el driver de Nintendo no hay mapeo: solo se muestran los eventos.
            if (devices.all { it.nintendoDriver }) {
                opened.forEach { it.stream.grab() }
                pad = VirtualPad()
            }
            sources = opened
            sources.forEach { send(it.connected(), flush = true) }
        }
        opened.forEach { source -> thread(name = source.device.path) { read(source) } }
    }

    private fun read(source: Source) {
        val name = source.device.name
        try {
            source.stream.forEach { type, code, value ->
                synchronized(lock) {
                    source.mapper.onEvent(type, code, value)
                    if (type == EV_SYN) sendState() else send(PadMessage.Raw(source.device.side, type, code, value))
                }
            }
            stop("$name se desconectó.")
        } catch (_: IOException) {
            stop("$name se desconectó.")
        }
    }

    private fun sendState() {
        val state = merge(sources.map { it.mapper.state })
        if (state == lastState) return
        lastState = state
        if (pad == null) return
        pad?.send(state)
        send(PadMessage.State(state), flush = true)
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
        exitProcess(0)
    }
}
