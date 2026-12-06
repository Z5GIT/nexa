package ir.nexa.messenger.data.repository

import ir.nexa.messenger.data.local.MessageDao
import ir.nexa.messenger.data.local.MessageEntity
import ir.nexa.messenger.security.AndroidAtRestCipher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

data class DecryptedMessage(
    val id: String,
    val conversationId: String,
    val senderDeviceId: String,
    val text: String,
    val createdAtEpochMs: Long,
    val outgoing: Boolean,
    val deliveryState: String,
    val securityFingerprint: String
)

/** Room persistence with application-level encryption for message bodies at rest. */
class MessageRepository(
    private val dao: MessageDao,
    private val atRestCipher: AndroidAtRestCipher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    fun observeConversation(conversationId: String): Flow<List<DecryptedMessage>> =
        dao.observeConversation(conversationId).map { rows ->
            // Do not silently hide records if decryption fails; surface the storage/key error.
            rows.map { row -> row.toDomain() }
        }

    suspend fun saveMessage(
        conversationId: String,
        senderDeviceId: String,
        text: String,
        outgoing: Boolean,
        deliveryState: String,
        securityFingerprint: String,
        messageId: String = UUID.randomUUID().toString()
    ): String = withContext(ioDispatcher) {
        require(conversationId.isNotBlank() && conversationId.length <= 128) { "Invalid conversationId" }
        require(senderDeviceId.isNotBlank() && senderDeviceId.length <= 80) { "Invalid senderDeviceId" }
        require(text.isNotBlank()) { "Message text must not be blank" }
        require(deliveryState in setOf("queued", "sent_to_transport", "received", "failed")) { "Invalid delivery state" }
        require(securityFingerprint.length <= 32) { "Invalid security fingerprint" }
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_MESSAGE_BYTES) { "Message is too large" }

        require(messageId.isNotBlank() && messageId.length <= 80) { "Invalid message id" }
        val id = messageId
        val aad = conversationId.toByteArray(Charsets.UTF_8)
        val encrypted = atRestCipher.encrypt(text.toByteArray(Charsets.UTF_8), aad)
        dao.insert(
            MessageEntity(
                id = id,
                conversationId = conversationId,
                senderDeviceId = senderDeviceId,
                encryptedBody = encrypted.bytes,
                nonce = encrypted.nonce,
                createdAtEpochMs = System.currentTimeMillis(),
                outgoing = outgoing,
                deliveryState = deliveryState,
                securityFingerprint = securityFingerprint
            )
        )
        id
    }

    suspend fun updateDeliveryState(messageId: String, state: String) = withContext(ioDispatcher) {
        dao.updateDeliveryState(messageId, state)
    }

    suspend fun deleteMessage(messageId: String) = withContext(ioDispatcher) {
        dao.delete(messageId)
    }

    suspend fun countMessages(conversationId: String): Int = withContext(ioDispatcher) {
        dao.countConversation(conversationId)
    }

    private fun MessageEntity.toDomain(): DecryptedMessage {
        val aad = conversationId.toByteArray(Charsets.UTF_8)
        val plaintext = atRestCipher.decrypt(encryptedBody, nonce, aad)
        return DecryptedMessage(
            id = id,
            conversationId = conversationId,
            senderDeviceId = senderDeviceId,
            text = plaintext.toString(Charsets.UTF_8),
            createdAtEpochMs = createdAtEpochMs,
            outgoing = outgoing,
            deliveryState = deliveryState,
            securityFingerprint = securityFingerprint
        )
    }

    private companion object {
        const val MAX_MESSAGE_BYTES = 64 * 1024
    }
}
