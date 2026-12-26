package cl.jose94d.joyconlateral

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyProfileTest {
    private val profile = KeyProfile(mapOf(PadButton.A to 0x2c, PadButton.CAPTURE to 0xe1), left = StickMode.WASD)

    @Test
    fun `una tecla sustituye al boton y el resto sigue en el mando`() {
        val state = PadState(0.8f, -0.8f, 0.3f, 0f, setOf(PadButton.A, PadButton.B))
        assertEquals(
            PadState(0f, 0f, 0.3f, 0f, setOf(PadButton.B)) to setOf(0x2c, 0x1a, 0x07), // Espacio, W y D
            profile.split(state),
        )
        assertEquals("sin perfil no cambia nada", state to emptySet<Int>(), KeyProfile().split(state))
        assertEquals("un roce no pulsa teclas", emptySet<Int>(), profile.split(PadState(0.4f, 0.4f)).second)
    }

    @Test
    fun `se guardan y se leen iguales, ignorando lo danado`() {
        val profiles = mapOf("com.juego" to profile, "otro.juego" to KeyProfile(right = StickMode.ARROWS),
            "tactil" to KeyProfile(touch = mapOf(0 to TouchSpot(10, 20), RIGHT_STICK to TouchSpot(5, 6, 70, true))))
        assertEquals(profiles, decodeProfiles(profiles.encode()))
        assertEquals(emptyMap<String, KeyProfile>(), decodeProfiles(""))
        assertEquals(mapOf("x" to KeyProfile()), decodeProfiles("roto\nx;NADA;STICK;A=9999;ZZ=44;A;99@1,2,3,true;0@1,2;0@x,2,3,true"))
    }

    @Test
    fun `lo que se toca en pantalla no llega al mando ni a las teclas`() {
        val touch = profile.copy(touch = mapOf(PadButton.A.ordinal to TouchSpot(1, 1), LEFT_STICK to TouchSpot(1, 1, 9)))
        assertEquals(
            PadState(rx = 1f, pressed = setOf(PadButton.B)) to emptySet<Int>(),
            touch.split(PadState(1f, 1f, 1f, 0f, setOf(PadButton.A, PadButton.B))),
        )
    }

    @Test
    fun `informe del teclado`() {
        fun hex(vararg keys: Int) = keys.toSet().toKeyboardReport().joinToString("") { "%02x".format(it) }
        assertEquals("0201000000000000000000", hex(0xe1, 0x04)) // Shift + A
        assertEquals("0000000000000100000040", hex(0x2c, 0x52)) // Espacio + arriba
        KEY_LABELS.keys.forEach { setOf(it).toKeyboardReport() } // Todas caben
    }
}
