package cl.jose94d.joyconlateral

import android.annotation.SuppressLint
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.io.IOException
import java.lang.reflect.InvocationTargetException

private const val INJECT_ASYNC = 0

/** Toca la pantalla como si fueran dedos. Necesita uid shell. */
@SuppressLint("PrivateApi")
class TouchInjector {
    private val manager: Any
    private val inject: java.lang.reflect.Method
    private var downTime = 0L

    init {
        val type = try {
            Class.forName("android.hardware.input.InputManagerGlobal") // Android 14 o superior
        } catch (_: ClassNotFoundException) {
            Class.forName("android.hardware.input.InputManager")
        }
        manager = type.getMethod("getInstance").invoke(null)!!
        inject = type.getMethod("injectInputEvent", InputEvent::class.java, Int::class.java)
    }

    fun send(action: TouchAction) {
        val fingers = action.fingers
        val index = fingers.indexOfFirst { it.id == action.id } shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        val first = fingers.size == 1
        val code = when (action.kind) {
            TouchKind.DOWN -> if (first) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN or index
            TouchKind.MOVE -> MotionEvent.ACTION_MOVE
            TouchKind.UP -> if (first) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP or index
        }
        val accepted = inject(code, fingers)
        if (accepted || code != MotionEvent.ACTION_DOWN) return
        // Si el servicio anterior murió con un dedo apoyado, Android aún lo espera y rechaza los nuevos.
        // shortcut: solo suelta un dedo; si quedaron varios, hay que reiniciar el teléfono.
        for (id in 0..RIGHT_STICK) {
            if (inject(MotionEvent.ACTION_CANCEL, listOf(Finger(id, 0, 0)))) break
        }
        if (!inject(code, fingers)) throw IOException("Android rechaza los toques simulados. Reinicia el teléfono.")
    }

    /** Devuelve si Android aceptó el toque. */
    private fun inject(code: Int, fingers: List<Finger>): Boolean {
        val now = SystemClock.uptimeMillis()
        if (code == MotionEvent.ACTION_DOWN || code == MotionEvent.ACTION_CANCEL) downTime = now
        val properties = Array(fingers.size) {
            MotionEvent.PointerProperties().apply {
                id = fingers[it].id
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(fingers.size) {
            MotionEvent.PointerCoords().apply {
                x = fingers[it].x.toFloat()
                y = fingers[it].y.toFloat()
                pressure = 1f
                size = 1f
            }
        }
        val event = MotionEvent.obtain(
            downTime, now, code, fingers.size, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        try {
            return inject.invoke(manager, event, INJECT_ASYNC) as Boolean
        } catch (e: InvocationTargetException) {
            throw IOException(
                "El teléfono no permite simular toques. Si es Xiaomi, activa «Depuración USB (ajustes de seguridad)» " +
                    "en Opciones de desarrollador.",
                e,
            )
        } finally {
            event.recycle()
        }
    }
}
