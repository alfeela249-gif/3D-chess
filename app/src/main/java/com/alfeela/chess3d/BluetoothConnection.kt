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
 * Bluetooth Classic RFCOMM transport for a two-phone local chess match.
 * Phones are paired through Android Bluetooth settings; the host becomes
 * discoverable before opening the RFCOMM server socket.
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
    @Volatile private var server: BluetoothServerSocket? = null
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
            var listener: BluetoothServerSocket? = null
            try {
                val activeListener = bluetoothAdapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                listener = activeListener
                synchronized(this) {
                    if (generation != session) {
                        runCatching { activeListener.close() }
                        return@thread
                    }
                    server = activeListener
                }
                onState("Waiting for Bluetooth opponent")
                val peer = activeListener.accept()
                synchronized(this) {
                    if (generation != session || server !== activeListener) {
                        runCatching { peer.close() }
                        return@thread
                    }
                    server = null
                    attach(peer)
                }
                runCatching { activeListener.close() }
                onState("Bluetooth opponent connected")
                readLoop(peer, session)
            } catch (e: Exception) {
                val current = synchronized(this) {
                    val isCurrent = generation == session && (listener == null || server === listener)
                    if (server === listener) server = null
                    isCurrent
                }
                runCatching { listener?.close() }
                if (current) onState("Bluetooth host error: ${e.message ?: "connection failed"}")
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
                val connection = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                peer = connection
                connection.connect()
                synchronized(this) {
                    if (generation != session) {
                        runCatching { connection.close() }
                        return@thread
                    }
                    attach(connection)
                }
                val deviceName = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "الهاتف المقترن"
                onState("Bluetooth connected to $deviceName")
                readLoop(connection, session)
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
        if (activeSocket == null || activeWriter == null || !activeSocket.isConnected || activeSocket.isClosed) {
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
            if (generation == session && !peer.isClosed) onState("Bluetooth connection closed by opponent")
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
        val oldServer = server
        socket = null
        server = null
        writer = null
        runCatching { oldSocket?.close() }
        runCatching { oldServer?.close() }
    }
}
