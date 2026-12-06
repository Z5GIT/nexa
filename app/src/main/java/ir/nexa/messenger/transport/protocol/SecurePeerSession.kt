package ir.nexa.messenger.transport.protocol

import ir.nexa.messenger.data.repository.MessageRepository
import ir.nexa.messenger.security.PeerSessionCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.KeyPair
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Encrypted application session layered over a Bluetooth or Wi-Fi Direct FramedConnection.
 * Users must compare the displayed verification code on both phones before messages are enabled.
 */
class SecurePeerSession(
    private val connection: FramedConnection,
    initialConversationId: String,
    private val localDeviceId: String,
    private val repository: MessageRepository,
    private val scope: CoroutineScope,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onVerificationCode(code: String)
        fun onPeerVerified()
        fun onIncomingMessage(text: String, createdAtEpochMs: Long)
        fun onOutgoingMessage(text: String, createdAtEpochMs: Long)
        fun onStatus(message: String)
        fun onFailure(error: Throwable)
    }

    private val localKeyPair: KeyPair = PeerSessionCrypto.createEphemeralKeyPair()
    private val started = AtomicBoolean(false)
    private val incomingMutex = Mutex()
    private val localPeerConfirmed = AtomicBoolean(false)
    private val remotePeerConfirmed = AtomicBoolean(false)
    private val readyCallbackSent = AtomicBoolean(false)
    @Volatile private var activeConversationId: String? = initialConversationId.takeIf { it.isNotBlank() }
    @Volatile private var sessionCrypto: PeerSessionCrypto? = null

    fun start() {
        if (!started.compareAndSet(false, true)) return
        connection.start()
        val packet = WirePacket(
            type = "key_exchange",
            requestId = UUID.randomUUID().toString(),
            payload = localKeyPair.public.encoded
        )
        scope.launch {
            runCatching { connection.send(packet.encode()) }
                .onFailure(callbacks::onFailure)
        }
    }

    /** The supplied value must be read from the other phone's verification screen. */
    fun confirmPeerCode(codeShownOnOtherDevice: String): Boolean {
        val crypto = sessionCrypto ?: return false
        val verified = crypto.confirmPeerVerification(codeShownOnOtherDevice)
        if (verified && localPeerConfirmed.compareAndSet(false, true)) {
            scope.launch {
                runCatching {
                    connection.send(
                        WirePacket("pairing_confirm", UUID.randomUUID().toString(), byteArrayOf()).encode()
                    )
                }.onFailure(callbacks::onFailure)
                notifyReadyIfBothConfirmed()
                if (!remotePeerConfirmed.get()) {
                    callbacks.onStatus("کد این گوشی تأیید شد؛ منتظر تأیید گوشی مقابل هستیم.")
                }
            }
        }
        return verified
    }

    suspend fun sendText(text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        val crypto = sessionCrypto
        if (crypto == null || !crypto.isPeerVerified ||
            !localPeerConfirmed.get() || !remotePeerConfirmed.get() || activeConversationId == null
        ) {
            callbacks.onStatus("ارسال پس از تأیید کد در هر دو دستگاه فعال می‌شود.")
            return false
        }
        val conversationId = activeConversationId ?: return false

        return withContext(Dispatchers.IO) {
            try {
                require(cleaned.toByteArray(Charsets.UTF_8).size <= MAX_MESSAGE_BYTES) {
                    "Message exceeds the 64 KB limit"
                }
                val messageId = UUID.randomUUID().toString()
                val createdAt = System.currentTimeMillis()
                val fingerprint = crypto.verificationCode()
                val aad = messageAssociatedData(
                    conversationId = conversationId,
                    senderDeviceId = localDeviceId,
                    createdAtEpochMs = createdAt,
                    fingerprint = fingerprint,
                    messageId = messageId
                )
                val encrypted = crypto.encrypt(cleaned.toByteArray(Charsets.UTF_8), aad)
                val payload = JSONObject()
                    .put("conversationId", conversationId)
                    .put("senderDeviceId", localDeviceId)
                    .put("createdAtEpochMs", createdAt)
                    .put("fingerprint", fingerprint)
                    .put("nonce", Base64.getEncoder().encodeToString(encrypted.nonce))
                    .put("ciphertext", Base64.getEncoder().encodeToString(encrypted.ciphertext))
                    .toString()
                    .toByteArray(Charsets.UTF_8)

                connection.send(WirePacket("text_message", messageId, payload).encode())
                repository.saveMessage(
                    conversationId = conversationId,
                    senderDeviceId = localDeviceId,
                    text = cleaned,
                    outgoing = true,
                    deliveryState = "sent_to_transport",
                    securityFingerprint = fingerprint,
                    messageId = messageId
                )
                callbacks.onOutgoingMessage(cleaned, createdAt)
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                callbacks.onFailure(error)
                false
            }
        }
    }

    fun close() {
        connection.close()
        sessionCrypto?.clear()
        sessionCrypto = null
    }

    private fun handlePacket(encoded: ByteArray) {
        scope.launch(Dispatchers.IO) {
            incomingMutex.withLock {
                runCatching {
                    val packet = WirePacket.decode(encoded)
                    when (packet.type) {
                        "key_exchange" -> handleKeyExchange(packet)
                        "text_message" -> handleTextMessage(packet)
                        "ping" -> connection.send(WirePacket("pong", packet.requestId, byteArrayOf()).encode())
                        "pong" -> Unit
                        "delivery_receipt" -> Unit // Receipts will be persisted with delivery-state UI.
                        "pairing_confirm" -> handlePairingConfirm()
                        "hello" -> Unit
                        else -> error("Unknown packet type")
                    }
                }.onFailure(callbacks::onFailure)
            }
        }
    }

    private fun handlePairingConfirm() {
        require(sessionCrypto != null) { "Pairing confirmation arrived before key exchange" }
        remotePeerConfirmed.set(true)
        notifyReadyIfBothConfirmed()
    }

    private fun notifyReadyIfBothConfirmed() {
        if (localPeerConfirmed.get() && remotePeerConfirmed.get() && readyCallbackSent.compareAndSet(false, true)) {
            callbacks.onPeerVerified()
        }
    }

    private fun handleKeyExchange(packet: WirePacket) {
        if (sessionCrypto != null) return
        val crypto = PeerSessionCrypto.establish(localKeyPair, packet.payload)
        sessionCrypto = crypto
        activeConversationId = deriveConversationId(localKeyPair.public.encoded, packet.payload)
        callbacks.onVerificationCode(crypto.verificationCode())
        callbacks.onStatus("کد امنیتی را با دستگاه مقابل مقایسه کنید.")
    }

    private suspend fun handleTextMessage(packet: WirePacket) {
        val crypto = sessionCrypto ?: error("Encrypted message arrived before key exchange")
        require(localPeerConfirmed.get() && remotePeerConfirmed.get()) { "Peer verification is incomplete" }
        val json = JSONObject(packet.payload.toString(Charsets.UTF_8))
        val conversationId = activeConversationId ?: error("Conversation is not initialized")
        val packetConversationId = json.getString("conversationId")
        require(packetConversationId == conversationId) { "Message belongs to a different conversation" }

        val senderId = json.getString("senderDeviceId")
        val createdAt = json.getLong("createdAtEpochMs")
        val fingerprint = json.getString("fingerprint")
        require(senderId.isNotBlank() && senderId.length <= 80) { "Invalid sender device id" }
        require(fingerprint == crypto.verificationCode()) { "Peer session fingerprint mismatch" }
        val nonce = Base64.getDecoder().decode(json.getString("nonce"))
        val ciphertext = Base64.getDecoder().decode(json.getString("ciphertext"))
        val aad = messageAssociatedData(
            conversationId = conversationId,
            senderDeviceId = senderId,
            createdAtEpochMs = createdAt,
            fingerprint = fingerprint,
            messageId = packet.requestId
        )
        val clearBytes = crypto.decrypt(PeerSessionCrypto.Envelope(nonce, ciphertext), aad)
        require(clearBytes.size <= MAX_MESSAGE_BYTES) { "Incoming message exceeds the 64 KB limit" }
        val clearText = clearBytes.toString(Charsets.UTF_8)
        repository.saveMessage(
            conversationId = conversationId,
            senderDeviceId = senderId,
            text = clearText,
            outgoing = false,
            deliveryState = "received",
            securityFingerprint = fingerprint,
            messageId = packet.requestId
        )
        callbacks.onIncomingMessage(clearText, createdAt)
    }

    init {
        connection.setFrameHandler(::handlePacket)
    }

    private fun messageAssociatedData(
        conversationId: String,
        senderDeviceId: String,
        createdAtEpochMs: Long,
        fingerprint: String,
        messageId: String
    ): ByteArray = listOf(
        conversationId,
        senderDeviceId,
        createdAtEpochMs.toString(),
        fingerprint,
        messageId
    ).joinToString("|").toByteArray(Charsets.UTF_8)

    private fun deriveConversationId(localPublic: ByteArray, remotePublic: ByteArray): String {
        val ordered = listOf(localPublic, remotePublic).sortedWith { left, right ->
            val limit = minOf(left.size, right.size)
            var comparison = 0
            for (index in 0 until limit) {
                val a = left[index].toInt() and 0xFF
                val b = right[index].toInt() and 0xFF
                if (a != b) { comparison = a.compareTo(b); break }
            }
            if (comparison != 0) comparison else left.size.compareTo(right.size)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(ordered[0] + ordered[1])
        return digest.take(16).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    private companion object {
        const val MAX_MESSAGE_BYTES = 64 * 1024
    }
}
