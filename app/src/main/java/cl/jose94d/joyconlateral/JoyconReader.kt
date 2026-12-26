package cl.jose94d.joyconlateral

import android.system.Os
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.FileInputStream
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class JoyconDevice(
    val path: String,
    val name: String,
    val side: Side,
    /** false: el kernel usa el driver HID genérico, con otros códigos y un stick de 8 direcciones. */
    val nintendoDriver: Boolean,
    val axisMin: Int,
    val axisMax: Int,
)

private const val VENDOR_NINTENDO = 0x057e
private const val EVIOCGRAB = 0x40044590
private const val BTN_C = 0x132 // El driver genérico lo declara; hid-nintendo no.

/** Interpreta la salida de `getevent -i`. */
fun parseJoycons(getevent: String): List<JoyconDevice> =
    getevent.split(Regex("(?m)^add device \\d+: ")).drop(1).mapNotNull { block ->
        fun hex(field: String) = Regex("(?m)^\\s+$field\\s+([0-9a-f]{4})\\s*$").find(block)?.groupValues?.get(1)?.toInt(16)

        if (hex("vendor") != VENDOR_NINTENDO) return@mapNotNull null
        val side = hex("product")?.let(Side::of) ?: return@mapNotNull null
        // El giroscopio aparece como otro dispositivo con el mismo id, pero sin botones.
        val keys = Regex("KEY \\(0001\\):([0-9a-f*\\s]+?)(?=\\n\\s+[A-Za-z]|\\z)").find(block)?.groupValues?.get(1)
            ?.replace("*", "")?.trim()?.split(Regex("\\s+"))?.map { it.toInt(16) } ?: return@mapNotNull null
        val axis = Regex("(?m)\\b%04x\\s+: value -?\\d+, min (-?\\d+), max (-?\\d+)".format(side.axisX))
            .find(block.substringAfter("ABS (0003):", ""))
        val min = axis?.groupValues?.get(1)?.toInt()
        val max = axis?.groupValues?.get(2)?.toInt()
        val validAxis = min != null && max != null && max > min

        JoyconDevice(
            path = block.lineSequence().first().trim(),
            name = Regex("name:\\s+\"(.*)\"").find(block)?.groupValues?.get(1).orEmpty(),
            side = side,
            nintendoDriver = validAxis && BTN_C !in keys,
            axisMin = if (validAxis) min else 0,
            axisMax = if (validAxis) max else 0,
        )
    }

/** Necesita uid shell o root: una app normal no puede abrir /dev/input. */
fun findJoycons(): List<JoyconDevice> {
    val process = ProcessBuilder("getevent", "-i").redirectErrorStream(true).start()
    return parseJoycons(process.inputStream.bufferedReader().use { it.readText() })
}

/** Los Joy-Con de [found] que hay que añadir a los que ya se usan ([current]). */
fun joyconsToAdd(found: List<JoyconDevice>, current: List<Side>, mode: Mode): List<JoyconDevice> = when (mode) {
    // shortcut: usa el primero de cada lado, añadir selector si se conectan varios pares.
    Mode.LATERAL -> if (current.isEmpty()) found.take(1) else emptyList()
    Mode.PAIRED -> found.distinctBy { it.side }.filter { it.side !in current }
}

/** Qué pedirle al usuario, o null si no falta ninguno. */
fun missingJoycons(current: List<Side>, mode: Mode): String? = when {
    mode == Mode.LATERAL -> if (current.isEmpty()) "Pulsa un botón de tu Joy-Con para conectarlo." else null
    current.isEmpty() -> "Pulsa un botón de cada Joy-Con para conectarlos."
    Side.LEFT !in current -> "Falta el Joy-Con izquierdo. Pulsa uno de sus botones para conectarlo."
    Side.RIGHT !in current -> "Falta el Joy-Con derecho. Pulsa uno de sus botones para conectarlo."
    else -> null
}

class EventStream(path: String, is64Bit: Boolean) : Closeable {
    // struct input_event: timeval (16 bytes en 64 bits, 8 en 32) + type u16 + code u16 + value s32
    private val timeSize = if (is64Bit) 16 else 8
    private val buffer = ByteBuffer.allocate(timeSize + 8).order(ByteOrder.LITTLE_ENDIAN)
    private val file = FileInputStream(path)
    private val input = DataInputStream(file)

    /** Impide que el sistema y los juegos reciban también el Joy-Con original. Se libera al cerrar. */
    fun grab() {
        try {
            // Os.ioctlInt es oculta y cambia de firma según la versión; siempre pasa un puntero no nulo,
            // que es justo lo que EVIOCGRAB interpreta como "bloquear". Evita depender del NDK.
            val ioctl = Os::class.java.methods.first { it.name == "ioctlInt" }
            val extra = ioctl.parameterTypes.drop(2).map { it.getConstructor(Int::class.java).newInstance(1) }
            ioctl.invoke(null, file.fd, EVIOCGRAB, *extra.toTypedArray())
        } catch (e: InvocationTargetException) {
            throw IOException("no pude bloquear el Joy-Con original (${e.cause?.message})", e)
        } catch (e: ReflectiveOperationException) {
            throw IOException("este Android no permite bloquear el Joy-Con original", e)
        } catch (e: NoSuchElementException) {
            throw IOException("este Android no permite bloquear el Joy-Con original", e)
        }
    }

    /** Bloquea hasta que se desconecta el mando (IOException) o termina el flujo. */
    fun forEach(onEvent: (type: Int, code: Int, value: Int) -> Unit) {
        while (true) {
            try {
                input.readFully(buffer.array())
            } catch (_: EOFException) {
                return
            }
            onEvent(
                buffer.getShort(timeSize).toInt() and 0xffff,
                buffer.getShort(timeSize + 2).toInt() and 0xffff,
                buffer.getInt(timeSize + 4),
            )
        }
    }

    override fun close() = input.close()
}
