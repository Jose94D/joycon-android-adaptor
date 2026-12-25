package cl.jose94d.joyconlateral

import org.junit.Assert.assertEquals
import org.junit.Test

class JoyconMapperTest {
    private fun mapper(side: Side, mode: Mode, x: Int = 0, y: Int = 0) = JoyconMapper(side, mode, -100, 100).apply {
        onEvent(EV_ABS, side.axisX, x)
        onEvent(EV_ABS, side.axisY, y)
    }

    private fun lateralStick(side: Side, x: Int, y: Int) = mapper(side, Mode.LATERAL, x, y).state.let { it.x to it.y }

    // En evdev, arriba es -y. El riel queda hacia arriba.
    @Test
    fun `lateral izquierdo gira el stick`() {
        assertEquals("hacia el riel = arriba", 0f to -1f, lateralStick(Side.LEFT, 100, 0))
        assertEquals("hacia L = izquierda", -1f to 0f, lateralStick(Side.LEFT, 0, -100))
    }

    @Test
    fun `lateral derecho gira el stick`() {
        assertEquals("hacia el riel = arriba", 0f to -1f, lateralStick(Side.RIGHT, -100, 0))
        assertEquals("hacia R = derecha", 1f to 0f, lateralStick(Side.RIGHT, 0, -100))
    }

    @Test
    fun `lateral asigna botones frontales por posicion`() {
        // Orden: abajo, derecha, izquierda, arriba
        val expected = listOf(PadButton.A, PadButton.B, PadButton.X, PadButton.Y)
        assertEquals(expected, listOf(0x222, 0x221, 0x220, 0x223).map(Side.LEFT.lateral::get))
        assertEquals(expected, listOf(0x131, 0x133, 0x130, 0x134).map(Side.RIGHT.lateral::get))
    }

    @Test
    fun `juntos suman las dos mitades sin girar`() {
        val left = mapper(Side.LEFT, Mode.PAIRED, 100, 0).apply { onEvent(EV_KEY, 0x138, 1) } // ZL
        val right = mapper(Side.RIGHT, Mode.PAIRED, 0, -100).apply { onEvent(EV_KEY, 0x130, 1) } // B
        assertEquals(
            PadState(x = 1f, ry = -1f, pressed = setOf(PadButton.L2, PadButton.A)),
            merge(listOf(left.state, right.state)),
        )
    }

    @Test
    fun `pulsar, soltar y perder eventos`() {
        val mapper = mapper(Side.LEFT, Mode.LATERAL)
        mapper.onEvent(EV_KEY, 0x222, 1)
        mapper.onEvent(EV_KEY, 0x137, 1)
        assertEquals(setOf(PadButton.A, PadButton.L1), mapper.state.pressed)
        mapper.onEvent(EV_KEY, 0x222, 0)
        assertEquals(setOf(PadButton.L1), mapper.state.pressed)
        mapper.onEvent(EV_SYN, SYN_DROPPED, 0)
        assertEquals(PadState(), mapper.state)
    }
}
