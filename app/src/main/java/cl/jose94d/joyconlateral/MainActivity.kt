package cl.jose94d.joyconlateral

import android.os.Bundle
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize()) {
                    var instructions by rememberSaveable { mutableStateOf(false) }
                    BackHandler(instructions) { instructions = false }
                    if (instructions) InstructionsScreen { instructions = false } else HomeScreen { instructions = true }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        PadController.onStart(this)
    }

    override fun onStop() {
        PadController.onStop()
        super.onStop()
    }

    /** Con el mando activo, sus botones no deben pulsar los de esta pantalla. */
    private fun isPad(event: InputEvent) = PadController.phase == Phase.ACTIVE &&
        (event.isFromSource(InputDevice.SOURCE_GAMEPAD) || event.isFromSource(InputDevice.SOURCE_JOYSTICK))

    override fun dispatchKeyEvent(event: KeyEvent) = isPad(event) || super.dispatchKeyEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent) = isPad(event) || super.dispatchGenericMotionEvent(event)
}
