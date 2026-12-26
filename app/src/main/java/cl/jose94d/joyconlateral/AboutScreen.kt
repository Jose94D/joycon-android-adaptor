package cl.jose94d.joyconlateral

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val PROFILE = "https://github.com/Jose94D"
private const val REPO = "$PROFILE/joycon-android-adaptor"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    LaunchedEffect(Unit) { Updater.check(context) }
    fun open(url: String) {
        try {
            links.openUri(url)
        } catch (_: IllegalArgumentException) {
            // Un teléfono sin navegador no tiene con qué abrirlo.
        }
    }

    Page {
        Header("Acerca de", onBack)
        Hero {
            Column(
                Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
            ) {
                Row(Modifier.height(150.dp).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                    JoyconArt(Side.LEFT, Mode.PAIRED, PadState())
                    JoyconArt(Side.RIGHT, Mode.PAIRED, PadState())
                }
                Text("Joy-Con lateral", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Tus Joy-Con, listos para jugar en el teléfono.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
        AboutCard("Versión", Updater.installed(context))
        UpdateCard()
        AboutCard("Desarrollador", "Joseph (Jose94D)") { PillButton("Perfil") { open(PROFILE) } }
        AboutCard("Repositorio", REPO.removePrefix("https://")) { PillButton("Abrir") { open(REPO) } }
        Text(
            "App independiente, sin relación con Nintendo. Joy-Con es una marca de Nintendo.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Estado de la actualización y el botón que corresponde a cada momento; debajo, las novedades. */
@Composable
private fun UpdateCard() {
    val context = LocalContext.current
    val step = Updater.step
    val version = Updater.release?.version.orEmpty()
    val status = when (step) {
        Updater.Step.Checking -> "Buscando…"
        Updater.Step.UpToDate -> "Tienes la última versión"
        Updater.Step.Unpublished -> "Aún no hay versiones públicas"
        Updater.Step.CheckFailed -> "No se pudo revisar. ¿Hay internet?"
        Updater.Step.Available -> "Disponible: $version"
        Updater.Step.Downloading -> "Descargando la versión $version…"
        Updater.Step.DownloadFailed -> "No se pudo descargar. Revisa tu conexión."
        Updater.Step.Ready -> "Versión $version lista para instalar"
    }
    AboutCard("Actualizaciones", status, below = {
        if (step == Updater.Step.Downloading) LinearProgressIndicator({ Updater.progress }, Modifier.fillMaxWidth(), NeonBlue)
        val notes = releaseNotes(Updater.release?.body.orEmpty())
        if (notes.isNotEmpty() && step >= Updater.Step.Available) {
            Text("Novedades", fontWeight = FontWeight.Bold)
            Text(notes, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }) {
        when (step) {
            Updater.Step.UpToDate, Updater.Step.Unpublished, Updater.Step.CheckFailed -> PillButton("Revisar") { Updater.check(context) }
            Updater.Step.Available -> PillButton("Actualizar", true) { Updater.download(context) }
            Updater.Step.DownloadFailed -> PillButton("Reintentar", true) { Updater.download(context) }
            Updater.Step.Ready -> PillButton("Instalar", true) { Updater.install(context) }
            else -> {}
        }
    }
}

/** Tarjeta con un dato, un botón a la derecha y, si hace falta, algo más debajo. */
@Composable
private fun AboutCard(label: String, value: String, below: @Composable () -> Unit = {}, action: @Composable () -> Unit = {}) = Card {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Text(value, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge)
            }
            action()
        }
        below()
    }
}

@Composable
private fun PillButton(text: String, primary: Boolean = false, onClick: () -> Unit) =
    if (primary) Button(onClick, colors = ButtonDefaults.buttonColors(NeonBlue, OnNeon)) { Text(text, fontWeight = FontWeight.Bold) }
    else OutlinedButton(onClick) { Text(text) }
