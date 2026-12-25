package cl.jose94d.joyconlateral

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Lienzo de un Joy-Con en vertical: cuerpo de 100 x 272 con margen para gatillos y riel.
private const val WIDTH = 116f
private const val HEIGHT = 292f
private const val BODY_TOP = 14f
private const val BODY_BOTTOM = 286f

/** Riel y gatillos: se distingue del fondo en los dos temas. */
private val CaseGray = Color(0xFF434A54)

private enum class Shape { ROUND, SMALL, SQUARE, MINUS, PLUS, RAIL, SHOULDER, TRIGGER }

/** [code] es el código evdev del botón físico, el mismo que usa [Side]. */
private class Part(val code: Int, val shape: Shape, val x: Float, val y: Float)

// Coordenadas del izquierdo, con el riel a la derecha.
private val LEFT_PARTS = listOf(
    Part(0x138, Shape.TRIGGER, 0f, 0f),
    Part(0x136, Shape.SHOULDER, 0f, 0f),
    Part(0x137, Shape.RAIL, 111f, 92f), // SL
    Part(0x139, Shape.RAIL, 111f, 206f), // SR
    Part(0x13a, Shape.MINUS, 86f, 36f),
    Part(0x220, Shape.ROUND, 56f, 137f),
    Part(0x221, Shape.ROUND, 56f, 183f),
    Part(0x222, Shape.ROUND, 33f, 160f),
    Part(0x223, Shape.ROUND, 79f, 160f),
    Part(0x135, Shape.SQUARE, 74f, 218f),
)
private val RIGHT_PARTS = listOf(
    Part(0x139, Shape.TRIGGER, 0f, 0f),
    Part(0x137, Shape.SHOULDER, 0f, 0f),
    Part(0x138, Shape.RAIL, 5f, 92f), // SR
    Part(0x136, Shape.RAIL, 5f, 206f), // SL
    Part(0x13b, Shape.PLUS, 30f, 36f),
    Part(0x133, Shape.ROUND, 60f, 61f),
    Part(0x130, Shape.ROUND, 60f, 107f),
    Part(0x134, Shape.ROUND, 37f, 84f),
    Part(0x131, Shape.ROUND, 83f, 84f),
    Part(0x13c, Shape.SMALL, 42f, 218f),
)
private val LABELS = mapOf(
    PadButton.UP to "▲", PadButton.DOWN to "▼", PadButton.LEFT to "◀", PadButton.RIGHT to "▶",
)

private val Side.color get() = if (this == Side.LEFT) NeonBlue else NeonRed
private val Side.stick get() = if (this == Side.LEFT) Offset(56f, 84f) else Offset(60f, 160f)
private val Side.stickCode get() = if (this == Side.LEFT) 0x13d else 0x13e

