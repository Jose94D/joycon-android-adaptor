# Joy-Con lateral

App Android para jugar en el celular con Joy-Con de Switch 1. Crea un mando virtual que los juegos ven como un Xbox 360 y bloquea la entrada original de los Joy-Con. No necesita root ni Shizuku.

## Modos
- **Uno, de lado:** izquierdo o derecho, horizontal y con el riel hacia arriba. SL/SR son L1/R1.
- **Dos juntos:** se comportan como un solo mando completo.

Los botones siguen la posición de un mando Xbox, no la letra impresa.

## Usar
Requiere Android 11 o superior y un kernel con el driver `hid-nintendo`. Sin ese driver, la app solo muestra los eventos.

1. Descarga el APK desde [Releases](../../releases) e instálalo. Para compilarlo tú: `.\gradlew installDebug`.
2. Abre la app y sigue «Instrucciones» para vincular el teléfono (una sola vez).
3. Elige un modo, pulsa «Iniciar» y abre el juego.

## Cómo funciona
- `AdbStarter`: se conecta por depuración inalámbrica al ADB del propio teléfono y lanza `PadServer` con `app_process`. La primera vez se concede `WRITE_SECURE_SETTINGS`, para encender esa depuración al iniciar y apagarla después.
- `PadServer`: proceso con uid shell. Lee `/dev/input`, bloquea los Joy-Con (`EVIOCGRAB`) y crea el mando con `/dev/uhid`. Sigue vivo aunque se cierre la app.
- `PadController`: estado de la app. Habla con `PadServer` por un socket local protegido con un token.

La clave ADB se guarda en el almacenamiento privado de la app. Para revocarla: Ajustes > Opciones de desarrollador > Revocar autorizaciones.

## Límites
- Si `adbd` se reinicia, el mando se detiene. Con la «Depuración por USB» activada, perder el Wi-Fi no debería reiniciarlo.
- Hace falta Wi-Fi para iniciar, no para jugar.

## Tests
`.\gradlew testDebugUnitTest`

## Pendiente
1. Validar con un teléfono y Joy-Con reales.
2. Mapeo táctil para juegos sin soporte de mando.
