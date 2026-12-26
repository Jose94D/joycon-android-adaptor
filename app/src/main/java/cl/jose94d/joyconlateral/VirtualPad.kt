package cl.jose94d.joyconlateral

import java.io.Closeable
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

private const val UHID_CREATE2 = 11
private const val UHID_INPUT2 = 12
private const val BUS_USB = 3

private fun bytes(hex: String) = hex.trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()

// Produce los mismos ejes y botones que Android espera en Vendor_045e_Product_028e.kl.
private val DESCRIPTOR = bytes(
    "05 01 09 05 A1 01 A1 00 " + // Gamepad
        "09 30 09 31 09 33 09 34 16 01 80 26 FF 7F 75 10 95 04 81 02 " + // X, Y, Rx, Ry: 16 bits con signo
        "09 32 09 35 15 00 26 FF 00 75 08 95 02 81 02 " + // Z, Rz: gatillos de 8 bits
        "05 09 19 01 29 10 15 00 25 01 75 01 95 10 81 02 " + // 16 botones
        "05 01 09 39 15 01 25 08 35 00 46 3B 01 65 14 75 04 95 01 81 42 " + // cruceta, 0 = suelta
        "45 00 65 00 81 03 C0 C0", // relleno de 4 bits
)

/** Bit n = código evdev BTN_GAMEPAD (0x130) + n. */
private val BUTTON_BITS = mapOf(
    PadButton.A to 0, PadButton.B to 1, PadButton.X to 3, PadButton.Y to 4,
    PadButton.L1 to 6, PadButton.R1 to 7, PadButton.SELECT to 10, PadButton.START to 11,
    PadButton.HOME to 12, PadButton.L3 to 13, PadButton.R3 to 14,
)

/** Informe HID de 13 bytes según [DESCRIPTOR]. */
fun PadState.toReport(): ByteArray {
    fun axis(value: Float) = (value * 32767).roundToInt().toShort()
    fun trigger(button: PadButton) = (if (button in pressed) 255 else 0).toByte()
    fun direction(positive: PadButton, negative: PadButton) =
        (if (positive in pressed) 1 else 0) - (if (negative in pressed) 1 else 0)

    // Sentido horario desde arriba; el índice es (vertical + 1) * 3 + horizontal + 1.
    val hat = intArrayOf(8, 1, 2, 7, 0, 3, 6, 5, 4)[
        (direction(PadButton.DOWN, PadButton.UP) + 1) * 3 + direction(PadButton.RIGHT, PadButton.LEFT) + 1,
    ]
    val buttons = pressed.sumOf { button -> BUTTON_BITS[button]?.let { 1 shl it } ?: 0 }
    return ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(axis(x)).putShort(axis(y)).putShort(axis(rx)).putShort(axis(ry))
        .put(trigger(PadButton.L2)).put(trigger(PadButton.R2))
        .putShort(buttons.toShort()).put(hat.toByte())
        .array()
}

/** Los botones de cada tecla en [KEYBOARD]: primero los modificadores y luego desde la A, en orden HID. */
fun Set<Int>.toKeyboardReport(): ByteArray = ByteArray(11).also { report ->
    forEach { key ->
        val bit = if (key >= 0xe0) key - 0xe0 else key - 0x04 + 8
        report[bit / 8] = (report[bit / 8].toInt() or (1 shl bit % 8)).toByte()
    }
}

private val KEYBOARD = bytes(
    "05 01 09 06 A1 01 05 07 15 00 25 01 75 01 " + // Teclado, un bit por tecla
        "19 E0 29 E7 95 08 81 02 " + // modificadores
        "19 04 29 13 95 10 81 02 " + // A-P
        "95 01 81 03 " + // hueco de la Q, ver KEY_LABELS
        "19 15 29 52 95 3E 81 02 " + // R-Z, números, F1-F12 y flechas
        "95 01 81 03 C0", // relleno
)

fun virtualPad() = UhidDevice("Joy-Con lateral", 0x045e, 0x028e, DESCRIPTOR) // Un Xbox 360

fun virtualKeyboard() = UhidDevice("Joy-Con lateral (teclas)", 1, 1, KEYBOARD)

/** Dispositivo de entrada virtual. Desaparece al cerrarlo o al morir el proceso. */
class UhidDevice(name: String, vendor: Int, product: Int, descriptor: ByteArray) : Closeable {
    private val uhid = FileOutputStream("/dev/uhid")

    init {
        // struct uhid_create2_req, tras el tipo de evento (u32)
        val event = ByteBuffer.allocate(4 + 128 + 64 + 64 + 2 + 2 + 4 * 4 + descriptor.size).order(ByteOrder.LITTLE_ENDIAN)
        event.putInt(UHID_CREATE2).put(name.toByteArray())
        event.position(4 + 128 + 64 + 64)
        event.putShort(descriptor.size.toShort()).putShort(BUS_USB.toShort())
        event.putInt(vendor).putInt(product).putInt(0).putInt(0)
        event.put(descriptor)
        uhid.write(event.array())
    }

    fun send(report: ByteArray) = uhid.write(
        ByteBuffer.allocate(4 + 2 + report.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(UHID_INPUT2).putShort(report.size.toShort()).put(report).array(),
    )

    override fun close() = uhid.close()
}
