package com.bastion.kiosk.provision

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import java.net.NetworkInterface
import kotlin.coroutines.resume

/**
 * Finds this device's own Wireless debugging ports over mDNS (research R4). Only services whose
 * address is one of this device's interface addresses are accepted, and only the port is
 * returned: callers always connect to 127.0.0.1.
 */
class AdbPortFinder(context: Context) {

    private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)

    /** Port of the "Pair device with pairing code" service, or null if none within 3 s. */
    suspend fun pairingPort(): Int? = find(PAIRING_SERVICE, PAIRING_TIMEOUT_MS)

    /** Port of the Wireless debugging connect service, or null if none within 5 s. */
    suspend fun connectPort(): Int? = find(CONNECT_SERVICE, CONNECT_TIMEOUT_MS)

    private suspend fun find(type: String, timeoutMs: Long): Int? {
        val own = ownAddresses()
        if (own.isEmpty()) return null
        val found = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) { found.trySend(info) }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { found.close() }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onServiceLost(info: NsdServiceInfo) = Unit
        }
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        return try {
            withTimeoutOrNull(timeoutMs) {
                for (info in found) {
                    val resolved = resolve(info) ?: continue
                    if (addressesOf(resolved).any { isOwn(it, own) }) return@withTimeoutOrNull resolved.port
                }
                null
            }
        } finally {
            found.close()
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }

    // resolveService is deprecated on API 34+ but still works; one resolve runs at a time.
    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? = suspendCancellableCoroutine { cont ->
        nsd.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    if (cont.isActive) cont.resume(null)
                }
                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    if (cont.isActive) cont.resume(serviceInfo)
                }
            },
        )
    }

    @Suppress("DEPRECATION")
    private fun addressesOf(info: NsdServiceInfo): List<InetAddress> =
        if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)

    private fun ownAddresses(): List<InetAddress> =
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .flatMap { it.inetAddresses.toList() }
        }.getOrDefault(emptyList())

    companion object {
        const val PAIRING_SERVICE = "_adb-tls-pairing._tcp"
        const val CONNECT_SERVICE = "_adb-tls-connect._tcp"
        private const val PAIRING_TIMEOUT_MS = 3_000L
        private const val CONNECT_TIMEOUT_MS = 5_000L

        /** True when [address] is one of [own] (compared by raw bytes, ignoring IPv6 scope). */
        fun isOwn(address: InetAddress, own: List<InetAddress>): Boolean =
            own.any { it.address.contentEquals(address.address) }
    }
}
