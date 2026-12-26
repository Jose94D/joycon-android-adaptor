package cl.jose94d.joyconlateral

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class PadLinkTest {
    @Test
    fun `los mensajes llegan iguales`() {
        val messages = listOf(
            PadMessage.Connected("Joy-Con (R)", Side.RIGHT, Mode.PAIRED, true),
            PadMessage.State(PadState(1f, -1f, 0.5f, 0f, setOf(PadButton.A, PadButton.RIGHT))),
            PadMessage.Raw(Side.LEFT, EV_ABS, 1, -32767),
            PadMessage.Status(Mode.PAIRED, null),
            PadMessage.Game("com.juego"),
            PadMessage.Status(Mode.LATERAL, "Falta el Joy-Con derecho."),
            PadMessage.Stopped("Joy-Con (L) se desconectó."),
        )
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply { messages.forEach(::writeMessage) }
        val input = DataInputStream(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals(messages, List(messages.size) { input.readMessage() })
    }
}
