package ir.nexa.messenger.transport

enum class TransportKind { BLUETOOTH_CLASSIC, WIFI_DIRECT }

data class NearbyPeer(
    val id: String,
    val displayName: String,
    val transport: TransportKind,
    val address: String
)
