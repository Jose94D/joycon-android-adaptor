package cl.jose94d.joyconlateral

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.util.Log
import kotlin.concurrent.thread

private const val CHANNEL = "pairing"
private const val NOTIFICATION_ID = 1
private const val KEY_CODE = "code"

/**
 * El código se escribe en una notificación porque Android lo cambia al salir de Ajustes.
 */
class PairingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.filter(Char::isDigit)?.toString()
        if (code?.length != 6) return ask(context, "El código tiene 6 números. Inténtalo otra vez.")

        val pending = goAsync()
        thread {
            try {
                AdbStarter(context).pairWithCode(code)
                PadController.setPaired(context, true)
                val open = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                )
                notify(context, "Teléfono vinculado", "Toca aquí para volver y empezar a jugar.") { setContentIntent(open) }
            } catch (e: Exception) { // pair() declara Exception
                Log.w("PairingReceiver", "Falló la vinculación", e)
                ask(context, "No se pudo vincular. Revisa que el código siga en pantalla y escríbelo otra vez.")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun ask(context: Context, text: String = "Escribe aquí los 6 números que muestra Ajustes.") {
            val reply = PendingIntent.getBroadcast(
                context, 0, Intent(context, PairingReceiver::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, // RemoteInput necesita MUTABLE
            )
            val action = Notification.Action.Builder(
                Icon.createWithResource(context, R.drawable.ic_notification), "Escribir código", reply,
            ).addRemoteInput(RemoteInput.Builder(KEY_CODE).setLabel("Código de 6 números").build()).build()
            notify(context, "Vincular con código", text) { addAction(action) }
        }

        private fun notify(context: Context, title: String, text: String, extra: Notification.Builder.() -> Unit) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Vinculación", NotificationManager.IMPORTANCE_HIGH),
            )
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .apply(extra)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }
}
