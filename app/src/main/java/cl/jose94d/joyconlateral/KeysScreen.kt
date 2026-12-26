package cl.jose94d.joyconlateral

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Game(val id: String, val name: String, val icon: ImageBitmap, val isGame: Boolean)

/** Nombre en pantalla y, entre paréntesis, lo que lleva impreso el Joy-Con en «Dos juntos». */
private val BUTTON_NAMES = linkedMapOf(
    PadButton.A to "A (B impresa)", PadButton.B to "B (A impresa)",
    PadButton.X to "X (Y impresa)", PadButton.Y to "Y (X impresa)",
    PadButton.UP to "Arriba", PadButton.DOWN to "Abajo", PadButton.LEFT to "Izquierda", PadButton.RIGHT to "Derecha",
    PadButton.L1 to "L1 (L)", PadButton.R1 to "R1 (R)", PadButton.L2 to "L2 (ZL)", PadButton.R2 to "R2 (ZR)",
    PadButton.L3 to "Pulsar stick izquierdo", PadButton.R3 to "Pulsar stick derecho",
    PadButton.START to "Start (+)", PadButton.SELECT to "Select (−)", PadButton.HOME to "Home",
    PadButton.CAPTURE to "Captura",
)

@Composable
fun KeysScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val games by produceState<List<Game>?>(null) { value = withContext(Dispatchers.IO) { installedGames(context) } }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(selected != null) { selected = null }

    val id = selected
    if (id == null) {
        GameList(games, onBack) { selected = it }
    } else {
        ProfileEditor(id, games?.find { it.id == id }?.name ?: id) { selected = null }
    }
}

@Composable
private fun GameList(games: List<Game>?, onBack: () -> Unit, onSelect: (String) -> Unit) = Page {
    Header("Teclas por juego", onBack)
    Text("Elige un juego para que los botones del Joy-Con envíen teclas en él. Se aplica solo al abrirlo.")
    if (games == null) {
        CircularProgressIndicator()
        return@Page
    }
    val profiles = PadController.profiles
    val (configured, rest) = games.partition { it.id in profiles }
    val (others, apps) = rest.partition { it.isGame }
    listOf("Configurados" to configured, "Juegos" to others, "Otras apps" to apps).forEach { (title, list) ->
        if (list.isNotEmpty()) Section(title) {
            list.forEach { game ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onSelect(game.id) },
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Image(game.icon, null, Modifier.size(36.dp))
                    Text(game.name, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ProfileEditor(id: String, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val profile = PadController.profiles[id] ?: KeyProfile()
    var editing by rememberSaveable { mutableStateOf<PadButton?>(null) }
    fun save(changed: KeyProfile) = PadController.setProfile(context, id, changed.takeIf { !it.isEmpty })

    // Pulsar un botón del Joy-Con abre su lista, sin tener que saber cómo se llama.
    val pressed = PadController.pad.pressed.firstOrNull()
    LaunchedEffect(pressed) { if (editing == null && pressed != null) editing = pressed }

    Page {
        Header(name, onBack)
        Text(
            if (PadController.phase == Phase.ACTIVE) "Pulsa un botón del Joy-Con o tócalo en la lista."
            else "Toca un botón de la lista. Con el mando iniciado también puedes pulsarlo en el Joy-Con.",
        )
        Section("Sticks") {
            StickChoice("Izquierdo", profile.left) { save(profile.copy(left = it)) }
            StickChoice("Derecho (en «Dos juntos»)", profile.right) { save(profile.copy(right = it)) }
        }
        Section("Botones") {
            BUTTON_NAMES.forEach { (button, label) ->
                val key = profile.keys[button]
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { editing = button },
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Text(label, Modifier.weight(1f))
                    Text(
                        if (button.ordinal in profile.touch) "Toca la pantalla" else KEY_LABELS[key] ?: normalLabel(button),
                        color = if (key == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (key == null) null else FontWeight.Bold,
                    )
                }
            }
        }
        if (profile.usesKeys) TextButton(onClick = { save(KeyProfile(touch = profile.touch)) }) { Text("Quitar todas las teclas") }
        Text(
            "Solo funciona en juegos que aceptan teclado.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    editing?.let { button ->
        KeyDialog(BUTTON_NAMES.getValue(button), normalLabel(button), profile.keys[button], { editing = null }) { key ->
            save(profile.copy(keys = if (key == null) profile.keys - button else profile.keys + (button to key)))
            editing = null
        }
    }
}

private fun normalLabel(button: PadButton) = if (button == PadButton.CAPTURE) "Nada" else "Botón normal"

@Composable
private fun StickChoice(label: String, selected: StickMode, onSelect: (StickMode) -> Unit) = Column {
    Text(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StickMode.entries.forEach { mode ->
            FilterChip(selected == mode, { onSelect(mode) }, { Text(mode.label) })
        }
    }
}

@Composable
private fun KeyDialog(title: String, normal: String, selected: Int?, onDismiss: () -> Unit, onSelect: (Int?) -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        title = { Text(title) },
        text = {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected == null, { onSelect(null) }, { Text(normal) })
                    KEY_LABELS.forEach { (key, label) -> FilterChip(selected == key, { onSelect(key) }, { Text(label) }) }
                }
            }
        },
    )

private fun installedGames(context: Context): List<Game> {
    val packages = context.packageManager
    return packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map {
            Game(
                it.packageName, it.loadLabel(packages).toString(), it.loadIcon(packages).toBitmap(96, 96).asImageBitmap(),
                it.category == ApplicationInfo.CATEGORY_GAME,
            )
        }
        .sortedBy { it.name.lowercase() }
}
