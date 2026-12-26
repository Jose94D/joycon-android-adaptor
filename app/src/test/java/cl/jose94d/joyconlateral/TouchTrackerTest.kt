package cl.jose94d.joyconlateral

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchTrackerTest {
    private val log = mutableListOf<String>()
    private val tracker = TouchTracker { action ->
        log += "${action.kind} ${action.id} " + action.fingers.joinToString(" ") { "${it.id}:${it.x},${it.y}" }
    }
    private val a = PadButton.A.ordinal
    private val b = PadButton.B.ordinal
    private val spots = mapOf(a to TouchSpot(100, 200), b to TouchSpot(300, 400), LEFT_STICK to TouchSpot(50, 50, 40))

    private fun update(state: PadState, spots: Map<Int, TouchSpot> = this.spots, seconds: Float = 0f): List<String> {
        log.clear()
        tracker.update(spots, state, seconds)
        return log.toList()
    }

    @Test
    fun `dos botones a la vez y soltar el primero`() {
        assertEquals(listOf("DOWN $a $a:100,200"), update(PadState(pressed = setOf(PadButton.A))))
        assertEquals("sin cambios no repite", emptyList<String>(), update(PadState(pressed = setOf(PadButton.A))))
        assertEquals(
            listOf("DOWN $b $a:100,200 $b:300,400"),
            update(PadState(pressed = setOf(PadButton.A, PadButton.B))),
        )
        assertEquals(listOf("UP $a $a:100,200 $b:300,400"), update(PadState(pressed = setOf(PadButton.B))))
        assertEquals("al cambiar de juego suelta todo", listOf("UP $b $b:300,400"), update(PadState(), emptyMap()))
    }

    @Test
    fun `el stick se apoya en el centro y no sale del circulo`() {
        val s = LEFT_STICK
        assertEquals("zona muerta", emptyList<String>(), update(PadState(x = 0.1f)))
        assertEquals(listOf("DOWN $s $s:50,50", "MOVE 0 $s:90,50"), update(PadState(x = 1f)))
        assertEquals(listOf("MOVE 0 $s:78,22"), update(PadState(x = 1f, y = -1f)))
        assertEquals(listOf("UP $s $s:78,22"), update(PadState()))
    }

    @Test
    fun `la camara sigue deslizando y vuelve a empezar`() {
        val camera = mapOf(RIGHT_STICK to TouchSpot(500, 500, 100, camera = true))
        val steps = List(100) { update(PadState(rx = 1f), camera, 0.01f) }.flatten()
        assertTrue("levanta el dedo al llegar al borde: $steps", steps.count { it.startsWith("UP") } in 3..4)
        assertTrue(steps.all { step -> step.substringAfterLast(":").substringBefore(",").toInt() in 500..600 })
        assertEquals(1, update(PadState(), camera).size)
    }
}
