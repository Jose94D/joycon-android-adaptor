package cl.jose94d.joyconlateral

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private const val DEAD_ZONE = 0.15f
private const val CAMERA_RADII_PER_SECOND = 4

// Los botones usan su ordinal como identificador; los sticks, estos.
val LEFT_STICK = PadButton.entries.size
val RIGHT_STICK = LEFT_STICK + 1

/**
 * Dónde tocar, en píxeles de la pantalla. Los sticks arrastran el dedo hasta [radius].
 * Con [camera], en vez de quedarse en el borde, el dedo sigue deslizándose: así giran la vista los juegos en 3D.
 */
data class TouchSpot(val x: Int, val y: Int, val radius: Int = 0, val camera: Boolean = false)

data class Finger(val id: Int, val x: Int, val y: Int)

enum class TouchKind { DOWN, MOVE, UP }

/** [fingers] son todos los apoyados, incluido el que se levanta. En MOVE, [id] no importa. */
data class TouchAction(val kind: TouchKind, val id: Int, val fingers: List<Finger>)

/** Convierte el estado del mando en dedos que se apoyan, se mueven y se levantan. */
class TouchTracker(private val emit: (TouchAction) -> Unit) {
    private val fingers = LinkedHashMap<Int, Finger>()
    private var cameraX = 0f
    private var cameraY = 0f

    val active get() = fingers.isNotEmpty()

    /** [seconds]: tiempo desde la última llamada periódica, o 0 si solo cambió el mando. */
    fun update(spots: Map<Int, TouchSpot>, state: PadState, seconds: Float) {
        val targets = LinkedHashMap<Int, Finger>()
        for ((id, spot) in spots) {
            val finger = when (id) {
                LEFT_STICK -> stick(id, spot, state.x, state.y, seconds)
                RIGHT_STICK -> stick(id, spot, state.rx, state.ry, seconds)
                else -> if (PadButton.entries[id] in state.pressed) Finger(id, spot.x, spot.y) else null
            }
            if (finger != null) targets[id] = finger
        }

        (fingers.keys - targets.keys).forEach { id ->
            emit(TouchAction(TouchKind.UP, id, fingers.values.toList()))
            fingers.remove(id)
        }
        (targets.keys - fingers.keys).forEach { id ->
            // Se apoya siempre en el centro: muchos juegos toman ese punto como el reposo del stick.
            fingers[id] = Finger(id, spots.getValue(id).x, spots.getValue(id).y)
            emit(TouchAction(TouchKind.DOWN, id, fingers.values.toList()))
        }
        if (fingers.any { (id, finger) -> finger != targets[id] }) {
            targets.forEach { (id, finger) -> fingers[id] = finger }
            emit(TouchAction(TouchKind.MOVE, 0, fingers.values.toList()))
        }
    }

    private fun stick(id: Int, spot: TouchSpot, x: Float, y: Float, seconds: Float): Finger? {
        val tilt = hypot(x, y)
        if (tilt < DEAD_ZONE) {
            if (spot.camera) resetCamera()
            return null
        }
        if (!spot.camera) {
            val scale = spot.radius / max(tilt, 1f) // Las diagonales no se salen del círculo.
            return Finger(id, spot.x + (x * scale).roundToInt(), spot.y + (y * scale).roundToInt())
        }
        cameraX += x * spot.radius * CAMERA_RADII_PER_SECOND * seconds
        cameraY += y * spot.radius * CAMERA_RADII_PER_SECOND * seconds
        if (hypot(cameraX, cameraY) > spot.radius) { // Levanta el dedo y vuelve a empezar desde el centro.
            resetCamera()
            return null
        }
        return Finger(id, spot.x + cameraX.roundToInt(), spot.y + cameraY.roundToInt())
    }

    // shortcut: un solo recorrido de cámara, separar por stick si alguien usa los dos como cámara.
    private fun resetCamera() {
        cameraX = 0f
        cameraY = 0f
    }
}
