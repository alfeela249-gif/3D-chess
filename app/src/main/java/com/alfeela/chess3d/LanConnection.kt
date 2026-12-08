package com.alfeela.chess3d

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.text.format.Formatter
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Local Wi-Fi transport. A client first tries the hotspot/router gateway
 * (the gateway is the host when the host phone shares its hotspot), then
 * falls back to UDP room discovery and TCP.
 */
class LanConnection(
    context: Context,
    private val onState: (String) -> Unit,
    private val onMessage: (String) -> Unit
) {
    private val appContext = context.applicationContext

    @Suppress("DEPRECATION")
    private fun activeWifiNetwork(): Network? {
        return try {
            val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val active = manager.activeNetwork
            if (active != null &&
                manager.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            ) return active
            manager.allNetworks.firstOrNull { network ->
                manager.getNetworkCapabilities(network)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
        } catch (_: Exception) { null }
    }

    private fun bindToWifi(socket: DatagramSocket) {
        runCatching { activeWifiNetwork()?.bindSocket(socket) }
    }

    companion object {
        const val PORT = 45454
        private const val DISCOVERY_PORT = 45455
        private const val DISCOVERY_REQUEST = "3DCHESS_DISCOVER_V1"
        private const val DISCOVERY_RESPONSE = "3DCHESS_ROOM_V1"
    }

    @Volatile private var socket: Socket? = null
    @Volatile private var server: ServerSocket? = null
    @Volatile private var writer: BufferedWriter? = null
    @Volatile private var discoverySocket: DatagramSocket? = null
    @Volatile private var generation = 0

    fun host(bindAddress: String? = null) {
        close()
        val session = generation
        thread(name = "chess-lan-host") {
            var listener: ServerSocket? = null
            try {
                listener = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(PORT))
                }
                synchronized(this) {
                    if (generation != session) {
                        runCatching { listener?.close() }
                        return@thread
                    }
                    server = listener
                }
                startDiscoveryResponder(session)
                onState("Waiting for opponent on port $PORT")
                val peer = listener.accept()
                synchronized(this) {
                    if (generation != session || server !== listener) {
                        runCatching { peer.close() }
                        return@thread
                    }
                    server = null
                    attach(peer)
                }
                runCatching { listener.close() }
                onState("Opponent connected")
                readLoop(peer, session)
            } catch (e: Exception) {
                runCatching { listener?.close() }
                val current = synchronized(this) {
                    val same = generation == session
                    if (server === listener) server = null
                    same
                }
                if (current) onState("Host error: ${e.message ?: "connection failed"}")
            }
        }
    }

    private fun startDiscoveryResponder(session: Int) {
        thread(name = "chess-lan-discovery-host") {
            var udp: DatagramSocket? = null
            try {
                val responder = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 1000
                    bind(InetSocketAddress(DISCOVERY_PORT))
                }
                udp = responder
                bindToWifi(responder)
                synchronized(this) {
                    if (generation != session) {
                        runCatching { responder.close() }
                        return@thread
                    }
                    discoverySocket = responder
                }
                val buffer = ByteArray(128)
                while (generation == session && !responder.isClosed) {
                    try {
                        val request = DatagramPacket(buffer, buffer.size)
                        responder.receive(request)
                        val message = String(request.data, request.offset, request.length, Charsets.UTF_8)
                        if (message == DISCOVERY_REQUEST) {
                            val bytes = DISCOVERY_RESPONSE.toByteArray(Charsets.UTF_8)
                            responder.send(DatagramPacket(bytes, bytes.size, request.address, request.port))
                        }
                    } catch (_: java.net.SocketTimeoutException) { }
                }
            } catch (_: Exception) {
                // TCP gateway connection remains available when broadcast is blocked.
            } finally {
                synchronized(this) { if (discoverySocket === udp) discoverySocket = null }
                runCatching { udp?.close() }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun hotspotGatewayAddress(): String? {
        return try {
            val wifi = appContext.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val gateway = wifi.dhcpInfo?.gateway ?: 0
            if (gateway == 0) null else Formatter.formatIpAddress(gateway)
                .takeIf { it.isNotBlank() && it != "0.0.0.0" }
        } catch (_: Exception) { null }
    }

    private fun connectToHost(hostAddress: String, session: Int): Boolean {
        val wifi = activeWifiNetwork()
        val peer = try {
            if (wifi != null) wifi.socketFactory.createSocket() else Socket()
        } catch (_: Exception) { Socket() }
        return try {
            peer.tcpNoDelay = true
            peer.keepAlive = true
            peer.connect(InetSocketAddress(hostAddress, PORT), 3500)
            synchronized(this) {
                if (generation != session) {
                    runCatching { peer.close() }
                    return false
                }
                attach(peer)
            }
            onState("Connected to $hostAddress")
            readLoop(peer, session)
            true
        } catch (_: Exception) {
            runCatching { peer.close() }
            false
        }
    }

    fun discoverAndJoin() {
        close()
        val session = generation
        thread(name = "chess-lan-discovery-client") {
            var udp: DatagramSocket? = null
            try {
                onState("Searching for nearby rooms")

                // When joining a phone hotspot, Android's DHCP gateway is
                // normally the host phone itself. This avoids relying on UDP
                // broadcast, which some Android hotspot implementations block.
                val gateway = hotspotGatewayAddress()
                if (gateway != null && connectToHost(gateway, session)) return@thread
                if (generation != session) return@thread

                val discovery = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 900
                }
                udp = discovery
                bindToWifi(discovery)
                synchronized(this) {
                    if (generation != session) {
                        runCatching { discovery.close() }
                        return@thread
                    }
                    discoverySocket = discovery
                }
                val requestBytes = DISCOVERY_REQUEST.toByteArray(Charsets.UTF_8)
                val broadcasts = discoverBroadcastAddresses()
                val startedAt = System.currentTimeMillis()
                var hostAddress: String? = null
                while (generation == session && !discovery.isClosed &&
                    System.currentTimeMillis() - startedAt < 20_000 && hostAddress == null
                ) {
                    broadcasts.forEach { address ->
                        runCatching {
                            discovery.send(DatagramPacket(requestBytes, requestBytes.size, address, DISCOVERY_PORT))
                        }
                    }
                    try {
                        val buffer = ByteArray(128)
                        val reply = DatagramPacket(buffer, buffer.size)
                        discovery.receive(reply)
                        val message = String(reply.data, reply.offset, reply.length, Charsets.UTF_8)
                        if (message == DISCOVERY_RESPONSE) hostAddress = reply.address.hostAddress
                    } catch (_: java.net.SocketTimeoutException) { }
                }
                if (hostAddress == null) {
                    onState("Discovery timeout: no room found")
                    return@thread
                }
                runCatching { discovery.close() }
                synchronized(this) { if (discoverySocket === discovery) discoverySocket = null }
                onState("Found room at $hostAddress • connecting")
                if (!connectToHost(hostAddress, session) && generation == session) {
                    onState("Join error: connection refused by host")
                }
            } catch (e: Exception) {
                if (generation == session) onState("Join error: ${e.message ?: "Wi-Fi discovery failed"}")
            } finally {
                synchronized(this) { if (discoverySocket === udp) discoverySocket = null }
                runCatching { udp?.close() }
            }
        }
    }

    private fun discoverBroadcastAddresses(): List<java.net.InetAddress> {
        val result = linkedSetOf<java.net.InetAddress>()
        try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .forEach { network ->
                    network.interfaceAddresses.forEach { info ->
                        val broadcast = info.broadcast
                        if (broadcast != null && info.address is Inet4Address) result.add(broadcast)
                    }
                }
        } catch (_: Exception) { }
        runCatching { result.add(java.net.InetAddress.getByName("255.255.255.255")) }
        return result.toList()
    }

    fun join(hostIp: String) {
        close()
        val session = generation
        thread(name = "chess-lan-join") {
            if (!connectToHost(hostIp.trim(), session) && generation == session) {
                onState("Join error: unable to connect to $hostIp")
            }
        }
    }

    @Synchronized fun send(message: String) {
        try {
            val activeSocket = socket
            if (activeSocket == null || !activeSocket.isConnected || activeSocket.isClosed) {
                onState("Send failed: no active Wi-Fi connection")
                return
            }
            val activeWriter = writer ?: run {
                onState("Send failed: no active Wi-Fi connection")
                return
            }
            activeWriter.write(message.replace("\n", " "))
            activeWriter.newLine()
            activeWriter.flush()
        } catch (e: Exception) {
            onState("Send failed: ${e.message ?: "network error"}")
            close()
        }
    }

    @Synchronized private fun attach(peer: Socket) {
        peer.tcpNoDelay = true
        peer.keepAlive = true
        socket = peer
        writer = BufferedWriter(OutputStreamWriter(peer.getOutputStream(), Charsets.UTF_8))
    }

    private fun readLoop(peer: Socket, session: Int) {
        try {
            val reader = BufferedReader(InputStreamReader(peer.getInputStream(), Charsets.UTF_8))
            while (generation == session) {
                val line = reader.readLine() ?: break
                if (line.length <= 256) onMessage(line)
            }
            if (generation == session) onState("Connection closed by opponent")
        } catch (e: Exception) {
            if (generation == session && !peer.isClosed) onState("Connection lost: ${e.message ?: "network error"}")
        } finally {
            synchronized(this) {
                if (socket === peer) {
                    socket = null
                    writer = null
                }
            }
            runCatching { peer.close() }
        }
    }

    @Synchronized fun close() {
        generation++
        runCatching { socket?.close() }
        runCatching { server?.close() }
        runCatching { discoverySocket?.close() }
        socket = null
        server = null
        discoverySocket = null
        writer = null
    }
}
