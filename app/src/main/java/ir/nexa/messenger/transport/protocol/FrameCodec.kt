package ir.nexa.messenger.transport.protocol

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

/** Length-prefixed framing so partial TCP/RFCOMM reads cannot corrupt packet boundaries. */
object FrameCodec {
    const val MAX_FRAME_BYTES = 1024 * 1024

    @Throws(EOFException::class)
    fun readFrame(input: InputStream): ByteArray {
        val data = DataInputStream(input)
        val length = data.readInt()
        require(length in 1..MAX_FRAME_BYTES) { "Invalid frame length: $length" }
        val frame = ByteArray(length)
        data.readFully(frame)
        return frame
    }

    fun writeFrame(output: OutputStream, payload: ByteArray) {
        require(payload.isNotEmpty() && payload.size <= MAX_FRAME_BYTES) { "Invalid frame size" }
        val data = DataOutputStream(output)
        data.writeInt(payload.size)
        data.write(payload)
        data.flush()
    }
}
