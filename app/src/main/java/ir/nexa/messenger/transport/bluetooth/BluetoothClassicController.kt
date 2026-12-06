package ir.nexa.messenger.transport.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import ir.nexa.messenger.transport.NearbyPeer
import ir.nexa.messenger.transport.TransportKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class BluetoothClassicController(context: Context) : Closeable {
    fun interface DiscoveryListener {
        fun onDeviceFound(peer: NearbyPeer)
    }

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        appContext.getSystemService(BluetoothManager::class.java)?.adapter
    private var receiver: BroadcastReceiver? = null
    private var receiverRegistered = false
    private var serverSocket: BluetoothServerSocket? = null
    private val closed = AtomicBoolean(false)

    val isSupported: Boolean get() = adapter != null

    @SuppressLint("MissingPermission")
    fun startDiscovery(listener: DiscoveryListener, onFinished: () -> Unit = {}): Boolean {
        val bluetooth = adapter ?: return false
        if (!hasPermission(Manifest.permission.BLUETOOTH_SCAN) ||
            !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
        ) return false

        stopDiscovery()
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        val discoveryReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = getBluetoothDevice(intent) ?: return
                        val displayName = runCatching { device.name }.getOrNull()
                            ?.takeIf { it.isNotBlank() } ?: "دستگاه بلوتوثی"
                        listener.onDeviceFound(
                            NearbyPeer(
                                id = "bt:${device.address}",
                                displayName = displayName,
                                transport = TransportKind.BLUETOOTH_CLASSIC,
                                address = device.address
                            )
                        )
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> onFinished()
                }
            }
        }

        receiver = discoveryReceiver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(discoveryReceiver, filter)
        }
        receiverRegistered = true
        val started = runCatching {
            if (bluetooth.isDiscovering) bluetooth.cancelDiscovery()
            bluetooth.startDiscovery()
        }.getOrDefault(false)
        if (!started) stopDiscovery()
        return started
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        if (hasPermission(Manifest.permission.BLUETOOTH_SCAN)) {
            runCatching { adapter?.cancelDiscovery() }
        }
        if (receiverRegistered) {
            runCatching { receiver?.let(appContext::unregisterReceiver) }
            receiverRegistered = false
            receiver = null
        }
    }

    /** Starts a one-peer RFCOMM server. The UI must first ask the user to make this phone discoverable. */
    @SuppressLint("MissingPermission")
    fun startServer(
        scope: CoroutineScope,
        onConnected: (BluetoothSocket) -> Unit,
        onFailure: (Throwable) -> Unit
    ): Job = scope.launch(Dispatchers.IO) {
        if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            onFailure(SecurityException("Bluetooth connect permission is missing"))
            return@launch
        }
        val bluetooth = adapter ?: run {
            onFailure(IllegalStateException("Bluetooth is not supported on this device"))
            return@launch
        }
        try {
            val server: BluetoothServerSocket = bluetooth.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            serverSocket = server
            server.use {
                if (!closed.get() && isActive) {
                    val socket = it.accept()
                    if (!closed.get()) onConnected(socket) else socket.close()
                }
            }
        } catch (error: Throwable) {
            if (!closed.get()) onFailure(error)
        } finally {
            serverSocket = null
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(
        scope: CoroutineScope,
        device: BluetoothDevice,
        onConnected: (BluetoothSocket) -> Unit,
        onFailure: (Throwable) -> Unit
    ): Job = scope.launch(Dispatchers.IO) {
        if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            onFailure(SecurityException("Bluetooth connect permission is missing"))
            return@launch
        }
        var socket: BluetoothSocket? = null
        try {
            stopDiscovery()
            socket = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
            socket.connect()
            onConnected(socket)
        } catch (error: Throwable) {
            runCatching { socket?.close() }
            onFailure(error)
        }
    }

    @SuppressLint("MissingPermission")
    fun deviceFor(peer: NearbyPeer): BluetoothDevice? =
        if (peer.transport == TransportKind.BLUETOOTH_CLASSIC && hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            runCatching { adapter?.getRemoteDevice(peer.address) }.getOrNull()
        } else null

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            stopDiscovery()
            runCatching { serverSocket?.close() }
            serverSocket = null
        }
    }

    private fun hasPermission(permission: String): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            appContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun getBluetoothDevice(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    companion object {
        const val SERVICE_NAME = "NEXA Offline Messenger"
        val SERVICE_UUID: UUID = UUID.fromString("e5c4af66-86f7-4e8d-a318-8e1de5f2d13a")
    }
}
