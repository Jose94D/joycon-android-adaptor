package cl.jose94d.joyconlateral

import org.junit.Assert.assertEquals
import org.junit.Test

class PadReportTest {
    private fun hex(state: PadState) = state.toReport().joinToString(" ") { "%02x".format(it) }

    @Test
    fun `reposo es todo cero`() = assertEquals(List(13) { "00" }.joinToString(" "), hex(PadState()))

    @Test
    fun `codifica ejes, gatillos, botones y cruceta`() = assertEquals(
        "ff 7f 01 80 00 00 00 00 ff 00 01 08 02",
        hex(PadState(1f, -1f, pressed = setOf(PadButton.L2, PadButton.A, PadButton.START, PadButton.UP, PadButton.RIGHT))),
    )

    @Test
    fun `direcciones de la cruceta`() {
        fun hat(vararg buttons: PadButton) = PadState(pressed = buttons.toSet()).toReport().last().toInt()
        val (up, right, down, left) = listOf(PadButton.UP, PadButton.RIGHT, PadButton.DOWN, PadButton.LEFT)
        assertEquals(
            (1..8).toList(),
            listOf(hat(up), hat(up, right), hat(right), hat(right, down), hat(down), hat(down, left), hat(left), hat(left, up)),
        )
        assertEquals("opuestos se anulan", 0, hat(up, down))
    }
}