/** Ilustración del modo elegido, con los botones que ve el juego. */
@Composable
fun ModeArt(mode: Mode, lateralSide: Side, pad: PadState, modifier: Modifier = Modifier) {
    if (mode == Mode.LATERAL) {
        JoyconArt(lateralSide, mode, pad, modifier)
    } else {
        Row(modifier, Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            JoyconArt(Side.LEFT, mode, pad, Modifier.weight(1f, fill = false))
            JoyconArt(Side.RIGHT, mode, pad, Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
fun JoyconArt(side: Side, mode: Mode, pad: PadState, modifier: Modifier = Modifier, highlightSync: Boolean = false) {
    val measurer = rememberTextMeasurer()
    val lateral = mode == Mode.LATERAL
    val sideName = if (side == Side.LEFT) "izquierdo" else "derecho"
    val description = "Joy-Con $sideName " + if (lateral) "de lado" else "en vertical"
    Canvas(
        modifier
            .aspectRatio(if (lateral) HEIGHT / WIDTH else WIDTH / HEIGHT)
            .semantics { contentDescription = description },
    ) {
        // De lado, el riel siempre queda hacia arriba.
        val angle = if (!lateral) 0f else if (side == Side.LEFT) -90f else 90f
        val scale = (if (lateral) size.width else size.height) / HEIGHT
        rotate(angle) {
            translate((size.width - WIDTH) / 2, (size.height - HEIGHT) / 2) {
                scale(scale, Offset(WIDTH / 2, HEIGHT / 2)) {
                    drawJoycon(side, if (lateral) side.lateral else side.paired, pad, lateral, -angle, measurer, highlightSync)
                }
            }
        }
    }
}

private fun DrawScope.drawJoycon(
    side: Side, buttons: Map<Int, PadButton>, pad: PadState, lateral: Boolean, upright: Float,
    measurer: TextMeasurer, highlightSync: Boolean,
) {
    val left = side == Side.LEFT
    fun active(code: Int) = buttons[code] in pad.pressed
    val parts = if (left) LEFT_PARTS else RIGHT_PARTS

    // Gatillos, detrás del cuerpo
    parts.filter { it.shape == Shape.TRIGGER || it.shape == Shape.SHOULDER }.forEach { part ->
        val top = if (part.shape == Shape.TRIGGER) 2f else 8f
        drawPath(bodyPath(left, top, top + 90f), if (active(part.code)) Color.White else CaseGray)
        if (part.shape == Shape.TRIGGER) drawPath(bodyPath(left, top, top + 90f), Color(0xFF6B727D), style = Stroke(1f))
    }

    // Riel con SL, SR y el botón de sincronizar
    val railX = if (left) 106f else 0f
    drawRoundRect(CaseGray, Offset(railX, 34f), Size(10f, 230f), CornerRadius(3f))
    parts.filter { it.shape == Shape.RAIL }.forEach { part ->
        drawRoundRect(
            if (active(part.code)) Color.White else Color(0xFF8A919A),
            Offset(part.x - 2.5f, part.y - 17f), Size(5f, 34f), CornerRadius(2.5f),
        )
    }
    val sync = Offset(if (left) 111f else 5f, 149f)
    drawCircle(if (highlightSync) Color.White else Color(0xFF8A919A), 3.5f, sync)
    if (highlightSync) drawCircle(side.color, 11f, sync, style = Stroke(3f))

    // Cuerpo
    drawPath(bodyPath(left, BODY_TOP, BODY_BOTTOM), side.color)

    // Stick: la palanca se mueve según lo que ve quien juega, aunque el Joy-Con esté girado
    val stick = side.stick
    val (x, y) = if (lateral || left) pad.x to pad.y else pad.rx to pad.ry
    drawCircle(ButtonBlack, 23f, stick)
    rotate(upright, stick) {
        val knob = stick + Offset(x, y) * 7f
        val pressed = active(side.stickCode)
        drawCircle(if (pressed) Color.White else Color(0xFF3A4049), 16f, knob)
        drawCircle(if (pressed) side.color else Color(0xFF565D69), 11f, knob, style = Stroke(1.5f))
    }

    parts.forEach { part ->
        val center = Offset(part.x, part.y)
        val pressed = active(part.code)
        val color = if (pressed) Color.White else ButtonBlack
        when (part.shape) {
            Shape.ROUND -> {
                drawCircle(color, 11.5f, center)
                buttons[part.code]?.let { button ->
                    label(measurer, LABELS[button] ?: button.name, center, upright, if (pressed) ButtonBlack else Color.White)
                }
            }
            Shape.SMALL -> {
                drawCircle(color, 7.5f, center)
                drawCircle(Color(0xFF6B727D), 7.5f, center, style = Stroke(1.5f))
            }
            Shape.SQUARE -> drawRoundRect(color, center - Offset(6.5f, 6.5f), Size(13f, 13f), CornerRadius(2.5f))
            Shape.MINUS, Shape.PLUS -> {
                drawRect(color, center - Offset(7f, 2f), Size(14f, 4f))
                if (part.shape == Shape.PLUS) drawRect(color, center - Offset(2f, 7f), Size(4f, 14f))
            }
            Shape.RAIL, Shape.SHOULDER, Shape.TRIGGER -> Unit
        }
    }
}

/** Esquinas amplias por fuera y casi rectas del lado del riel. */
private fun bodyPath(left: Boolean, top: Float, bottom: Float): Path {
    val round = CornerRadius(46f)
    val flat = CornerRadius(5f)
    return Path().apply {
        addRoundRect(
            if (left) RoundRect(Rect(8f, top, 108f, bottom), round, flat, flat, round)
            else RoundRect(Rect(8f, top, 108f, bottom), flat, round, round, flat),
        )
    }
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, center: Offset, upright: Float, color: Color) {
    // El tamaño va en unidades del dibujo, no del sistema: la etiqueta debe caber en su botón.
    val style = TextStyle(color = color, fontSize = (12f / (density * fontScale)).sp, fontWeight = FontWeight.Bold)
    val layout = measurer.measure(text, style)
    rotate(upright, center) {
        drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
    }
}
