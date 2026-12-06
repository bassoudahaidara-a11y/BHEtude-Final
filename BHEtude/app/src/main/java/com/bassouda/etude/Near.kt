package com.bassouda.etude

import android.content.Context
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import org.json.JSONObject

/** Salons de proximité : Bluetooth + Wi-Fi direct, sans internet, sans serveur, gratuit. L'hôte relaie les messages. */
class Near(ctx: Context, private val ui: Listener) {
    interface Listener {
        fun onSalonFound(id: String, salon: String, host: String)
        fun onSalonLost(id: String)
        fun onJoinRequest(id: String, who: String, digits: String, accept: () -> Unit, reject: () -> Unit)
        fun onConnected(id: String, who: String)
        fun onDisconnected(id: String, who: String)
        fun onMessage(from: String, text: String)
        fun onError(msg: String)
    }

    private val service = "com.bassouda.etude.salon"
    private val client: ConnectionsClient = Nearby.getConnectionsClient(ctx)
    var isHost = false
    var me = ""
    private val peers = LinkedHashMap<String, String>()
    private val names = HashMap<String, String>()

    fun members(): Int = peers.size

    private val pay = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, p: Payload) {
            val b = p.asBytes() ?: return
            try {
                val o = JSONObject(String(b, Charsets.UTF_8))
                ui.onMessage(o.optString("f"), o.optString("t"))
                if (isHost) relay(o.toString(), id)
            } catch (e: Exception) {
            }
        }
        override fun onPayloadTransferUpdate(id: String, u: PayloadTransferUpdate) {}
    }

    private val life = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            val nm = info.endpointName.substringAfterLast('|')
            names[id] = nm
            if (isHost) {
                ui.onJoinRequest(id, nm, info.authenticationDigits,
                    { client.acceptConnection(id, pay) },
                    { client.rejectConnection(id) })
            } else {
                client.acceptConnection(id, pay)
            }
        }
        override fun onConnectionResult(id: String, r: ConnectionResolution) {
            if (r.status.isSuccess) {
                val nm = names[id] ?: "?"
                peers[id] = nm
                ui.onConnected(id, nm)
            } else {
                names.remove(id)
                val c = r.status.statusCode
                ui.onError(if (c == ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED) "L'hôte a refusé ta demande." else "Connexion impossible (" + c + " : " + ConnectionsStatusCodes.getStatusCodeString(c) + ").")
            }
        }
        override fun onDisconnected(id: String) {
            val nm = peers.remove(id) ?: names[id] ?: "?"
            ui.onDisconnected(id, nm)
        }
    }

    private val disc = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val n = info.endpointName
            ui.onSalonFound(id, n.substringBeforeLast('|', n), n.substringAfterLast('|', ""))
        }
        override fun onEndpointLost(id: String) { ui.onSalonLost(id) }
    }

    private fun fail(e: Exception) {
        val code = if (e is ApiException) e.statusCode else -1
        val txt = if (code >= 0) ConnectionsStatusCodes.getStatusCodeString(code) else (e.message ?: "erreur inconnue")
        ui.onError("Salon de proximité impossible (" + code + " : " + txt + "). Touche « Tester mon téléphone » pour voir ce qui manque.")
    }

    fun host(salon: String) {
        isHost = true
        val opt = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startAdvertising(salon + "|" + me, service, life, opt).addOnFailureListener { e -> fail(e) }
    }

    fun discover() {
        isHost = false
        val opt = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startDiscovery(service, disc, opt).addOnFailureListener { e -> fail(e) }
    }

    fun join(id: String) {
        client.requestConnection(me, id, life).addOnFailureListener { e -> fail(e) }
    }

    fun stopSearch() { client.stopDiscovery() }

    private fun relay(json: String, except: String) {
        val ids = peers.keys.filter { it != except }
        if (ids.isNotEmpty()) client.sendPayload(ids, Payload.fromBytes(json.toByteArray(Charsets.UTF_8)))
    }

    fun send(text: String) {
        val ids = peers.keys.toList()
        if (ids.isEmpty()) return
        for (part in text.chunked(8000)) {
            val json = JSONObject().put("f", me).put("t", part).toString()
            client.sendPayload(ids, Payload.fromBytes(json.toByteArray(Charsets.UTF_8)))
        }
    }

    fun stop() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        peers.clear()
        names.clear()
        isHost = false
    }
}
