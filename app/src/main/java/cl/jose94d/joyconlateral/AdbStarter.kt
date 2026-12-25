package cl.jose94d.joyconlateral

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.sun.security.x509.AlgorithmId
import android.sun.security.x509.CertificateAlgorithmId
import android.sun.security.x509.CertificateSerialNumber
import android.sun.security.x509.CertificateValidity
import android.sun.security.x509.CertificateVersion
import android.sun.security.x509.CertificateX509Key
import android.sun.security.x509.X500Name
import android.sun.security.x509.X509CertImpl
import android.sun.security.x509.X509CertInfo
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.android.AdbMdns
import java.io.File
import java.io.IOException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

private const val ADB_WIFI_ENABLED = "adb_wifi_enabled" // Settings.Global, oculta
private const val DONE = "joycon-listo"
private const val PROCESS_NAME = "joycon_lateral_pad"

/** Habla con el ADB del propio teléfono para arrancar [PadServer] con permisos de shell. */
class AdbStarter(context: Context) : AbsAdbConnectionManager() {
    private val app = context.applicationContext
    private val identity = loadIdentity(app)

    init {
        api = Build.VERSION.SDK_INT
        setTimeout(10, TimeUnit.SECONDS)
    }

    override fun getPrivateKey(): PrivateKey = identity.first
    override fun getCertificate(): Certificate = identity.second
    override fun getDeviceName() = "Joy-Con lateral"

    /** Requiere que Ajustes esté mostrando el código de vinculación. */
    fun pairWithCode(code: String) {
        val found = ArrayBlockingQueue<Pair<String, Int>>(1)
        val mdns = AdbMdns(app, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { host, port ->
            if (host != null && port > 0) found.offer(host.hostAddress!! to port)
        }
        mdns.start()
        val (host, port) = try {
            found.poll(6, TimeUnit.SECONDS)
        } finally {
            mdns.stop()
        } ?: throw IOException("No encontré la ventana del código. Déjala abierta en Ajustes e inténtalo otra vez.")
        pair(host, port, code)
    }

    fun launch(port: Int, token: String, mode: Mode) {
        val turnedOn = turnOnWirelessDebugging()
        try {
            try {
                connectTls(app, 12_000)
            } catch (e: InterruptedException) { // Así avisa la biblioteca cuando se agota el tiempo.
                throw IOException("No encontré la depuración inalámbrica. Actívala y comprueba que haya Wi-Fi.", e)
            }
            val grant = "pm grant ${app.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}; "
            shell(
                (if (canWriteSettings()) "" else grant) +
                    // Los corchetes evitan que pkill se encuentre a sí mismo.
                    "pkill -f '^[${PROCESS_NAME.first()}]${PROCESS_NAME.drop(1)}'; " +
                    // Al cerrarse esta consola, adbd manda SIGHUP: trap protege al servicio hasta que setsid lo separa.
                    "trap '' HUP; CLASSPATH='${app.applicationInfo.sourceDir}' setsid app_process /system/bin " +
                    "--nice-name=$PROCESS_NAME ${javaClass.`package`!!.name}.PadServerMain $port $token $mode " +
                    "</dev/null >/dev/null 2>&1 & sleep 1",
            )
        } finally {
            disconnect()
            // Si la depuración USB está apagada, cerrar la inalámbrica detendría adbd y con él el mando.
            if (turnedOn && global(Settings.Global.ADB_ENABLED) == 1) {
                Settings.Global.putInt(app.contentResolver, ADB_WIFI_ENABLED, 0)
            }
        }
    }

    private fun turnOnWirelessDebugging(): Boolean {
        if (global(ADB_WIFI_ENABLED) == 1 || !canWriteSettings()) return false
        return Settings.Global.putInt(app.contentResolver, ADB_WIFI_ENABLED, 1)
    }

    private fun global(name: String) = Settings.Global.getInt(app.contentResolver, name, 0)

    private fun canWriteSettings() =
        app.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /**
     * Lee solo hasta [DONE]: si el comando cierra antes de que se lean sus datos, libadb 3.1.1 espera para siempre.
     * Tampoco ve abrirse un comando instantáneo, así que todos deben durar algo.
     */
    private fun shell(command: String) {
        val output = StringBuilder()
        val buffer = ByteArray(256)
        try {
            val input = openStream("shell:$command\necho $DONE").openInputStream()
            while (DONE !in output) output.append(String(buffer, 0, input.read(buffer).coerceAtLeast(0)))
        } catch (e: IOException) {
            throw IOException("Se cortó la conexión con el teléfono. Inténtalo otra vez.", e)
        }
    }
}

/** La clave da acceso ADB al teléfono: se queda en el almacenamiento privado y fuera de las copias. */
private fun loadIdentity(context: Context): Pair<PrivateKey, Certificate> {
    val keyFile = File(context.noBackupFilesDir, "adb.key")
    val certFile = File(context.noBackupFilesDir, "adb.crt")
    if (!certFile.exists()) {
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=Joy-Con lateral")
        val info = X509CertInfo().apply {
            set("version", CertificateVersion(CertificateVersion.V3))
            set("serialNumber", CertificateSerialNumber(1))
            set("algorithmID", CertificateAlgorithmId(AlgorithmId.get("SHA256withRSA")))
            set("subject", android.sun.security.x509.CertificateSubjectName(name))
            set("issuer", android.sun.security.x509.CertificateIssuerName(name))
            set("key", CertificateX509Key(keys.public))
            set("validity", CertificateValidity(Date(0), Date(4_102_444_800_000))) // hasta 2100
        }
        val certificate = X509CertImpl(info).apply { sign(keys.private, "SHA256withRSA") }
        keyFile.writeBytes(keys.private.encoded)
        certFile.writeBytes(certificate.encoded) // Al final: su existencia indica que la clave está completa.
    }
    return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes())) to
        certFile.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
}
