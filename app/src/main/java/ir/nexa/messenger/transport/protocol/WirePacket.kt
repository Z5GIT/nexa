package ir.nexa.messenger.transport.protocol

import org.json.JSONObject
import java.util.Base64

/** Small JSON control envelope. Message bodies inside it must already be encrypted. */
data class WirePacket(
    val type: String,
    val requestId: String,
    val payload: ByteArray
) {
    init {
        require(type in ALLOWED_TYPES) { "Unsupported packet type: $type" }
        require(requestId.isNotBlank() && requestId.length <= 80) { "Invalid requestId" }
        require(payload.size <= MAX_PACKET_BYTES) { "Packet payload is too large" }
    }

    fun encode(): ByteArray = JSONObject()
        .put("version", PROTOCOL_VERSION)
        .put("type", type)
        .put("requestId", requestId)
        .put("payload", Base64.getEncoder().encodeToString(payload))
        .toString()
        .toByteArray(Charsets.UTF_8)

    companion object {
        const val PROTOCOL_VERSION = 1
        const val MAX_PACKET_BYTES = 1024 * 1024
        private val ALLOWED_TYPES = setOf(
            "hello",
            "key_exchange",
            "pairing_confirm",
            "text_message",
            "delivery_receipt",
            "ping",
            "pong"
        )

        fun decode(encoded: ByteArray): WirePacket {
            require(encoded.isNotEmpty() && encoded.size <= MAX_PACKET_BYTES) { "Invalid packet size" }
            val json = JSONObject(encoded.toString(Charsets.UTF_8))
            require(json.getInt("version") == PROTOCOL_VERSION) { "Unsupported protocol version" }
            val payload = Base64.getDecoder().decode(json.getString("payload"))
            return WirePacket(
                type = json.getString("type"),
                requestId = json.getString("requestId"),
                payload = payload
            )
        }
    }
}
