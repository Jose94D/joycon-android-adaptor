package cl.jose94d.joyconlateral

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdbPortTest {
    private fun answering(reply: String, check: (Int) -> Unit) =
        ServerSocket(0, 50, InetAddress.getByName(LOCALHOST)).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use {
                        it.getInputStream().read(ByteArray(64))
                        it.getOutputStream().write(reply.toByteArray())
                    }
                }
            }
            check(server.localPort)
        }

    @Test
    fun `encuentra el puerto que contesta STLS`() = answering("STLS") { assertEquals(it, findAdbPort(0, it..it)) }

    @Test
    fun `ignora otros servicios`() = answering("HTTP") { assertNull(findAdbPort(0, it..it)) }
}
