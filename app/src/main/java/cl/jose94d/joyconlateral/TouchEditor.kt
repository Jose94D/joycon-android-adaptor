package cl.jose94d.joyconlateral

import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.roundToInt

private val BUTTON_RADIUS = 28.dp
private val STICK_RADIUS = 70.dp

private fun spotLabel(id: Int) = when (id) {
    LEFT_STICK -> "Stick izq."
    RIGHT_STICK -> "Stick der."
    PadButton.UP.ordinal -> "▲"
    PadButton.DOWN.ordinal -> "▼"
    PadButton.LEFT.ordinal -> "◀"
    PadButton.RIGHT.ordinal -> "▶"
    else -> PadButton.entries[id].name.take(6)
}

/** Capa transparente sobre el juego: cada círculo es un punto que el Joy-Con tocará. */
@Composable
fun TouchEditor(game: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val name = remember(game) {
        try {
            context.packageManager.run { getApplicationInfo(game, 0).loadLabel(this).toString() }
        } catch (_: PackageManager.NameNotFoundException) {
            game
        }
    }
    var spots by remember { mutableStateOf(PadController.profiles[game]?.touch.orEmpty()) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    var toolbarBelow by remember { mutableStateOf(false) }

    fun pick(id: Int) {
        if (id !in spots) {
            val radius = if (id >= LEFT_STICK) with(density) { STICK_RADIUS.roundToPx() } else 0
            spots = spots + (id to TouchSpot(screen.width / 2, screen.height / 2, radius))
        }
        selected = id
    }

    val pad = PadController.pad
    val pressed = pad.pressed.firstOrNull()?.ordinal
        ?: LEFT_STICK.takeIf { hypot(pad.x, pad.y) > 0.7f }
        ?: RIGHT_STICK.takeIf { hypot(pad.rx, pad.ry) > 0.7f }
    LaunchedEffect(pressed) { if (pressed != null && screen != IntSize.Zero) pick(pressed) }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).onSizeChanged { size ->
        screen = size
        // Al girar la pantalla, un círculo podría quedar fuera, donde no se puede alcanzar.
        spots = spots.mapValues { (_, spot) ->
            spot.copy(x = spot.x.coerceIn(0, size.width), y = spot.y.coerceIn(0, size.height))
        }
    }) {
        spots.forEach { (id, spot) ->
            key(id) {
                Spot(id, spot, id == selected, { selected = id }) { dx, dy ->
                    // Se lee otra vez: el gesto dura más que el círculo con el que empezó.
                    val current = spots[id] ?: return@Spot
                    spots = spots + (id to current.copy(
                        x = (current.x + dx).coerceIn(0, screen.width),
                        y = (current.y + dy).coerceIn(0, screen.height),
                    ))
                }
            }
        }

        Surface(
            Modifier.align(if (toolbarBelow) Alignment.BottomCenter else Alignment.TopCenter)
                .safeDrawingPadding().padding(8.dp).widthIn(max = 640.dp),
            RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                val id = selected?.takeIf { it in spots }
                val spot = spots[id]
                Text(
                    if (id == null || spot == null) "$name: pulsa un botón o mueve un stick del Joy-Con y arrastra su círculo."
                    else "${spotLabel(id)}: arrástralo hasta su sitio en el juego.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    if (id != null && spot != null) {
                        if (id >= LEFT_STICK) {
                            fun resize(factor: Float) {
                                val limits = with(density) { 24.dp.roundToPx()..240.dp.roundToPx() }
                                spots = spots + (id to spot.copy(radius = (spot.radius * factor).roundToInt().coerceIn(limits)))
                            }
                            TextButton({ resize(1 / 1.15f) }, Modifier.semantics { contentDescription = "Más pequeño" }) { Text("−") }
                            TextButton({ resize(1.15f) }, Modifier.semantics { contentDescription = "Más grande" }) { Text("+") }
                            FilterChip(spot.camera, { spots = spots + (id to spot.copy(camera = !spot.camera)) }, { Text("Cámara") })
                        }
                        TextButton({
                            spots = spots - id
                            selected = null
                        }) { Text("Quitar") }
                    }
                    TextButton({ toolbarBelow = !toolbarBelow }) { Text(if (toolbarBelow) "Subir panel" else "Bajar panel") }
                    TextButton(onClose) { Text("Cancelar") }
                    TextButton({
                        val profile = PadController.profiles[game] ?: KeyProfile()
                        PadController.setProfile(context, game, profile.copy(touch = spots))
                        onClose()
                    }) { Text("Guardar", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun Spot(id: Int, spot: TouchSpot, selected: Boolean, onSelect: () -> Unit, onMove: (Int, Int) -> Unit) {
    val density = LocalDensity.current
    val stick = id >= LEFT_STICK
    val radius = if (stick) spot.radius else with(density) { BUTTON_RADIUS.roundToPx() }
    val color = if (selected) NeonRed else NeonBlue
    Box(
        Modifier
            .offset { IntOffset(spot.x - radius, spot.y - radius) }
            .size(with(density) { (radius * 2).toDp() })
            .background(color.copy(alpha = if (stick) 0.25f else 0.6f), CircleShape)
            .border(2.dp, Color.White, CircleShape)
            .clickable(onClick = onSelect)
            .pointerInput(id) {
                var restX = 0f
                var restY = 0f
                detectDragGestures(onDragStart = { onSelect() }) { change, drag ->
                    change.consume()
                    // Guarda la fracción de píxel para que el círculo no se retrase respecto al dedo.
                    val x = drag.x + restX
                    val y = drag.y + restY
                    restX = x - x.roundToInt()
                    restY = y - y.roundToInt()
                    onMove(x.roundToInt(), y.roundToInt())
                }
            },
        Alignment.Center,
    ) {
        Text(spotLabel(id), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}
