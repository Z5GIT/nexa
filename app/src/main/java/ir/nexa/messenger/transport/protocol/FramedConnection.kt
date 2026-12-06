package ir.nexa.messenger.transport.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** Shared full-duplex framing layer for Bluetooth RFCOMM and Wi-Fi Direct sockets. */
class FramedConnection(
    private val input: InputStream,
    private val output: OutputStream,
    private val closeable: Closeable,
    private val scope: CoroutineScope,
    private val onFrame: (ByteArray) -> Unit,
    private val onClosed: (Throwable?) -> Unit
) : Closeable {
    private val closed = AtomicBoolean(false)
    private val writeLock = Any()
    @Volatile private var frameHandler: (ByteArray) -> Unit = onFrame
    private var readerJob: Job? = null

    fun setFrameHandler(handler: (ByteArray) -> Unit) {
        check(readerJob == null) { "Frame handler must be set before the connection starts" }
        frameHandler = handler
    }

    fun start() {
        check(readerJob == null) { "Connection reader already started" }
        readerJob = scope.launch(Dispatchers.IO) {
            var failure: Throwable? = null
            try {
                while (!closed.get()) {
                    val frame = FrameCodec.readFrame(input)
                    frameHandler(frame)
                }
            } catch (error: Throwable) {
                if (!closed.get()) failure = error
            } finally {
                close()
                onClosed(failure)
            }
        }
    }

    suspend fun send(payload: ByteArray) {
        require(payload.isNotEmpty() && payload.size <= FrameCodec.MAX_FRAME_BYTES) { "Invalid payload size" }
        check(!closed.get()) { "Connection is closed" }
        withContext(Dispatchers.IO) {
            synchronized(writeLock) {
                check(!closed.get()) { "Connection is closed" }
                FrameCodec.writeFrame(output, payload)
            }
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { input.close() }
            runCatching { output.close() }
            runCatching { closeable.close() }
        }
    }
}
