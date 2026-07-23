package com.vocablearn.data.p2p

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveredPeer(
    val serviceName: String,
    val deviceId: String,
    val host: String?,
    val port: Int,
    val familyId: String?,
    val publicKeyPin: String,
)

/**
 * Foreground-only DNS-SD discovery/advertising for Vocab Quest on the LAN.
 */
@Singleton
class PeerDiscovery @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "PeerDiscovery"
        const val SERVICE_TYPE = "_vocabquest._tcp."
    }

    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val peers = ConcurrentHashMap<String, DiscoveredPeer>()
    private val _peers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    val discoveredPeers: StateFlow<List<DiscoveredPeer>> = _peers.asStateFlow()

    @Volatile private var registered: NsdServiceInfo? = null
    @Volatile private var discovering = false

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
            registered = serviceInfo
        }
        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            Log.w(TAG, "register failed $errorCode")
        }
        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
            registered = null
        }
        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            discovering = true
        }
        override fun onDiscoveryStopped(serviceType: String) {
            discovering = false
        }
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            discovering = false
            Log.w(TAG, "discover start failed $errorCode")
        }
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            if (serviceInfo.serviceType != SERVICE_TYPE &&
                !serviceInfo.serviceType.contains("vocabquest")
            ) return
            nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "resolve failed $errorCode")
                }
                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val attrs = resolved.attributes.orEmpty()
                    fun attr(key: String): String? =
                        attrs[key]?.toString(Charsets.UTF_8) ?: attrs[key.lowercase()]?.toString(Charsets.UTF_8)
                    val deviceId = attr("deviceId") ?: return
                    val pin = attr("pin") ?: return
                    val peer = DiscoveredPeer(
                        serviceName = resolved.serviceName,
                        deviceId = deviceId,
                        host = resolved.host?.hostAddress,
                        port = resolved.port,
                        familyId = attr("familyId"),
                        publicKeyPin = pin,
                    )
                    peers[deviceId] = peer
                    _peers.value = peers.values.toList()
                }
            })
        }
        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            val lost = peers.entries.firstOrNull { it.value.serviceName == serviceInfo.serviceName }
            if (lost != null) {
                peers.remove(lost.key)
                _peers.value = peers.values.toList()
            }
        }
    }

    fun advertise(port: Int, deviceId: String, publicKeyPin: String, familyId: String?) {
        stopAdvertising()
        val info = NsdServiceInfo().apply {
            serviceName = "VQ-${deviceId.take(8)}"
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("deviceId", deviceId)
            setAttribute("pin", publicKeyPin.take(64))
            if (familyId != null) setAttribute("familyId", familyId)
        }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, registrationListener)
    }

    fun stopAdvertising() {
        registered?.let { runCatching { nsd.unregisterService(registrationListener) } }
        registered = null
    }

    fun startDiscovery() {
        if (discovering) return
        peers.clear()
        _peers.value = emptyList()
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    }

    fun stopDiscovery() {
        if (!discovering) return
        runCatching { nsd.stopServiceDiscovery(discoveryListener) }
        discovering = false
    }

    fun stopAll() {
        stopDiscovery()
        stopAdvertising()
        peers.clear()
        _peers.value = emptyList()
    }
}
