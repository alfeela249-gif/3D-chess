package com.ultimatechess.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.util.UUID
import java.util.concurrent.Executors

/**
 * RFCOMM transport for two already-paired Android devices.
 * Caller must obtain BLUETOOTH_CONNECT runtime permission before using this class.
 * Messages are newline-delimited UTF-8 JSON/text payloads.
 */
class BluetoothLink(
    private val adapter: BluetoothAdapter,
    private val onMessage: (String) -> Unit,
    private val onStatus: (String) -> Unit
) {
    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("4c2f7a10-5f8e-4a89-9a5c-3b0d7f2a1101")
        const val SERVICE_NAME = "BluetoothChess"
    }

    private val io = Executors.newCachedThreadPool()
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var server: BluetoothServerSocket? = null
    @Volatile private var writer: PrintWriter? = null

    fun host() {
        io.execute {
            try {
                close()
                onStatus("بانتظار اتصال الهاتف الآخر…")
                server = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                val accepted = server!!.accept()
                server?.close()
                server = null
                attach(accepted)
            } catch (e: Exception) {
                onStatus("تعذر إنشاء المباراة: ${e.localizedMessage ?: "خطأ Bluetooth"}")
                close()
            }
        }
    }

    fun connect(device: BluetoothDevice) {
        io.execute {
            try {
                close()
                onStatus("جارٍ الاتصال بـ ${device.name ?: "الهاتف"}…")
                val candidate = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                adapter.cancelDiscovery()
                candidate.connect()
                attach(candidate)
            } catch (e: Exception) {
                onStatus("فشل الاتصال: ${e.localizedMessage ?: "خطأ Bluetooth"}")
                close()
            }
        }
    }

    @Synchronized private fun attach(connected: BluetoothSocket) {
        socket = connected
        writer = PrintWriter(connected.outputStream, true)
        onStatus("تم اتصال Bluetooth")
        io.execute {
            try {
                val reader = BufferedReader(InputStreamReader(connected.inputStream, Charsets.UTF_8))
                while (connected.isConnected) {
                    val line = reader.readLine() ?: break
                    onMessage(line)
                }
                onStatus("انتهى اتصال Bluetooth")
            } catch (e: Exception) {
                onStatus("انقطع الاتصال")
            } finally {
                close()
            }
        }
    }

    @Synchronized fun send(message: String): Boolean {
        val out = writer ?: return false
        out.println(message)
        return !out.checkError()
    }

    @Synchronized fun close() {
        try { writer?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        try { server?.close() } catch (_: Exception) {}
        writer = null
        socket = null
        server = null
    }
}
