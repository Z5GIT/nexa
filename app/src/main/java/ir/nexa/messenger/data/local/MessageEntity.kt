package ir.nexa.messenger.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversationId", "createdAtEpochMs"])]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderDeviceId: String,
    val encryptedBody: ByteArray,
    val nonce: ByteArray,
    val createdAtEpochMs: Long,
    val outgoing: Boolean,
    val deliveryState: String,
    val securityFingerprint: String
)
