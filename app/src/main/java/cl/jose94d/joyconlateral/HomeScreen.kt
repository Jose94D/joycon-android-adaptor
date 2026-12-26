package cl.jose94d.joyconlateral

import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

@Composable
fun HomeScreen(onInstructions: () -> Unit, onKeys: () -> Unit, onAbout: () -> Unit) {
    val pad = PadController
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Page(if (wide) 960.dp else 520.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Title("Joy-Con lateral")
            FilledTonalIconButton(onAbout, Modifier.semantics { contentDescription = "Acerca de" }) {
                Text("i", Modifier.clearAndSetSemantics {}, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            }
        }
        if (wide) { // Lado a lado: en horizontal, Iniciar quedaría fuera de la vista bajo el dibujo.
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    Art(pad, 160.dp)
                    ModePicker(pad)
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    Status(pad)
                    MainButton(pad, onInstructions)
                    Options(pad, onInstructions, onKeys)
                }
            }
        } else {
            Art(pad, 240.dp)
            ModePicker(pad)
            Status(pad)
            MainButton(pad, onInstructions)
            Options(pad, onInstructions, onKeys)
        }
        if (pad.phase == Phase.ACTIVE) Diagnostics(pad)
    }
}

@Composable
private fun Art(pad: PadController, height: Dp) = Hero {
    Crossfade(pad.mode, label = "modo") { mode ->
        Box(Modifier.fillMaxWidth().padding(20.dp).height(height), Alignment.Center) {
            val side = pad.connected.firstOrNull()?.side ?: Side.LEFT
            ModeArt(mode, side, pad.pad, if (mode == Mode.LATERAL) Modifier.fillMaxWidth() else Modifier.height(height))
        }
    }
}

@Composable
private fun ModePicker(pad: PadController) {
    val context = LocalContext.current
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(Mode.LATERAL to "Uno, de lado", Mode.PAIRED to "Dos juntos").forEachIndexed { index, (mode, label) ->
            SegmentedButton(
                selected = pad.mode == mode,
                onClick = { pad.selectMode(context, mode) },
                shape = SegmentedButtonDefaults.itemShape(index, 2),
                enabled = pad.phase == Phase.STOPPED,
                colors = SegmentedButtonDefaults.colors(
                    disabledActiveContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    disabledActiveContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) { Text(label) }
        }
    }
}

@Composable
private fun MainButton(pad: PadController, onInstructions: () -> Unit) {
    val context = LocalContext.current
    when (pad.phase) {
        Phase.STOPPED -> if (pad.paired) BigButton("Iniciar") { pad.start(context) } else BigButton("Preparar el teléfono", onClick = onInstructions)
        Phase.STARTING -> BigButton("Iniciando…", enabled = false) {}
        Phase.ACTIVE -> BigButton("Detener", color = NeonRed) { pad.stop(context) }
    }
}

@Composable
private fun Options(pad: PadController, onInstructions: () -> Unit, onKeys: () -> Unit) = Card {
    OverlaySwitch(pad)
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Option("Teclas por juego", "Para juegos que se manejan con teclado.", onKeys)
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Option("Instrucciones", "Cómo preparar el teléfono y sujetar los Joy-Con.", onInstructions)
}

@Composable
private fun Option(title: String, text: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(16.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    OptionText(title, text, Modifier.weight(1f))
    Text("›", Modifier.clearAndSetSemantics {}, MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun OptionText(title: String, text: String, modifier: Modifier) = Column(modifier) {
    Text(title, fontWeight = FontWeight.Bold)
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun OverlaySwitch(pad: PadController) {
    val context = LocalContext.current
    fun toggle(on: Boolean) {
        pad.setOverlay(context, on)
        if (on && !GameOverlay.allowed(context)) {
            openSettings(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri()))
        }
    }
    Row(
        Modifier.fillMaxWidth().toggleable(pad.overlay, role = Role.Switch, onValueChange = ::toggle).padding(16.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        OptionText(
            "Controles sobre el juego",
            "Para juegos táctiles: abre el juego y toca el botón flotante para colocar los controles.",
            Modifier.weight(1f),
        )
        Switch(pad.overlay, null)
    }
}

@Composable
private fun Status(pad: PadController) {
    val noDriver = pad.connected.any { !it.nintendoDriver }
    val (color, text) = when {
        pad.message != null -> MaterialTheme.colorScheme.error to pad.message!!
        pad.phase == Phase.STARTING -> NeonBlue to "Creando el mando. Tarda unos segundos."
        noDriver -> MaterialTheme.colorScheme.error to
            "Tu teléfono no trae el controlador de Nintendo: veo los botones, pero no puedo crear el mando."
        pad.missing != null -> NeonBlue to pad.missing!!
        pad.phase == Phase.ACTIVE -> Color(0xFF3FB950) to
            "Listo: ${pad.connected.joinToString(" y ") { it.name }}. Ya puedes abrir el juego."
        !pad.paired -> MaterialTheme.colorScheme.outline to "Falta preparar el teléfono. Solo se hace una vez."
        else -> MaterialTheme.colorScheme.outline to "Pulsa Iniciar y después enciende tus Joy-Con."
    }
    Row(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(16.dp)).padding(16.dp),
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
fun Page(maxWidth: Dp = 520.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxWidth).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(16.dp)) {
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
fun Header(title: String, onBack: () -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Title(title, Modifier.weight(1f))
        TextButton(onClick = onBack) { Text("Volver") }
    }

/** Texto oscuro sobre los colores vivos de los Joy-Con: el blanco no se leería bien. */
@Composable
fun BigButton(text: String, enabled: Boolean = true, color: Color = NeonBlue, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().height(56.dp), enabled, RoundedCornerShape(16.dp),
    ButtonDefaults.buttonColors(containerColor = color, contentColor = OnNeon),
) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), MaterialTheme.colorScheme.surfaceContainer) { Column(content = content) }

/** Fondo de las ilustraciones, del azul de un Joy-Con al rojo del otro. */
@Composable
fun Hero(content: @Composable () -> Unit) = Box(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .background(Brush.linearGradient(listOf(NeonBlue.copy(alpha = 0.28f), NeonRed.copy(alpha = 0.28f)))),
) { content() }
