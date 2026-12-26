package cl.jose94d.joyconlateral

import cl.jose94d.joyconlateral.PadButton.*

const val EV_SYN = 0
const val EV_KEY = 1
const val EV_ABS = 3
const val SYN_DROPPED = 3

/** Botones del mando virtual, con la posición de un mando Xbox. CAPTURE no existe en él: solo sirve como tecla. */
enum class PadButton { A, B, X, Y, L1, R1, L2, R2, L3, R3, START, SELECT, HOME, UP, DOWN, LEFT, RIGHT, CAPTURE }

data class PadState(
    val x: Float = 0f,
    val y: Float = 0f,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val pressed: Set<PadButton> = emptySet(),
)

enum class Mode { LATERAL, PAIRED }

/** Códigos evdev según drivers/hid/hid-nintendo.c. */
enum class Side(
    val product: Int,
    val axisX: Int,
    val axisY: Int,
    /** Un solo Joy-Con, horizontal y con el riel hacia arriba. */
    val lateral: Map<Int, PadButton>,
    /** Los dos Joy-Con juntos, en vertical. */
    val paired: Map<Int, PadButton>,
) {
    LEFT(
        0x2006, 0x00, 0x01,
        lateral = mapOf(
            0x222 to A, // ◀
            0x221 to B, // ▼
            0x220 to X, // ▲
            0x223 to Y, // ▶
            0x137 to L1, // SL
            0x139 to R1, // SR
            0x13a to START, // −
            0x13d to L3, // pulsar stick
            0x135 to CAPTURE,
        ),
        paired = mapOf(
            0x220 to UP, 0x221 to DOWN, 0x222 to PadButton.LEFT, 0x223 to PadButton.RIGHT,
            0x136 to L1, // L
            0x138 to L2, // ZL
            0x13a to SELECT, // −
            0x13d to L3,
            0x135 to CAPTURE,
        ),
    ),
    RIGHT(
        0x2007, 0x03, 0x04,
        lateral = mapOf(
            0x131 to A, // A
            0x133 to B, // X
            0x130 to X, // B
            0x134 to Y, // Y
            0x136 to L1, // SL
            0x138 to R1, // SR
            0x13b to START, // +
            0x13e to L3, // pulsar stick
        ),
        paired = mapOf(
            0x130 to A, // B
            0x131 to B, // A
            0x134 to X, // Y
            0x133 to Y, // X
            0x137 to R1, // R
            0x139 to R2, // ZR
            0x13b to START, // +
            0x13c to HOME,
            0x13e to R3,
        ),
    );

    companion object {
        fun of(product: Int) = entries.find { it.product == product }
    }
}

/** Traduce un Joy-Con. En modo PAIRED cada lado aporta su mitad y se unen con [merge]. */
class JoyconMapper(private val side: Side, private val mode: Mode, private val axisMin: Int, private val axisMax: Int) {
    private val buttons = if (mode == Mode.LATERAL) side.lateral else side.paired
    private var rawX = 0f
    private var rawY = 0f
    private val pressed = mutableSetOf<PadButton>()

    val state: PadState
        get() = when {
            mode == Mode.PAIRED && side == Side.LEFT -> PadState(x = rawX, y = rawY, pressed = pressed.toSet())
            mode == Mode.PAIRED -> PadState(rx = rawX, ry = rawY, pressed = pressed.toSet())
            // 0f - v evita el -0.0
            side == Side.LEFT -> PadState(x = rawY, y = 0f - rawX, pressed = pressed.toSet())
            else -> PadState(x = 0f - rawY, y = rawX, pressed = pressed.toSet())
        }

    fun onEvent(type: Int, code: Int, value: Int) {
        when (type) {
            EV_KEY -> buttons[code]?.let { if (value != 0) pressed += it else pressed -= it }
            EV_ABS -> when (code) {
                side.axisX -> rawX = normalize(value)
                side.axisY -> rawY = normalize(value)
            }
            // El kernel perdió eventos: mejor soltar todo que dejar un botón pegado.
            EV_SYN -> if (code == SYN_DROPPED) {
                rawX = 0f
                rawY = 0f
                pressed.clear()
            }
        }
    }

    private fun normalize(value: Int): Float =
        ((value - axisMin).toFloat() / (axisMax - axisMin) * 2 - 1).coerceIn(-1f, 1f)
}

/** Cada mitad deja en cero lo que no controla, así que basta con sumar. */
fun merge(states: Iterable<PadState>): PadState = states.fold(PadState()) { a, b ->
    PadState(a.x + b.x, a.y + b.y, a.rx + b.rx, a.ry + b.ry, a.pressed + b.pressed)
}
