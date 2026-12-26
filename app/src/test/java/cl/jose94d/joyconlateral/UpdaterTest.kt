package cl.jose94d.joyconlateral

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun `las versiones se comparan numero por numero`() {
        for ((tag, current) in listOf("v1.1" to "1.0", "v0.10.0" to "0.9.1", "v0.3.1" to "0.3")) assertTrue(tag, isNewer(tag, current))
        for ((tag, current) in listOf("v0.3.1" to "0.3.1", "v1.0" to "1.0.0", "v0.3.0" to "0.3.1")) assertFalse(tag, isNewer(tag, current))
    }

    @Test
    fun `las novedades son la primera seccion y sin marcas`() {
        val body = "## Novedades\r\n\r\n- **Toques** con `sticks`.\r\n- Otra cosa.\r\n\r\n## Instalar\r\n\r\nDescarga el APK."
        assertEquals("• Toques con sticks.\n• Otra cosa.", releaseNotes(body))
        assertEquals("", releaseNotes(""))
    }
}
