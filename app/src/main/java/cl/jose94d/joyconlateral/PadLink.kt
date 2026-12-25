package cl.jose94d.joyconlateral

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** Lo que el servicio le cuenta a la app por un socket local. */
sealed interface PadMessage {
    data class Connected(val name: String, val side: Side, val mode: Mode, val nintendoDriver: Boolean) : PadMessage
    data class State(val pad: PadState) : PadMessage
    data class Raw(val side: Side, val type: Int, val code: Int, val value: Int) : PadMessage
    data class Stopped(val reason: String) : PadMessage
}

/** Único mensaje de la app al servicio, además del token inicial. */
const val COMMAND_STOP = 1

fun DataOutputStream.writeMessage(message: PadMessage) = when (message) {
    is PadMessage.Connected -> {
        writeByte(0)
        writeUTF(message.name)
        writeByte(message.side.ordinal)
        writeByte(message.mode.ordinal)
        writeBoolean(message.nintendoDriver)
    }
    is PadMessage.State -> with(message.pad) {
        writeByte(1)
        writeFloat(x)
        writeFloat(y)
        writeFloat(rx)
        writeFloat(ry)
        writeInt(pressed.sumOf { 1 shl it.ordinal })
    }
    is PadMessage.Raw -> {
        writeByte(2)
        writeByte(message.side.ordinal)
        writeInt(message.type)
        writeInt(message.code)
        writeInt(message.value)
    }
    is PadMessage.Stopped -> {
        writeByte(3)
        writeUTF(message.reason)
    }
}

fun DataInputStream.readMessage(): PadMessage = when (val kind = readByte().toInt()) {
    0 -> PadMessage.Connected(readUTF(), Side.entries[readByte().toInt()], Mode.entries[readByte().toInt()], readBoolean())
    1 -> {
        val axes = List(4) { readFloat() }
        val mask = readInt()
        val pressed = PadButton.entries.filter { mask and (1 shl it.ordinal) != 0 }.toSet()
        PadMessage.State(PadState(axes[0], axes[1], axes[2], axes[3], pressed))
    }
    2 -> PadMessage.Raw(Side.entries[readByte().toInt()], readInt(), readInt(), readInt())
    3 -> PadMessage.Stopped(readUTF())
    else -> throw IOException("Mensaje desconocido: $kind")
}
