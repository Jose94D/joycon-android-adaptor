package cl.jose94d.joyconlateral

import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.stream.IntStream

private const val CNXN = 0x4e584e43
private const val STLS = 0x534c5453
private val EPHEMERAL_PORTS = 32768..60999 // ip_local_port_range de Linux: de ahí sale el puerto de adbd

/** Algunos teléfonos (visto en Xiaomi con Android 16) no anuncian el puerto por mDNS, así que se busca en el propio teléfono. */
fun findAdbPort(timeoutMs: Long, ports: IntRange = EPHEMERAL_PORTS): Int? {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000
    do {
        val port = IntStream.rangeClosed(ports.first, ports.last).parallel().filter(::isWirelessAdb).findAny()
        if (port.isPresent) return port.asInt
        Thread.sleep(300)
    } while (System.nanoTime() < deadline)
    return null
}

/** adbd contesta STLS al saludo CNXN cuando el puerto es el de la depuración inalámbrica. */
private fun isWirelessAdb(port: Int): Boolean = try {
    Socket().use { socket ->
        socket.connect(InetSocketAddress(LOCALHOST, port), 500)
        socket.soTimeout = 500
        val banner = "host::\u0000".toByteArray()
        val hello = ByteBuffer.allocate(24 + banner.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(CNXN).putInt(0x01000001).putInt(1 shl 20)
            .putInt(banner.size).putInt(banner.sumOf { it.toInt() }).putInt(CNXN.inv()).put(banner)
        socket.getOutputStream().write(hello.array())
        Integer.reverseBytes(DataInputStream(socket.getInputStream()).readInt()) == STLS
    }
} catch (_: IOException) {
    false
}
