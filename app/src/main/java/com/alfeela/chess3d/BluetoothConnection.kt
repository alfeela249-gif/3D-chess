package com.alfeela.chess3d

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Bluetooth Classic RFCOMM transport. Both secure and insecure RFCOMM
 * service listeners are offered for compatibility with Android vendors.
 * Devices should be paired in Android Bluetooth settings before joining.
 */
class BluetoothConnection(
    private val adapter: BluetoothAdapter?,
    private val onState: (String) -> Unit,
    private val onMessage: (String) -> Unit
) {
    companion object {
        private val SERVICE_UUID: UUID = UUID.fromString("7d6a9c10-4b73-4bcb-9d20-3dc035500001")
        private const val SERVICE_NAME = "3D Chess"
    }

    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var servers: List<BluetoothServerSocket> = emptyList()
    @Volatile private var writer: BufferedWriter? = null
    @Volatile private var generation = 0

    fun host() {
        close()
        val bluetoothAdapter = adapter
        if (bluetoothAdapter == null) {
            onState("Bluetooth host error: Bluetooth is not supported")
            return
        }
        val session = generation
        thread(name = "chess-bluetooth-host") {
            val listeners = mutableListOf<BluetoothServerSocket>()
            try {
                runCatching {
                    listeners.add(bluetoothAdapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID))
                }
                runCatching {
                    listeners.add(bluetoothAdapter.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID))
                }
                if (listeners.isEmpty()) throw IllegalStateException("Android could not open an RFCOMM server")
                synchronized(this) {
                    if (generation != session) {
                        listeners.forEach { runCatching { it.close() } }
                        return@thread
                    }
                    servers = listeners.toList()
                }
                onState("Waiting for Bluetooth opponent")
                listeners.forEachIndexed { index, listener ->
                    thread(name = "chess-bluetooth-accept-$index") {
                        try {
                            val peer = listener.accept()
                            val accepted = synchronized(this) {
                                if (generation != session || socket != null) {
                                    runCatching { peer.close() }
                                    false
                                } else {
                                    attach(peer)
                                    servers.forEach { runCatching { it.close() } }
                                    servers = emptyList()
                                    true
                                }
                            }
                            if (accepted) {
                                onState("Bluetooth opponent connected")
                                readLoop(peer, session)
                            }
                        } catch (e: Exception) {
                            val stillWaiting = synchronized(this) {
                                generation == session && socket == null && servers.any { it === listener }
                            }
                            if (stillWaiting && index == 0 && listeners.size == 1) {
                                onState("Bluetooth host error: ${e.message ?: "connection failed"}")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                listeners.forEach { runCatching { it.close() } }
                if (generation == session) onState("Bluetooth host error: ${e.message ?: "connection failed"}")
            }
        }
    }

    fun connect(device: BluetoothDevice) {
        close()
        val bluetoothAdapter = adapter
        if (bluetoothAdapter == null) {
            onState("Bluetooth join error: Bluetooth is not supported")
            return
        }
        val session = generation
        thread(name = "chess-bluetooth-client") {
            var peer: BluetoothSocket? = null
            try {
                var lastError: Exception? = null
                val candidates = listOf<(BluetoothDevice) -> BluetoothSocket>(
                    { it.createRfcommSocketToServiceRecord(SERVICE_UUID) },
                    { it.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID) }
                )
                for (factory in candidates) {
                    if (generation != session) return@thread
                    val candidate = try { factory(device) } catch (e: Exception) {
                        lastError = e
                        null
                    } ?: continue
                    peer = candidate
                    try {
                        candidate.connect()
                        break
                    } catch (e: Exception) {
                        lastError = e
                        runCatching { candidate.close() }
                        peer = null
                    }
                }
                val connected = peer
                    ?: throw (lastError ?: IllegalStateException("No compatible Bluetooth service found"))
                synchronized(this) {
                    if (generation != session) {
                        runCatching { connected.close() }
                        return@thread
                    }
                    attach(connected)
                }
                val deviceName = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "الهاتف المقترن"
                onState("Bluetooth connected to $deviceName")
                readLoop(connected, session)
            } catch (e: Exception) {
                runCatching { peer?.close() }
                if (generation == session) onState("Bluetooth join error: ${e.message ?: "connection failed"}")
            }
        }
    }

    @Synchronized private fun attach(peer: BluetoothSocket) {
        socket = peer
        writer = BufferedWriter(OutputStreamWriter(peer.outputStream, Charsets.UTF_8))
    }

    @Synchronized fun send(message: String) {
        val activeSocket = socket
        val activeWriter = writer
        if (activeSocket == null || activeWriter == null || !activeSocket.isConnected) {
            onState("Bluetooth send failed: no active connection")
            return
        }
        try {
            activeWriter.write(message.replace("\n", " "))
            activeWriter.newLine()
            activeWriter.flush()
        } catch (e: Exception) {
            onState("Bluetooth send failed: ${e.message ?: "connection error"}")
            close()
        }
    }

    private fun readLoop(peer: BluetoothSocket, session: Int) {
        try {
            val reader = BufferedReader(InputStreamReader(peer.inputStream, Charsets.UTF_8))
            while (generation == session) {
                val line = reader.readLine() ?: break
                if (line.length <= 256) onMessage(line)
            }
            if (generation == session) onState("Bluetooth connection closed by opponent")
        } catch (_: Exception) {
            if (generation == session) onState("Bluetooth connection closed by opponent")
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
        val oldSocket = socket
        val oldServers = servers
        socket = null
        servers = emptyList()
        writer = null
        runCatching { oldSocket?.close() }
        oldServers.forEach { runCatching { it.close() } }
    }
}
