package cl.jose94d.joyconlateral

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun InstructionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var notificationsDenied by remember { mutableStateOf(false) }
    fun askCode() {
        PairingReceiver.ask(context)
        openWirelessDebugging(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsDenied = !granted
        if (granted) askCode()
    }

    Page {
        Header("Instrucciones", onBack)

        Section("Prepara el teléfono", if (PadController.paired) "Ya está hecho" else "Solo se hace una vez") {
            Step(1, "Conéctate a una red Wi-Fi.")
            Step(2, "Abre Ajustes, entra en «Acerca del teléfono» y toca 7 veces «Número de compilación».")
            Step(3, "En «Opciones de desarrollador», activa «Depuración por USB» y «Depuración inalámbrica».")
            Step(4, "Pulsa el botón de abajo. Se abrirá Ajustes y recibirás una notificación.")
            Step(5, "En «Depuración inalámbrica», elige «Vincular dispositivo con código». Verás 6 números.")
            Step(6, "Sin cerrar esa ventana, desliza desde arriba y escribe los números en la notificación.")
            BigButton(if (PadController.paired) "Vincular de nuevo" else "Vincular con código") {
                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else askCode()
            }
            if (notificationsDenied) {
                Text(
                    "Sin notificaciones no puedes escribir el código. Actívalas en los ajustes de la app.",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Section("Conecta los Joy-Con") {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Row(Modifier.height(170.dp), Arrangement.spacedBy(10.dp)) {
                    JoyconArt(Side.LEFT, Mode.PAIRED, PadState(), highlightSync = true)
                    JoyconArt(Side.RIGHT, Mode.PAIRED, PadState(), highlightSync = true)
                }
                Text(
                    "Mantén pulsado el botón redondo del riel hasta que las luces se muevan. Luego elige «Joy-Con» en Bluetooth.",
                    Modifier.weight(1f),
                )
            }
            OutlinedButton(onClick = { openSettings(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { Text("Abrir Bluetooth") }
        }

        Section("Cómo sujetarlos") {
            Text("Uno, de lado", fontWeight = FontWeight.Bold)
            JoyconArt(Side.LEFT, Mode.LATERAL, PadState(), Modifier.fillMaxWidth(0.8f).align(Alignment.CenterHorizontally))
            Text("El riel va hacia arriba. SL y SR, los botones del riel, son L1 y R1.")
            Text("Dos juntos", fontWeight = FontWeight.Bold)
            Row(Modifier.height(200.dp).align(Alignment.CenterHorizontally), Arrangement.spacedBy(12.dp)) {
                JoyconArt(Side.LEFT, Mode.PAIRED, PadState())
                JoyconArt(Side.RIGHT, Mode.PAIRED, PadState())
            }
            Text("Funcionan como un solo mando, con dos sticks y gatillos.")
            Text(
                "Las letras del dibujo son las que ve el juego, como en un mando de Xbox. No siempre coinciden con las impresas.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section("Juega") {
            Step(1, "Apaga los Joy-Con: toca una vez el botón redondo del riel.")
            Step(2, "Elige «Uno, de lado» o «Dos juntos» y pulsa Iniciar.")
            Step(3, "Enciende los Joy-Con pulsando cualquier botón.")
            Step(4, "Cuando diga «Listo», abre el juego. Si ya estaba abierto, ciérralo y ábrelo otra vez.")
            Step(5, "Al terminar, vuelve aquí y pulsa Detener.")
        }

        Section("Si algo falla") {
            Text("No inicia: comprueba que haya Wi-Fi y que la depuración inalámbrica esté activada.")
            Text("Se corta al salir del Wi-Fi: activa también la «Depuración por USB».")
            Text("Se apagó un Joy-Con: pulsa uno de sus botones. No hace falta volver a iniciar.")
            Text("Un juego no responde: ciérralo, apaga y enciende los Joy-Con sin pulsar Detener, y ábrelo de nuevo.")
            Text("Reiniciaste el teléfono: solo tienes que pulsar Iniciar otra vez.")
        }
    }
}

@Composable
fun Section(title: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp)).padding(20.dp),
    Arrangement.spacedBy(14.dp),
) {
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (note != null) Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    content()
}

@Composable
private fun Step(number: Int, text: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val color = if (number % 2 == 1) NeonBlue else NeonRed
    Box(Modifier.size(28.dp).background(color, CircleShape), Alignment.Center) {
        Text("$number", color = OnNeon, fontWeight = FontWeight.Bold)
    }
    Text(text, Modifier.weight(1f).padding(top = 3.dp))
}

/** Los extras resaltan la opción en muchos teléfonos; el resto solo abre las opciones de desarrollador. */
private fun openWirelessDebugging(context: Context) {
    val key = "toggle_adb_wireless"
    openSettings(
        context,
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) }),
    )
}

/** En su propia tarea: así, al volver a la app no reaparece Ajustes. */
fun openSettings(context: Context, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
