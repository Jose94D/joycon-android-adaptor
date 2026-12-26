package cl.jose94d.joyconlateral

import kotlin.math.abs

/** Qué envía un stick: su posición analógica o cuatro teclas (arriba, abajo, izquierda y derecha, en códigos HID). */
enum class StickMode(val label: String, val keys: List<Int>?) {
    STICK("Stick normal", null),
    ARROWS("Flechas", listOf(0x52, 0x51, 0x50, 0x4f)),
    WASD("WASD", listOf(0x1a, 0x16, 0x04, 0x07)),
}

/** Teclas y toques de un juego. Lo que no se asigna sigue funcionando como mando. */
data class KeyProfile(
    val keys: Map<PadButton, Int> = emptyMap(),
    val left: StickMode = StickMode.STICK,
    val right: StickMode = StickMode.STICK,
    /** Por botón (su ordinal) o stick ([LEFT_STICK], [RIGHT_STICK]). Tiene prioridad sobre las teclas. */
    val touch: Map<Int, TouchSpot> = emptyMap(),
) {
    val isEmpty get() = !usesKeys && touch.isEmpty()
    val usesKeys get() = keys.isNotEmpty() || left.keys != null || right.keys != null

    /** Reparte entre el mando y el teclado lo que no se toca en pantalla, nunca en los dos: evita acciones dobles. */
    fun split(all: PadState): Pair<PadState, Set<Int>> {
        val leftTouch = LEFT_STICK in touch
        val rightTouch = RIGHT_STICK in touch
        val state = PadState(
            if (leftTouch) 0f else all.x,
            if (leftTouch) 0f else all.y,
            if (rightTouch) 0f else all.rx,
            if (rightTouch) 0f else all.ry,
            all.pressed.filterTo(mutableSetOf()) { it.ordinal !in touch },
        )
        val leftKeys = left.keys
        val rightKeys = right.keys
        val pad = PadState(
            if (leftKeys == null) state.x else 0f,
            if (leftKeys == null) state.y else 0f,
            if (rightKeys == null) state.rx else 0f,
            if (rightKeys == null) state.ry else 0f,
            state.pressed - keys.keys,
        )
        return pad to state.pressed.mapNotNull(keys::get).toSet() +
            directions(leftKeys, state.x, state.y) + directions(rightKeys, state.rx, state.ry)
    }

    private fun directions(keys: List<Int>?, x: Float, y: Float): Set<Int> = if (keys == null) emptySet() else setOfNotNull(
        keys[if (y < 0) 0 else 1].takeIf { abs(y) > 0.5f },
        keys[if (x < 0) 2 else 3].takeIf { abs(x) > 0.5f },
    )
}

/** Una línea por juego: paquete;izquierdo;derecho;botón=tecla;…;id@x,y,radio,cámara;… Sirve para guardar y para enviar al servicio. */
fun Map<String, KeyProfile>.encode(): String = entries.joinToString("\n") { (game, profile) ->
    (listOf(game, profile.left, profile.right) + profile.keys.map { "${it.key}=${it.value}" } +
        profile.touch.map { (id, spot) -> "$id@${spot.x},${spot.y},${spot.radius},${spot.camera}" }).joinToString(";")
}

/** Se salta lo que no entienda, para que un dato dañado no deje inservibles los demás perfiles. */
fun decodeProfiles(text: String): Map<String, KeyProfile> = text.lines().mapNotNull { line ->
    val parts = line.split(";")
    if (parts.size < 3 || parts[0].isEmpty()) return@mapNotNull null
    fun stick(name: String) = StickMode.entries.find { it.name == name } ?: StickMode.STICK
    val keys = parts.drop(3).mapNotNull { pair ->
        val button = PadButton.entries.find { it.name == pair.substringBefore("=") }
        val key = pair.substringAfter("=").toIntOrNull()?.takeIf(KEY_LABELS::containsKey)
        if (button != null && key != null) button to key else null
    }.toMap()
    val touch = parts.drop(3).mapNotNull { pair ->
        val id = pair.substringBefore("@").toIntOrNull()?.takeIf { it in 0..RIGHT_STICK }
        val values = pair.substringAfter("@").split(",")
        val numbers = values.take(3).mapNotNull(String::toIntOrNull)
        if (id == null || values.size != 4 || numbers.size != 3) null
        else id to TouchSpot(numbers[0], numbers[1], numbers[2], values[3].toBoolean())
    }.toMap()
    parts[0] to KeyProfile(keys, stick(parts[1]), stick(parts[2]), touch)
}.toMap()

/**
 * Teclas que se pueden elegir, por código HID.
 * Falta la Q: con ella Android trataría esto como un teclado completo y dejaría de mostrar el de la pantalla.
 */
val KEY_LABELS: Map<Int, String> = buildMap {
    put(0x2c, "Espacio")
    put(0x28, "Enter")
    put(0x29, "Esc")
    put(0x2b, "Tab")
    put(0x2a, "Borrar")
    put(0xe1, "Shift")
    put(0xe0, "Ctrl")
    put(0xe2, "Alt")
    put(0x52, "↑")
    put(0x51, "↓")
    put(0x50, "←")
    put(0x4f, "→")
    ('A'..'Z').forEachIndexed { index, letter -> if (letter != 'Q') put(0x04 + index, "$letter") }
    "1234567890".forEachIndexed { index, digit -> put(0x1e + index, "$digit") }
    for (n in 1..12) put(0x39 + n, "F$n")
}
