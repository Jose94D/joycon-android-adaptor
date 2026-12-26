package cl.jose94d.joyconlateral

import android.annotation.SuppressLint
import android.content.ComponentName

/** Paquete que está en pantalla, o null si no se puede saber. Necesita uid shell. */
@SuppressLint("PrivateApi")
fun foregroundApp(): String? = try {
    val service = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!
    // Android 11 usa el segundo nombre.
    val method = listOf("getFocusedRootTaskInfo", "getFocusedStackInfo").firstNotNullOf { name ->
        service.javaClass.methods.find { it.name == name && it.parameterCount == 0 }
    }
    val task = method.invoke(service)
    (task?.let { it.javaClass.getField("topActivity").get(it) } as ComponentName?)?.packageName
} catch (_: ReflectiveOperationException) {
    null
} catch (_: NoSuchElementException) {
    null
}
