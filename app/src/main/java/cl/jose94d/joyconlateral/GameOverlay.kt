package cl.jose94d.joyconlateral

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.abs

/**
 * Botón flotante sobre el juego y, al tocarlo, el editor de controles. Usar desde el hilo principal.
 * Ninguna de las dos ventanas toma el foco: si lo hiciera, muchos juegos se pondrían en pausa.
 */
// shortcut: sin servicio en primer plano; si algún teléfono cierra la app y se lleva el botón, añadir uno.
@SuppressLint("StaticFieldLeak") // Siempre con el contexto de la aplicación
object GameOverlay {
    private var bubble: View? = null
    private var editor: EditorWindow? = null

    fun allowed(context: Context) = Settings.canDrawOverlays(context)

    fun show(app: Context) {
        if (bubble != null || !allowed(app)) return
        val density = app.resources.displayMetrics.density
        val params = params((48 * density).toInt(), (48 * density).toInt()).apply { y = (120 * density).toInt() }
        bubble = createBubble(app, params, (12 * density).toInt()).also { windows(app).addView(it, params) }
    }

    fun hide(app: Context) {
        closeEditor(app)
        bubble?.let { windows(app).removeView(it) }
        bubble = null
    }

    private fun edit(app: Context) {
        val game = PadController.game
        if (game == null) {
            Toast.makeText(app, "Abre primero un juego.", Toast.LENGTH_SHORT).show()
            return
        }
        bubble?.visibility = View.GONE
        PadController.watch(Watch.EDITING)
        editor = EditorWindow(app, game) { closeEditor(app) }.also {
            windows(app).addView(it.view, params(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
    }

    private fun closeEditor(app: Context) {
        val current = editor ?: return
        editor = null
        windows(app).removeView(current.view)
        current.close()
        bubble?.visibility = View.VISIBLE
        PadController.watch(Watch.QUIET)
    }

    private fun windows(app: Context) = app.getSystemService(WindowManager::class.java)

    private fun params(width: Int, height: Int) = LayoutParams(
        width, height, LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        // Cubre también la cámara y las barras: las posiciones deben coincidir con las de la pantalla.
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
    }

    @SuppressLint("ClickableViewAccessibility") // Un toque sin arrastre llama a performClick
    private fun createBubble(app: Context, params: LayoutParams, padding: Int) = ImageView(app).apply {
        setImageResource(R.drawable.ic_notification)
        setPadding(padding, padding, padding, padding)
        contentDescription = "Colocar controles"
        alpha = 0.6f
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFF20242A.toInt())
        }
        setOnClickListener { edit(app) }
        val slop = ViewConfiguration.get(app).scaledTouchSlop
        var startX = 0f
        var startY = 0f
        var fromX = 0
        var fromY = 0
        var dragged = false
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    fromX = params.x
                    fromY = params.y
                    dragged = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (abs(dx) > slop || abs(dy) > slop) dragged = true
                    if (dragged) {
                        params.x = fromX + dx.toInt()
                        params.y = fromY + dy.toInt()
                        windows(app).updateViewLayout(view, params)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragged) view.performClick()
            }
            true
        }
    }

    /** Compose necesita un ciclo de vida, que fuera de una Activity hay que darle a mano. */
    private class EditorWindow(app: Context, game: String, onClose: () -> Unit) : SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = saved.savedStateRegistry

        val view = ComposeView(app)

        init {
            saved.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
            view.setViewTreeLifecycleOwner(this as LifecycleOwner)
            view.setViewTreeSavedStateRegistryOwner(this)
            view.setContent { AppTheme { TouchEditor(game, onClose) } }
        }

        fun close() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}
