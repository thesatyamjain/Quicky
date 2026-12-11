package app.quicky.mobile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

data class ScannedWifi(val ssid: String, val rssi: Int, val isSecured: Boolean)

class NetworkBondingManager(context: Context) {
    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val activeClients = ConcurrentHashMap<String, OkHttpClient>()
    private val activeNetworks = ConcurrentHashMap<String, Network>()
    private val _connectedInterfaces = MutableStateFlow<Set<String>>(emptySet())
    val connectedInterfaces = _connectedInterfaces.asStateFlow()
    val defaultClient: OkHttpClient = configureClient(OkHttpClient.Builder())
    private val registeredCallbacks = CopyOnWriteArrayList<ConnectivityManager.NetworkCallback>()
    private val activeRequests = ConcurrentHashMap.newKeySet<String>()

    fun getProbeClientEntry(excluded: Set<String> = emptySet()): Pair<String, OkHttpClient> {
        for (key in listOf("ETHERNET", "WIFI", "WIFI_2", "CELLULAR")) {
            if (key !in excluded) {
                activeClients[key]?.let { return key to it }
            }
        }
        return "DEFAULT" to defaultClient
    }

    fun getProbeClient(): OkHttpClient = getProbeClientEntry().second

    fun startListening() = ensureListening()

    fun ensureListening() {
        val transports = listOf(
            NetworkCapabilities.TRANSPORT_WIFI to "WIFI",
            NetworkCapabilities.TRANSPORT_CELLULAR to "CELLULAR",
            NetworkCapabilities.TRANSPORT_ETHERNET to "ETHERNET"
        )
        for ((transport, label) in transports) {
            if (label !in activeRequests && !activeClients.containsKey(label)) {
                registerTransport(transport, label)
            }
        }
    }

    fun isDualWifiSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return try {
            val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wm?.isStaConcurrencyForMultiInternetSupported == true
        } catch (_: Exception) {
            false
        }
    }

    fun scanAvailableWifi(): List<ScannedWifi> {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return try {
            val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return emptyList()
            try {
                @Suppress("DEPRECATION")
                wm.startScan()
            } catch (_: Exception) {}
            val results = wm.scanResults ?: return emptyList()
            results.mapNotNull { result ->
                val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    result.wifiSsid?.toString()?.removeSurrounding("\"")
                } else {
                    @Suppress("DEPRECATION")
                    result.SSID
                }?.trim().orEmpty()
                if (ssid.isBlank()) return@mapNotNull null
                val caps = result.capabilities ?: ""
                val isSecured = caps.contains("WPA") || caps.contains("WEP") ||
                    caps.contains("SAE") || caps.contains("PSK")
                ScannedWifi(ssid = ssid, rssi = result.level, isSecured = isSecured)
            }
                .sortedByDescending { it.rssi }
                .distinctBy { it.ssid }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun connectSecondaryWifi(
        ssid: String,
        passphrase: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !isDualWifiSupported()) {
            onResult(false, "Your phone doesn't support connecting to two Wi-Fi networks at once (Android 13+)")
            return
        }

        val specBuilder = WifiNetworkSpecifier.Builder().setSsid(ssid)
        if (passphrase.isNotEmpty()) {
            specBuilder.setWpa2Passphrase(passphrase)
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specBuilder.build())
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                activeNetworks["WIFI_2"] = network
                activeClients["WIFI_2"] = buildBoundClient(network)
                syncConnectedInterfaces()
                onResult(true, null)
            }

            override fun onUnavailable() {
                activeNetworks.remove("WIFI_2")
                activeClients.remove("WIFI_2")
                syncConnectedInterfaces()
                onResult(false, "Secondary Wi-Fi unavailable or cancelled")
            }

            override fun onLost(network: Network) {
                if (activeNetworks.remove("WIFI_2", network)) {
                    activeClients.remove("WIFI_2")
                    syncConnectedInterfaces()
                }
            }
        }

        try {
            registeredCallbacks.add(callback)
            cm.requestNetwork(request, callback)
        } catch (e: Exception) {
            registeredCallbacks.remove(callback)
            onResult(false, e.localizedMessage ?: "Failed to request secondary Wi-Fi")
        }
    }

    fun stopListening() {
        for (cb in registeredCallbacks) {
            try {
                cm.unregisterNetworkCallback(cb)
            } catch (_: Exception) {}
        }
        registeredCallbacks.clear()
        activeNetworks.clear()
        activeClients.clear()
        activeRequests.clear()
        syncConnectedInterfaces()
    }

    private fun syncConnectedInterfaces() {
        _connectedInterfaces.value = activeClients.keys.toSet()
    }

    private fun registerTransport(transportType: Int, label: String) {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addTransportType(transportType)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                activeNetworks[label] = network
                activeClients[label] = buildBoundClient(network)
                syncConnectedInterfaces()
            }

            override fun onUnavailable() {
                activeRequests.remove(label)
            }

            override fun onLost(network: Network) {
                if (activeNetworks.remove(label, network)) {
                    activeClients.remove(label)
                    syncConnectedInterfaces()
                }
            }
        }

        activeRequests.add(label)
        registeredCallbacks.add(callback)
        try {
            cm.requestNetwork(request, callback)
        } catch (_: Exception) {
            activeRequests.remove(label)
            registeredCallbacks.remove(callback)
        }
    }

    private fun buildBoundClient(network: Network): OkHttpClient {
        return configureClient(
            OkHttpClient.Builder()
                .socketFactory(network.socketFactory)
                .dns(object : okhttp3.Dns {
                    override fun lookup(hostname: String): List<java.net.InetAddress> {
                        return try {
                            network.getAllByName(hostname).toList()
                        } catch (_: Exception) {
                            okhttp3.Dns.SYSTEM.lookup(hostname)
                        }
                    }
                })
        )
    }

    private fun configureClient(builder: OkHttpClient.Builder): OkHttpClient {
        return builder
            .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
            .connectionPool(okhttp3.ConnectionPool(16, 2, TimeUnit.MINUTES))
            .dispatcher(okhttp3.Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            })
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
