package com.rebufo.game.net

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.rebufo.engine.NetMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Conexión móvil a móvil sin internet (Bluetooth / Wi-Fi Direct) con Nearby Connections.
 * Topología en estrella: el anfitrión anuncia la sala y los invitados se conectan a él.
 */
class NearbyLink(context: Context) {

    interface Listener {
        fun onConnected(endpointId: String, name: String)
        fun onDisconnected(endpointId: String)
        fun onMessage(endpointId: String, message: NetMessage)
        fun onError(message: String)
    }

    private val client = Nearby.getConnectionsClient(context.applicationContext)
    private val main = Handler(Looper.getMainLooper())
    private val names = HashMap<String, String>()

    var listener: Listener? = null

    private val _found = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Salas encontradas: endpointId → nombre de la sala. */
    val found: StateFlow<Map<String, String>> = _found

    private val _connected = MutableStateFlow<Set<String>>(emptySet())
    val connected: StateFlow<Set<String>> = _connected

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val msg = runCatching { NetMessage.decode(bytes) }.getOrNull() ?: return
            main.post { listener?.onMessage(endpointId, msg) }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            names[endpointId] = info.endpointName
            client.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            main.post {
                if (result.status.isSuccess) {
                    _connected.value = _connected.value + endpointId
                    listener?.onConnected(endpointId, names[endpointId] ?: "?")
                } else {
                    listener?.onError("No se pudo conectar (${result.status.statusCode})")
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            main.post {
                _connected.value = _connected.value - endpointId
                listener?.onDisconnected(endpointId)
            }
        }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            main.post { _found.value = _found.value + (endpointId to info.endpointName) }
        }

        override fun onEndpointLost(endpointId: String) {
            main.post { _found.value = _found.value - endpointId }
        }
    }

    private val strategy = Strategy.P2P_STAR

    fun startHosting(roomName: String) {
        client.startAdvertising(
            roomName, SERVICE_ID, lifecycle,
            AdvertisingOptions.Builder().setStrategy(strategy).build(),
        ).addOnFailureListener { e -> listener?.onError("No se pudo crear la sala: ${e.message}") }
    }

    fun stopHosting() = client.stopAdvertising()

    fun startDiscovery() {
        _found.value = emptyMap()
        client.startDiscovery(
            SERVICE_ID, discovery,
            DiscoveryOptions.Builder().setStrategy(strategy).build(),
        ).addOnFailureListener { e -> listener?.onError("No se pudo buscar salas: ${e.message}") }
    }

    fun stopDiscovery() = client.stopDiscovery()

    fun connect(endpointId: String, myName: String) {
        client.requestConnection(myName, endpointId, lifecycle)
            .addOnFailureListener { e -> listener?.onError("No se pudo unir: ${e.message}") }
    }

    fun disconnect(endpointId: String) {
        client.disconnectFromEndpoint(endpointId)
        _connected.value = _connected.value - endpointId
    }

    fun send(endpointId: String, message: NetMessage) {
        client.sendPayload(endpointId, Payload.fromBytes(NetMessage.encode(message)))
    }

    fun broadcast(message: NetMessage) {
        val ids = _connected.value.toList()
        if (ids.isEmpty()) return
        client.sendPayload(ids, Payload.fromBytes(NetMessage.encode(message)))
    }

    fun stopAll() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        _connected.value = emptySet()
        _found.value = emptyMap()
    }

    companion object {
        const val SERVICE_ID = "com.rebufo.game.race"
    }
}
