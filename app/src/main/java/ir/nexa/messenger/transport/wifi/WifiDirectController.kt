package ir.nexa.messenger.transport.wifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import ir.nexa.messenger.transport.NearbyPeer
import ir.nexa.messenger.transport.TransportKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

class WifiDirectController(context: Context) : Closeable {
    interface Listener {
        fun onPeersChanged(peers: List<NearbyPeer>)
        fun onP2pEnabled(enabled: Boolean)
        fun onConnectionInfo(info: WifiP2pInfo)
        fun onError(message: String)
    }

    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val channel: WifiP2pManager.Channel? = manager?.initialize(appContext, Looper.getMainLooper()) { }
    private var receiver: BroadcastReceiver? = null
    private var receiverRegistered = false
    private var currentListener: Listener? = null
    private var serverSocket: ServerSocket? = null
    private var activeSocket: Socket? = null
    private val closed = AtomicBoolean(false)

    val isSupported: Boolean
        get() = manager != null && appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)

    @SuppressLint("MissingPermission")
    fun startListening(listener: Listener): Boolean {
        val wifiManager = manager ?: return false
        val wifiChannel = channel ?: return false
        if (!hasWifiPermission()) return false

        stopListening()
        currentListener = listener
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        val p2pReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                        currentListener?.onP2pEnabled(state == WifiP2pManager.WIFI_P2P_STATE_ENABLED)
                    }
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> requestPeers(wifiManager, wifiChannel)
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> requestConnectionInfo(wifiManager, wifiChannel)
                }
            }
        }
        receiver = p2pReceiver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(p2pReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(p2pReceiver, filter)
        }
        receiverRegistered = true
        return true
    }

    @SuppressLint("MissingPermission")
    fun discoverPeers(onStarted: () -> Unit, onFailure: (String) -> Unit) {
        val wifiManager = manager
        val wifiChannel = channel
        if (wifiManager == null || wifiChannel == null) {
            onFailure("قابلیت Wi‑Fi Direct روی این دستگاه در دسترس نیست.")
            return
        }
        if (!hasWifiPermission()) {
            onFailure("مجوز دستگاه‌های نزدیک صادر نشده است.")
            return
        }
        wifiManager.discoverPeers(wifiChannel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() = onStarted()
            override fun onFailure(reason: Int) = onFailure(reasonToText(reason))
        })
    }

    @SuppressLint("MissingPermission")
    fun connect(peerAddress: String, onStarted: () -> Unit, onFailure: (String) -> Unit) {
        val wifiManager = manager
        val wifiChannel = channel
        if (wifiManager == null || wifiChannel == null || !hasWifiPermission()) {
            onFailure("مجوز یا سرویس Wi‑Fi Direct در دسترس نیست.")
            return
        }
        val config = WifiP2pConfig().apply { deviceAddress = peerAddress }
        wifiManager.connect(wifiChannel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() = onStarted()
            override fun onFailure(reason: Int) = onFailure(reasonToText(reason))
        })
    }

    /** Opens the same local TCP port on both peers once Wi-Fi Direct reports a formed group. */
    fun openDataSocket(
        info: WifiP2pInfo,
        scope: CoroutineScope,
        onConnected: (Socket) -> Unit,
        onFailure: (Throwable) -> Unit
    ): Job = scope.launch(Dispatchers.IO) {
        try {
            val socket = if (info.isGroupOwner) {
                ServerSocket(DATA_PORT).also {
                    it.soTimeout = SOCKET_ACCEPT_TIMEOUT_MS
                    serverSocket = it
                }.accept()
            } else {
                val address = info.groupOwnerAddress
                    ?: throw IllegalStateException("Wi-Fi Direct group owner address is unavailable")
                Socket().also {
                    it.connect(InetSocketAddress(address, DATA_PORT), SOCKET_CONNECT_TIMEOUT_MS)
                }
            }
            activeSocket = socket
            if (!closed.get()) onConnected(socket) else socket.close()
        } catch (error: Throwable) {
            if (!closed.get()) onFailure(error)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopListening() {
        if (receiverRegistered) {
            runCatching { receiver?.let(appContext::unregisterReceiver) }
            receiverRegistered = false
            receiver = null
        }
        currentListener = null
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        if (hasWifiPermission()) {
            val wifiManager = manager
            val wifiChannel = channel
            if (wifiManager != null && wifiChannel != null) {
                wifiManager.removeGroup(wifiChannel, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() = Unit
                    override fun onFailure(reason: Int) = Unit
                })
            }
        }
        runCatching { activeSocket?.close() }
        activeSocket = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            stopListening()
            disconnect()
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestPeers(wifiManager: WifiP2pManager, wifiChannel: WifiP2pManager.Channel) {
        if (!hasWifiPermission()) return
        wifiManager.requestPeers(wifiChannel) { deviceList: WifiP2pDeviceList ->
            val peers = deviceList.deviceList.map { device ->
                NearbyPeer(
                    id = "wifi:${device.deviceAddress}",
                    displayName = device.deviceName?.takeIf { it.isNotBlank() } ?: "دستگاه Wi‑Fi",
                    transport = TransportKind.WIFI_DIRECT,
                    address = device.deviceAddress
                )
            }
            currentListener?.onPeersChanged(peers)
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestConnectionInfo(wifiManager: WifiP2pManager, wifiChannel: WifiP2pManager.Channel) {
        if (!hasWifiPermission()) return
        wifiManager.requestConnectionInfo(wifiChannel) { info ->
            if (info.groupFormed) currentListener?.onConnectionInfo(info)
        }
    }

    private fun hasWifiPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        appContext.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
    } else {
        appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun reasonToText(reason: Int): String = when (reason) {
        WifiP2pManager.ERROR -> "خطای داخلی Wi‑Fi Direct رخ داد."
        WifiP2pManager.P2P_UNSUPPORTED -> "Wi‑Fi Direct پشتیبانی نمی‌شود."
        WifiP2pManager.BUSY -> "سرویس Wi‑Fi Direct مشغول است؛ دوباره تلاش کنید."
        else -> "اتصال Wi‑Fi Direct ناموفق بود (کد $reason)."
    }

    companion object {
        const val DATA_PORT = 43871
        private const val SOCKET_CONNECT_TIMEOUT_MS = 15_000
        private const val SOCKET_ACCEPT_TIMEOUT_MS = 30_000
    }
}
