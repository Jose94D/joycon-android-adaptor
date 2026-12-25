package cl.jose94d.joyconlateral

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(onInstructions: () -> Unit) {
    val context = LocalContext.current
    val pad = PadController
    val stopped = pad.phase == Phase.STOPPED

    Page {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Title("Joy-Con lateral")
            TextButton(onClick = onInstructions) { Text("Instrucciones") }
        }

        Crossfade(pad.mode, label = "modo") { mode ->
            Box(Modifier.fillMaxWidth().height(260.dp), Alignment.Center) {
                val side = pad.connected.firstOrNull()?.side ?: Side.LEFT
                ModeArt(
                    mode, side, pad.pad,
                    if (mode == Mode.LATERAL) Modifier.fillMaxWidth() else Modifier.height(260.dp),
                )
            }
        }

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(Mode.LATERAL to "Uno, de lado", Mode.PAIRED to "Dos juntos").forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = pad.mode == mode,
                    onClick = { pad.selectMode(context, mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    enabled = stopped,
                    colors = SegmentedButtonDefaults.colors(
                        disabledActiveContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        disabledActiveContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) { Text(label) }
            }
        }

        Status(pad)

        if (!pad.paired && stopped) {
            BigButton("Preparar el teléfono", onInstructions)
        } else {
            when (pad.phase) {
                Phase.STOPPED -> BigButton("Iniciar") { pad.start(context) }
                Phase.STARTING -> BigButton("Iniciando…", enabled = false) {}
                Phase.ACTIVE -> BigButton("Detener") { pad.stop(context) }
            }
        }

        if (pad.phase == Phase.ACTIVE) Diagnostics(pad)
    }
}

@Composable
private fun Status(pad: PadController) {
    val noDriver = pad.connected.any { !it.nintendoDriver }
    val (color, text) = when {
        pad.message != null -> MaterialTheme.colorScheme.error to pad.message!!
        pad.phase == Phase.STARTING -> NeonBlue to "Buscando tus Joy-Con. Tarda unos segundos."
        noDriver -> MaterialTheme.colorScheme.error to
            "Tu teléfono no trae el controlador de Nintendo: veo los botones, pero no puedo crear el mando."
        pad.phase == Phase.ACTIVE -> Color(0xFF3FB950) to
            "Listo: ${pad.connected.joinToString(" y ") { it.name }}. Ya puedes abrir el juego."
        !pad.paired -> MaterialTheme.colorScheme.outline to "Falta preparar el teléfono. Solo se hace una vez."
        else -> MaterialTheme.colorScheme.outline to "Conecta tus Joy-Con por Bluetooth y pulsa Iniciar."
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        if (pad.phase == Phase.STARTING) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
            Box(Modifier.size(12.dp).background(color, CircleShape))
        }
        Text(text)
    }
}

/** Para saber si un botón que falla no llega al teléfono, no está mapeado o lo ignora el juego. */
@Composable
private fun Diagnostics(pad: PadController) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) { Text(if (open) "Ocultar detalles" else "Un botón no funciona") }
    if (!open) return
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp)).padding(16.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Text("Lo que ve el juego: " + pad.pad.pressed.sorted().joinToString().ifEmpty { "ningún botón" })
        Text(
            "Izq %.2f, %.2f   Der %.2f, %.2f".format(pad.pad.x, pad.pad.y, pad.pad.rx, pad.pad.ry),
            fontFamily = FontFamily.Monospace,
        )
        Text("Lo que envían los Joy-Con")
        Text(
            pad.rawEvents.joinToString("\n") { "%s %s %04x %d".format(it.side, if (it.type == EV_KEY) "KEY" else "ABS", it.code, it.value) }
                .ifEmpty { "Pulsa un botón" },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** Columna centrada y con desplazamiento, para que también sirva en horizontal. */
@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 520.dp).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(20.dp)) {
            content()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
)

@Composable
fun BigButton(text: String, onClick: () -> Unit) = BigButton(text, true, onClick)

@Composable
fun BigButton(text: String, enabled: Boolean, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().height(56.dp), enabled, RoundedCornerShape(16.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
