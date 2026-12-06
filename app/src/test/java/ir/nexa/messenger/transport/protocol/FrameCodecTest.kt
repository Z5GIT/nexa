package ir.nexa.messenger.transport.protocol

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class FrameCodecTest {
    @Test
    fun writesAndReadsMultipleFramesWithoutBoundaryLoss() {
        val output = ByteArrayOutputStream()
        val first = "first".toByteArray()
        val second = "دوم".toByteArray()
        FrameCodec.writeFrame(output, first)
        FrameCodec.writeFrame(output, second)

        val input = ByteArrayInputStream(output.toByteArray())
        assertArrayEquals(first, FrameCodec.readFrame(input))
        assertArrayEquals(second, FrameCodec.readFrame(input))
    }

    @Test
    fun rejectsInvalidFrameLength() {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).writeInt(FrameCodec.MAX_FRAME_BYTES + 1)
        try {
            FrameCodec.readFrame(ByteArrayInputStream(output.toByteArray()))
            fail("Oversized frame should be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
