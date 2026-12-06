package ir.nexa.messenger.transport

import android.bluetooth.BluetoothSocket
import android.content.Context
import android.net.wifi.p2p.WifiP2pInfo
import ir.nexa.messenger.transport.bluetooth.BluetoothClassicController
import ir.nexa.messenger.transport.wifi.WifiDirectController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import java.io.Closeable
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/** Owns both discovery strategies and publishes a merged, de-duplicated peer list. */
class NearbyDiscoveryManager(context: Context) : Closeable {
    interface Listener {
        fun onPeersChanged(peers: List<NearbyPeer>)
        fun onStatus(message: String)
        fun onWifiDirectConnectionInfo(info: WifiP2pInfo)
    }

    private val bluetooth = BluetoothClassicController(context)
    private val wifiDirect = WifiDirectController(context)
    private val peers = ConcurrentHashMap<String, NearbyPeer>()
    @Volatile private var listener: Listener? = null

    fun startDiscovery(listener: Listener) {
        this.listener = listener
        peers.clear()
        publish()

        val wifiReady = wifiDirect.startListening(object : WifiDirectController.Listener {
            override fun onPeersChanged(peersFound: List<NearbyPeer>) {
                peersFound.forEach { peers[it.id] = it }
                publish()
            }

            override fun onP2pEnabled(enabled: Boolean) {
                listener.onStatus(if (enabled) "Wi‑Fi Direct آماده است." else "Wi‑Fi دستگاه خاموش است.")
            }

            override fun onConnectionInfo(info: WifiP2pInfo) {
                listener.onWifiDirectConnectionInfo(info)
            }

            override fun onError(message: String) {
                listener.onStatus(message)
            }
        })

        if (wifiReady) {
            wifiDirect.discoverPeers(
                onStarted = { listener.onStatus("جست‌وجوی Wi‑Fi Direct شروع شد.") },
                onFailure = listener::onStatus
            )
        } else {
            listener.onStatus("برای Wi‑Fi Direct مجوز دستگاه‌های نزدیک لازم است.")
        }

        val bluetoothReady = bluetooth.startDiscovery(
            listener = BluetoothClassicController.DiscoveryListener { peer ->
                peers[peer.id] = peer
                publish()
            },
            onFinished = { listener.onStatus("جست‌وجوی بلوتوث تمام شد.") }
        )
        if (!bluetoothReady) {
            listener.onStatus("برای بلوتوث مجوز لازم است یا بلوتوث در دسترس نیست.")
        }
    }

    fun connectWifiPeer(address: String, onStarted: () -> Unit, onFailure: (String) -> Unit) {
        wifiDirect.connect(address, onStarted, onFailure)
    }

    fun openWifiDataSocket(
        info: WifiP2pInfo,
        scope: CoroutineScope,
        onConnected: (Socket) -> Unit,
        onFailure: (Throwable) -> Unit
    ): Job = wifiDirect.openDataSocket(info, scope, onConnected, onFailure)

    fun connectBluetoothPeer(
        peer: NearbyPeer,
        scope: CoroutineScope,
        onConnected: (BluetoothSocket) -> Unit,
        onFailure: (Throwable) -> Unit
    ): Job? {
        val device = bluetooth.deviceFor(peer) ?: return null
        return bluetooth.connect(scope, device, onConnected, onFailure)
    }

    fun startBluetoothServer(
        scope: CoroutineScope,
        onConnected: (BluetoothSocket) -> Unit,
        onFailure: (Throwable) -> Unit
    ): Job = bluetooth.startServer(scope, onConnected, onFailure)

    fun stopDiscovery() {
        bluetooth.stopDiscovery()
        wifiDirect.stopListening()
        listener = null
    }

    override fun close() {
        stopDiscovery()
        bluetooth.close()
        wifiDirect.close()
        peers.clear()
        listener = null
    }

    private fun publish() {
        listener?.onPeersChanged(peers.values.sortedWith(compareBy({ it.displayName.lowercase() }, { it.transport.name })))
    }
}
