package cl.jose94d.joyconlateral

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParseJoyconsTest {
    // Formato copiado de `getevent -i` en Android 17 (emulador).
    private fun block(n: Int, product: String, name: String, keys: String?, axis: String) = buildString {
        appendLine("add device $n: /dev/input/event$n")
        appendLine("  bus:      0005\n  vendor    057e\n  product   $product\n  version   0000")
        appendLine("  name:     \"$name\"\n  location: \"\"\n  id:       \"\"\n  version:  1.0.1\n  events:")
        if (keys != null) appendLine("    KEY (0001): $keys ")
        appendLine("    ABS (0003): $axis  : value 0, min -32767, max 32767, fuzz 250, flat 500, resolution 0")
        appendLine("  input props:\n    <none>")
    }

    private val left = block(1, "2006", "Joy-Con (L)", "0135  0136  0137  0138  0139  013a  013d  0220 \n                0221  0222  0223", "0000")
    private val leftImu = block(2, "2006", "Joy-Con (L) (IMU)", null, "0000")
    private val right = block(3, "2007", "Joy-Con (R)", "0130  0131  0133  0134", "0003")

    @Test
    fun `encuentra los dos e ignora el giroscopio`() {
        val found = parseJoycons(leftImu + left + right)
        assertEquals(
            listOf(
                JoyconDevice("/dev/input/event1", "Joy-Con (L)", Side.LEFT, true, -32767, 32767),
                JoyconDevice("/dev/input/event3", "Joy-Con (R)", Side.RIGHT, true, -32767, 32767),
            ),
            found,
        )
        assertEquals(found, joyconsToAdd(found, emptyList(), Mode.PAIRED))
        assertEquals(found.take(1), joyconsToAdd(found, emptyList(), Mode.LATERAL))
        assertEquals(emptyList<JoyconDevice>(), joyconsToAdd(found, listOf(Side.RIGHT), Mode.LATERAL))
    }

    @Test
    fun `juntos anade solo el lado que falta`() {
        val found = parseJoycons(left + right)
        assertEquals(found.drop(1), joyconsToAdd(found, listOf(Side.LEFT), Mode.PAIRED))
        assertEquals(true, missingJoycons(listOf(Side.LEFT), Mode.PAIRED)?.contains("derecho"))
        assertEquals(true, missingJoycons(listOf(Side.RIGHT), Mode.PAIRED)?.contains("izquierdo"))
        assertNull(missingJoycons(Side.entries, Mode.PAIRED))
        assertNull(missingJoycons(listOf(Side.RIGHT), Mode.LATERAL))
    }

    @Test
    fun `detecta el driver generico`() {
        val generic = block(1, "2006", "Joy-Con (L)", "0130  0131  0132  0133", "0000")
        assertEquals(false, parseJoycons(generic).single().nintendoDriver)
    }
}
